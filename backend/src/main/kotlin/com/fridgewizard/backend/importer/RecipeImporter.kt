package com.fridgewizard.backend.importer

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.utils.io.readAvailable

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
        var uri = guard.accept(rawUrl) ?: return Result.RejectedUrl

        // Yönlendirme zinciri: her adım **yeniden** denetleniyor.
        repeat(MAX_REDIRECTS + 1) {
            // Ağ hatası da `NoRecipe` **değil**: sayfa hiç alınmadı, içinde ne
            // olduğu bilinmiyor.
            val response = runCatching { client.get(uri.toString()) { importHeaders() } }
                .getOrNull() ?: return Result.Unreachable(Result.Reason.SITE_ERROR)

            val location = response.redirectLocation()
            if (location == null) {
                // Durum kodu gövdeden **önce** denetleniyor: 2xx değilse
                // okunacak bir tarif sayfası yok ve "sayfada tarif bulunamadı"
                // demek yalan olurdu.
                response.unreachableReason()?.let { return Result.Unreachable(it) }

                val html = runCatching { response.readLimited() }.getOrNull()
                    ?: return Result.Unreachable(Result.Reason.SITE_ERROR)
                val parsed = JsonLdRecipeParser.parse(html) ?: return Result.NoRecipe

                // Adımsız/malzemesiz bir "tarif" kullanıcıya boş bir kart
                // göstermek olurdu; desteklenmeyen sayfa sayılıyor
                // (issue #150 kabul ölçütü).
                if (!parsed.isUsable) return Result.NoRecipe

                // Kaynak adresi **son** adres: kullanıcı gerçekten okunan
                // sayfayı görmeli, yönlendiren aracıyı değil.
                return Result.Imported(parsed, uri.toString())
            }

            // Göreli `Location` yaygın; mutlaklaştırıp yeniden denetliyoruz.
            val next = runCatching { uri.resolve(location) }.getOrNull()
                ?: return Result.Unreachable(Result.Reason.SITE_ERROR)

            // Reddedilen bir yönlendirme `RejectedUrl` **değil**: kullanıcının
            // verdiği adres geçerliydi ve reddin gerçek sebebini söylemek,
            // saldırganın iç ağı yoklamak için kullanabileceği bir gösterge
            // olurdu (ADR-0023 Karar 2).
            //
            // `SITE_ERROR` seçildi, `NoRecipe` değil: ikisi de sebebi
            // gizliyor ama `NoRecipe` *"sayfada tarif yok"* diyor ve bu
            // **bilinmiyor** — sayfa hiç okunmadı. Örtü, yanlış bir cümle
            // pahasına olmamalı.
            uri = guard.accept(next.toString())
                ?: return Result.Unreachable(Result.Reason.SITE_ERROR)
        }

        // Zincir sınırı aşıldı; döngüde asılı kalmaktansa vazgeçiliyor.
        return Result.Unreachable(Result.Reason.SITE_ERROR)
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
     * karşıdaki sayfanın boyutuna teslim etmemek için.
     */
    private suspend fun HttpResponse.readLimited(): String {
        val response = this

        // İçerik türü HTML değilse ayrıştıracak bir şey yok; indirmeye devam
        // etmek boşuna bant genişliği.
        val contentType = response.contentType()?.contentSubtype?.lowercase()
        if (contentType != null && contentType !in HTML_SUBTYPES) return ""

        val channel = response.bodyAsChannel()
        val buffer = ByteArray(READ_CHUNK_BYTES)
        val collected = StringBuilder()
        var total = 0

        while (total < maxBytes) {
            val read = channel.readAvailable(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            total += read
            collected.append(String(buffer, 0, read, Charsets.UTF_8))
        }
        return collected.toString()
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
