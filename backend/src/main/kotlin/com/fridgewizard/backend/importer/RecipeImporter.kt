package com.fridgewizard.backend.importer

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.charset
import io.ktor.http.contentType
import io.ktor.utils.io.readAvailable
import java.io.ByteArrayOutputStream
import java.net.URI
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Bir tarif sayfasını indirir ve `schema.org/Recipe` verisini çıkarır
 * (issue #150, ADR-0023).
 *
 * Sırayı bozmamak önemli: **önce** [ImportUrlGuard], sonra indirme. Guard'ın
 * indirmeden sonra çalıştığı bir sıra, korumanın tamamını anlamsız kılardı —
 * istek çoktan gitmiş olurdu.
 *
 * Aynı kural **her yönlendirme adımı** için geçerli ve bu, sırayı korumaktan
 * daha az belirgin: Ktor yönlendirmeyi varsayılan olarak kendiliğinden izler,
 * yani guard doğru sırada çağrılsa bile yalnız ilk adresi görürdü. Bu yüzden
 * yönlendirme burada elle işleniyor (bkz. [client]).
 */
class RecipeImporter(
    private val httpClient: HttpClient,
    private val guard: ImportUrlGuard = ImportUrlGuard(),
    private val maxBytes: Int = MAX_PAGE_BYTES,
    /**
     * Bloklayan işlerin (DNS çözümleme) koştuğu yer. [ImportUrlGuard]
     * `InetAddress.getAllByName` çağırıyor; istek işleyicisinin iş parçacığında
     * koşsaydı yavaş bir ad sunucusu diğer bütün istekleri de bekletirdi.
     */
    private val blockingDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** Ayrıştırmanın koştuğu yer: CPU işi, istek iş parçacığında değil. */
    private val parseDispatcher: CoroutineDispatcher = Dispatchers.Default,
    /** Toplam süre bütçesinin saati; testte ilerletilebilsin diye dışarıdan. */
    private val nanoTime: () -> Long = System::nanoTime,
) {

    sealed interface Result {
        data class Imported(val recipe: ParsedRecipe, val sourceUrl: String) : Result

        /** Adres reddedildi: biçimsiz, `https` değil ya da iç ağa işaret ediyor. */
        data object RejectedUrl : Result

        /** Sayfa indirildi ama kullanılabilir tarif verisi yok. */
        data object NoRecipe : Result

        /**
         * Sayfa **hiç okunamadı**: site 2xx dışında bir yanıt verdi.
         *
         * [NoRecipe]'ten ayrı olması şart. Ölçüldü (8 Eyl 2026): 403, 404,
         * 500, 429 ve gerçekten ölü bir bağlantı, beşi de kullanıcıya *"bu
         * sayfa tarifini okunabilir biçimde yayımlamıyor"* diyordu — beşinde
         * de sayfa hiç okunmamıştı. Yani beş farklı durum tek bir **yanlış**
         * cümleye çöküyordu.
         */
        data class Unreachable(val reason: Reason) : Result

        /** Ulaşılamama sebebi; kullanıcıya farklı şeyler söylerler. */
        enum class Reason {
            /** Site reddetti (401/403/429/451): sayfa var, bize verilmiyor. */
            REFUSED,

            /** Sayfa yok (404/410): bağlantı ölü ya da yanlış. */
            NOT_FOUND,

            /** Site hata döndürdü; büyük olasılıkla geçici. */
            SITE_ERROR,
        }
    }

    /** Tek bir indirme adımının sonucu. */
    private sealed interface Fetched {
        data class Redirect(val location: String) : Fetched
        data class Failed(val reason: Result.Reason) : Fetched
        data class Page(val html: String) : Fetched
    }

    /**
     * Yönlendirmeyi **kendisi** izleyen istemci.
     *
     * Ktor'un `HttpRedirect` eklentisi varsayılan olarak kuruludur ve
     * yönlendirmeyi sessizce izler — yani [guard] yalnız **ilk** adresi
     * denetlemiş olurdu. O hâlde korumanın tamamı tek bir `302` ile aşılırdı:
     * saldırgan kendi genel sunucusunu verir, sunucu onu
     * `http://169.254.169.254/…` (bulut meta veri servisi) adresine
     * yönlendirir ve BFF oraya kendisi gider. [ImportUrlGuard]'ın belgelediği
     * TOCTOU/DNS rebinding riskinden **çok daha ucuz** bir yol; o risk kabul
     * edilmişti, bu edilmiyor.
     *
     * Bu yüzden yönlendirme kapatılıyor ve [import] her adımda guard'ı yeniden
     * çalıştırıyor. `config` paylaşılan istemciden **türetilmiş** bir istemci
     * veriyor: motor ve bağlantı havuzu ortak kalıyor, yalnız bu kullanım için
     * yönlendirme davranışı değişiyor. Paylaşılan istemcinin kendisini
     * değiştirmek, model çağrılarının yönlendirme davranışını da bozardı.
     */
    private val client: HttpClient = httpClient.config { followRedirects = false }

    suspend fun import(rawUrl: String): Result {
        var uri = accept(rawUrl) ?: return Result.RejectedUrl

        // Toplam bütçe `withTimeout` ile **değil**, saatle tutuluyor: süre
        // dolduğunda iptal etmek yerine bir sonraki adıma başlanmıyor. Tek
        // adımın kendi sınırı [fetch]'te; ikisi birlikte en kötü durumu
        // "bütçe + bir adım" ile sınırlar.
        val deadline = nanoTime() + TOTAL_BUDGET_MILLIS * NANOS_PER_MILLI

        // Yönlendirme zinciri: her adım **yeniden** denetleniyor.
        repeat(MAX_REDIRECTS + 1) {
            val remainingMillis = (deadline - nanoTime()) / NANOS_PER_MILLI
            if (remainingMillis <= 0) return Result.Unreachable(Result.Reason.SITE_ERROR)

            when (val fetched = fetch(uri, remainingMillis)) {
                // Ağ hatası da `NoRecipe` **değil**: sayfa hiç alınmadı, içinde
                // ne olduğu bilinmiyor.
                is Fetched.Failed -> return Result.Unreachable(fetched.reason)

                is Fetched.Page -> {
                    val parsed = withContext(parseDispatcher) { JsonLdRecipeParser.parse(fetched.html) }
                        ?: return Result.NoRecipe

                    // Adımsız/malzemesiz bir "tarif" kullanıcıya boş bir kart
                    // göstermek olurdu; desteklenmeyen sayfa sayılıyor
                    // (issue #150 kabul ölçütü).
                    if (!parsed.isUsable) return Result.NoRecipe

                    // Kaynak adresi **son** adres: kullanıcı gerçekten okunan
                    // sayfayı görmeli, yönlendiren aracıyı değil.
                    return Result.Imported(parsed, uri.toString())
                }

                is Fetched.Redirect -> {
                    // Göreli `Location` yaygın; mutlaklaştırıp yeniden denetliyoruz.
                    val next = try {
                        uri.resolve(fetched.location)
                    } catch (_: IllegalArgumentException) {
                        return Result.Unreachable(Result.Reason.SITE_ERROR)
                    }

                    // Reddedilen bir yönlendirme `RejectedUrl` **değil**:
                    // kullanıcının verdiği adres geçerliydi ve reddin gerçek
                    // sebebini söylemek, saldırganın iç ağı yoklamak için
                    // kullanabileceği bir gösterge olurdu (ADR-0023 Karar 2).
                    //
                    // `SITE_ERROR` seçildi, `NoRecipe` değil: ikisi de sebebi
                    // gizliyor ama `NoRecipe` *"sayfada tarif yok"* diyor ve bu
                    // **bilinmiyor** — sayfa hiç okunmadı. Örtü, yanlış bir
                    // cümle pahasına olmamalı.
                    uri = accept(next.toString())
                        ?: return Result.Unreachable(Result.Reason.SITE_ERROR)
                }
            }
        }

        // Zincir sınırı aşıldı; döngüde asılı kalmaktansa vazgeçiliyor.
        return Result.Unreachable(Result.Reason.SITE_ERROR)
    }

    /** Guard DNS çözümlüyor; bloklayan çağrı istek iş parçacığından alınır. */
    private suspend fun accept(rawUrl: String): URI? =
        withContext(blockingDispatcher) { guard.accept(rawUrl) }

    /**
     * Tek bir adresi indirir — **akışla** ve süre sınırıyla.
     *
     * ## Neden `prepareGet(...).execute { }`
     *
     * İlk hâli `client.get(...)` idi ve gövde sınırı ([readLimited])
     * **hiçbir şeyi sınırlamıyordu**: Ktor'da `get()` yanıt gövdesinin tamamını
     * belleğe alıp öyle döner (`HttpStatement.execute()` KDoc'u: *"the response
     * body is downloaded fully into memory"*). Sınır, indirme bittikten sonra
     * zaten bellekteki baytların ilk 2 MB'ını okuyordu. Saldırganın kendi
     * sunucusundan akıttığı gigabaytlar 512 Mi'lik örneği düşürürdü
     * (denetim bulgusu K4, 17 Kas 2026).
     *
     * `execute { }` bloğu ise gövdeyi kaydetmez: bağlantı blok boyunca açık
     * kalır, yalnız okunan kadarı iner ve bloktan çıkınca kalan gövde
     * okunmadan bırakılır. Bu yüzden durum kodu ve yönlendirme de bloğun
     * **içinde** değerlendiriliyor.
     *
     * ## Süre
     *
     * Paylaşılan istemcinin sınırları model çağrıları için 120 saniye
     * (`Application.kt`). Bir tarif sayfası için bu, yavaş bir sunucunun
     * bağlantıyı iki dakika tutabilmesi demek; burada istek başına
     * daraltılıyor.
     */
    private suspend fun fetch(uri: URI, remainingMillis: Long): Fetched {
        val hopLimit = minOf(HOP_TIMEOUT_MILLIS, remainingMillis)
        // Blok içinde okunan sonuç dışarıda tutuluyor: aşağıdaki tavan
        // **temizlik** sırasında dolarsa sayfa yine de kaybolmamalı.
        var fetched: Fetched? = null
        return try {
            // Sert tavan, `HttpTimeout` eklentisine güvenmiyor. Ölçüldü
            // (17 Kas 2026): Ktor'un `execute { }` sonrasındaki yanıt temizliği
            // akışlı bir gövdede gövde okunup üretici kapandıktan **sonra**
            // askıda kalabiliyor — 8 turun 3'ünde, içe aktarıcı hiç devrede
            // değilken (`MockEngine`). Eklentisiz kurulmuş bir istemci ya da
            // kütüphanenin bir sonraki sürümü, sınırı sessizce kaldırmamalı.
            // Gerçek saatli dağıtıcıda: çağıranın bağlamı sanal saatli bir test
            // zamanlayıcısıysa (`runTest`) tavan, yanıt gelmeden "dolmuş" sayılırdı.
            withContext(blockingDispatcher) {
            withTimeoutOrNull(hopLimit + CLEANUP_GRACE_MILLIS) {
                client.prepareGet(uri.toString()) {
                    importHeaders()
                    timeout {
                        requestTimeoutMillis = hopLimit
                        connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                        socketTimeoutMillis = SOCKET_TIMEOUT_MILLIS
                    }
                }.execute { response ->
                    val location = response.redirectLocation()
                    fetched = when {
                        location != null -> Fetched.Redirect(location)
                        // Durum kodu gövdeden **önce** denetleniyor: 2xx değilse
                        // okunacak bir tarif sayfası yok ve "sayfada tarif
                        // bulunamadı" demek yalan olurdu.
                        else -> response.unreachableReason()?.let(Fetched::Failed)
                            ?: Fetched.Page(response.readLimited())
                    }
                }
            }
            }
            fetched ?: Fetched.Failed(Result.Reason.SITE_ERROR)
        } catch (cancellation: CancellationException) {
            // Çağıranın iptali yutulmaz. İptal bizden gelmiyorsa (ör. istemci
            // kütüphanesinin kendi iç iptali) bu bir indirme hatasıdır.
            currentCoroutineContext().ensureActive()
            fetched ?: Fetched.Failed(Result.Reason.SITE_ERROR)
        } catch (_: Exception) {
            fetched ?: Fetched.Failed(Result.Reason.SITE_ERROR)
        }
    }

    private fun HttpRequestBuilder.importHeaders() {
        // Bazı siteler tarayıcı olmayan istemcilere HTML yerine boş sayfa
        // döndürüyor; kim olduğumuzu açıkça söylemek hem dürüst hem işe yarar.
        header(HttpHeaders.UserAgent, USER_AGENT)
        header(HttpHeaders.Accept, "text/html,application/xhtml+xml")
    }

    /**
     * Yanıt 2xx değilse **neden** ulaşılamadığı, 2xx ise `null`.
     *
     * Ayrım kullanıcının yapabileceği şeye göre: reddedilmişse başka bir site
     * denemek, sayfa yoksa bağlantıyı kontrol etmek, site hatasıysa sonra
     * tekrar denemek. Tek bir "olmadı" mesajı üçünü de aynı çıkmaza sokardı.
     */
    private fun HttpResponse.unreachableReason(): Result.Reason? = when (status.value) {
        in 200..299 -> null
        401, 403, 429, 451 -> Result.Reason.REFUSED
        404, 410 -> Result.Reason.NOT_FOUND
        else -> Result.Reason.SITE_ERROR
    }

    /** 3xx ise `Location`, değilse `null`. */
    private fun HttpResponse.redirectLocation(): String? {
        if (status.value !in REDIRECT_STATUS_RANGE) return null
        return headers[HttpHeaders.Location]?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Sayfayı **sınırlı** okur.
     *
     * Gövde boyutu sınırı `Content-Length` başlığına güvenmiyor: başlık
     * yalancı olabilir ya da hiç gelmeyebilir (chunked). Okuma parça parça
     * yapılıyor ve sınır aşıldığı anda kesiliyor — sunucunun belleğini
     * karşıdaki sayfanın boyutuna teslim etmemek için. Sınırın gerçekten
     * indirmeyi kesmesi, çağrının akışla yapılmasına bağlı (bkz. [fetch]).
     *
     * ## Neden önce bayt, sonra metin
     *
     * İlk hâli her parçayı ayrı ayrı `String(buffer, …, UTF_8)` ile çözüyordu.
     * UTF-8'de `ş`, `ğ`, `ı` iki bayttır; parça sınırı ikisinin arasına
     * düştüğünde iki yarım da ayrı ayrı çözülüp `U+FFFD`'ye dönüyordu
     * (ölçüldü: `Şakşuka` → `��akşuka`). Ürünün birincil dili Türkçe ve bu
     * bozulma rastgele — hangi harfin kırılacağı ağın gövdeyi nasıl
     * böldüğüne bağlı. Baytlar biriktirilip **bir kez** çözülüyor.
     *
     * Karakter kümesi yanıt başlığından alınıyor; yoksa UTF-8. Eski Türkçe
     * siteler hâlâ `windows-1254` yayımlayabiliyor ve onu UTF-8 diye okumak
     * aynı harfleri yine bozardı.
     */
    private suspend fun HttpResponse.readLimited(): String {
        val response = this

        // İçerik türü HTML değilse ayrıştıracak bir şey yok; indirmeye devam
        // etmek boşuna bant genişliği.
        val contentType = response.contentType()?.contentSubtype?.lowercase()
        if (contentType != null && contentType !in HTML_SUBTYPES) return ""

        val channel = response.bodyAsChannel()
        val buffer = ByteArray(READ_CHUNK_BYTES)
        val collected = ByteArrayOutputStream()

        while (collected.size() < maxBytes) {
            val read = channel.readAvailable(buffer, 0, minOf(buffer.size, maxBytes - collected.size()))
            if (read <= 0) break
            collected.write(buffer, 0, read)
        }
        return collected.toString(response.charset() ?: Charsets.UTF_8)
    }

    companion object {
        /**
         * Okunacak en çok bayt. Tarif sayfaları reklam ve betikle şişiyor ama
         * JSON-LD bloğu `<head>` içinde, yani baş taraf yeterli. Sınır bellek
         * koruması: sınırsız okuma, tek bir istekle sunucuyu düşürmenin en
         * kolay yolu.
         */
        const val MAX_PAGE_BYTES = 2 * 1024 * 1024

        private const val READ_CHUNK_BYTES = 16 * 1024

        /**
         * Tek bir indirme adımının en uzun süresi. Gerçek tarif sayfaları
         * saniyenin altında yanıt veriyor; on saniye yavaş bir siteye pay
         * bırakıyor ama bağlantıyı dakikalarca tutturmuyor.
         */
        private const val HOP_TIMEOUT_MILLIS = 10_000L
        private const val CONNECT_TIMEOUT_MILLIS = 3_000L

        /** Sert tavanın adım sınırının üstüne bıraktığı pay: yanıt temizliği için. */
        private const val CLEANUP_GRACE_MILLIS = 1_000L

        /** İki paket arasındaki en uzun sessizlik: damla damla akıtan sunucuya karşı. */
        private const val SOCKET_TIMEOUT_MILLIS = 5_000L

        /**
         * Yönlendirmeler dahil bir içe aktarmanın toplam bütçesi. Adım sınırı
         * tek başına yetmez: altı adımın her biri on saniye sürerse tek istek
         * bir dakika tutulurdu.
         */
        const val TOTAL_BUDGET_MILLIS = 20_000L
        private const val NANOS_PER_MILLI = 1_000_000L

        private val HTML_SUBTYPES = setOf("html", "xhtml+xml")

        private const val USER_AGENT = "FridgeWizardBot/1.0 (+recipe import; respects robots)"

        /**
         * İzlenecek en çok yönlendirme.
         *
         * Beş, çünkü gerçek tarif siteleri iki-üç adımı rahatça kullanıyor
         * (`http`→`https`, kök→`www`, eski yol→yeni yol) ama beşten fazlası
         * neredeyse her zaman bir döngü. Sınır adres **tekrarına** değil
         * sayıya bakıyor: adresi her adımda değiştiren bir döngü de aynı işi
         * görürdü.
         */
        const val MAX_REDIRECTS = 5

        private val REDIRECT_STATUS_RANGE = 300..399
    }
}
