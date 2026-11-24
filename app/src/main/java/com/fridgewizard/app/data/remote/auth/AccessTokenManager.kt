package com.fridgewizard.app.data.remote.auth

import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import retrofit2.HttpException

/** BFF'in `POST /api/v1/auth/token` isteği (ADR-0008). */
@Serializable
data class AuthTokenRequestDto(
    val integrityToken: String,
    /**
     * Credential Manager'dan alınan Google ID token'ı (issue #103).
     * Verilmezse belirteç yalnız cihaza bağlanır — bugünkü davranış.
     */
    val googleIdToken: String? = null,
    /** `POST /api/v1/auth/nonce`'tan alınan değer; [googleIdToken] varsa zorunlu. */
    val nonce: String? = null,
)

/** BFF'in `POST /api/v1/auth/nonce` yanıtı (issue #103). */
@Serializable
data class AuthNonceResponseDto(val nonce: String, val expiresInSeconds: Long)

/** BFF'in belirteç yanıtı. */
@Serializable
data class AuthTokenResponseDto(
    val accessToken: String,
    val expiresInSeconds: Long,
    val tokenType: String = "Bearer",
)

/**
 * Kısa ömürlü erişim belirtecini edinir, saklar ve yeniler (issue #7).
 *
 * **Bellekte tutulur, diske yazılmaz.** Belirtecin ömrü 15 dakika (ADR-0008);
 * kalıcı hale getirmek, çalınabilir bir sırrı uygulama ömründen uzun yaşatmak
 * demek olurdu ve karşılığında kazandığı tek şey uygulama açılışında bir
 * ağ çağrısını atlamak.
 *
 * Eşzamanlı isteklerin hepsi aynı anda belirteç yenilemeye kalkarsa hem Play
 * Integrity hem BFF kotası boşa harcanır; [mutex] ile tek yenileme yapılır ve
 * diğerleri sonucu bekler.
 */
class AccessTokenManager(
    private val integrityTokenProvider: IntegrityTokenProvider,
    private val authApi: AuthApi,
    private val clock: () -> Long = System::currentTimeMillis,
    /**
     * Bütünlük kanıtı için beklenen en uzun süre.
     *
     * Play Integrity çağrısının kendi zaman aşımı yok: Play Hizmetleri yanıt
     * vermezse çağrı **süresiz** askıda kalır. Bu sınıf yenilemeyi [mutex]
     * altında yaptığı için tek bir askıda çağrı, kilidi bırakmadan uygulamanın
     * bütün ağ isteklerini kendi arkasında dondururdu (denetim bulgusu K1).
     */
    private val integrityTimeoutMillis: Long = DEFAULT_INTEGRITY_TIMEOUT_MILLIS,
    /**
     * Play Integrity için sunucu nonce'u kaynağı (denetim bulgusu K6).
     * `null` ise eski davranışla nonce'suz devam edilir.
     */
    private val integrityNonceApi: IntegrityNonceApi? = null,
) {
    private val mutex = Mutex()

    @Volatile
    private var cached: CachedToken? = null

    /** Geçerli belirteci döner; yoksa ya da süresi yaklaştıysa yeniler. */
    suspend fun accessToken(): String = mutex.withLock {
        cached?.takeIf { it.isUsableAt(clock()) }?.let { return it.value }
        refreshLocked()
    }

    /**
     * Mevcut belirteci geçersiz sayıp yeniler.
     *
     * 401 yanıtından sonra çağrılır. [knownStale] ile çağıranın elindeki
     * belirteç verilir: başka bir istek zaten yenilemişse boşuna ikinci kez
     * yenilenmez.
     */
    suspend fun refresh(knownStale: String?): String = mutex.withLock {
        val current = cached
        if (current != null && current.value != knownStale && current.isUsableAt(clock())) {
            // Başka bir çağrı zaten yeniledi; onun sonucunu kullan.
            return current.value
        }
        refreshLocked()
    }

    /**
     * Google ile giriş: ID token'ı bir kez takasa sokar ve önbelleği hesap
     * bağlı belirteçle **değiştirir** (issue #103).
     *
     * Yeni belirteç bir sonraki isteği beklemeden yazılır. Elde tutulan cihaz
     * bağlı belirteç 15 dakikaya kadar kullanılmaya devam etseydi kota yanlış
     * kovaya yazılır ve sunucu loglarında kimlik kesintili görünürdü.
     */
    suspend fun signIn(idToken: String, nonce: String): Unit = mutex.withLock {
        val integrityToken = integrityTokenWithinLimit()
        val response = authApi.exchange(
            AuthTokenRequestDto(
                integrityToken = integrityToken,
                googleIdToken = idToken,
                nonce = nonce,
            ),
        )
        if (response.accessToken.isBlank()) {
            throw IOException("BFF boş erişim belirteci döndürdü.")
        }
        cached = CachedToken(
            value = response.accessToken,
            expiresAtMillis = clock() + response.expiresInSeconds * MILLIS_PER_SECOND,
        )
    }

    /**
     * Oturum kapatma / veri silme akışları için (issue #18, #103).
     *
     * Çıkışta çağrılır: bir sonraki istek hesapsız takas yapar ve cihaz bağlı
     * belirteç alır.
     */
    fun clear() {
        cached = null
    }

    /**
     * Bütünlük kanıtını süre sınırıyla alır; öncesinde sunucu nonce'u ister.
     *
     * Süre dolarsa [IntegrityUnavailableException]: "kanıt alınamadı" ile aynı
     * durumdur ve çağıranlar onu zaten ele alıyor. `withTimeout` yerine
     * `withTimeoutOrNull` bilinçli — `TimeoutCancellationException` bir
     * `CancellationException`'dır ve dışarı sızarsa çağıran onu iptal sanardı.
     */
    private suspend fun integrityTokenWithinLimit(): String {
        val serverNonce = fetchIntegrityNonceOrNull()
        return withTimeoutOrNull(integrityTimeoutMillis) {
            integrityTokenProvider.integrityToken(serverNonce)
        } ?: throw IntegrityUnavailableException(
            "Play Integrity $integrityTimeoutMillis ms içinde yanıt vermedi.",
        )
    }

    /**
     * Sunucudan tek kullanımlık bütünlük nonce'u alır (denetim bulgusu K6).
     *
     * Uç nokta eski sunucuda henüz yoksa (404), ağ kesilirse ya da süre
     * aşılırsa sessizce `null` döner ve istemci nonce'suz devam eder.
     *
     * **426 `UPGRADE_REQUIRED` yutulmaz (issue #237):** sürüm kapısı zaten
     * reddediyorken `null` dönüp devam etmek, boşa Play Integrity kotası
     * yakar ve ancak `/auth/token` adımında yine 426 alır. Koroutin iptali
     * ve 426 yukarı taşınır.
     */
    private suspend fun fetchIntegrityNonceOrNull(): String? {
        val api = integrityNonceApi ?: return null
        return try {
            withTimeoutOrNull(integrityTimeoutMillis) {
                api.integrityNonce().nonce.takeIf { it.isNotBlank() }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (http: HttpException) {
            if (http.code() == HTTP_UPGRADE_REQUIRED) throw http
            null
        } catch (exchange: TokenExchangeException) {
            if (exchange.httpStatus == HTTP_UPGRADE_REQUIRED) throw exchange
            null
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun refreshLocked(): String {
        val integrityToken = integrityTokenWithinLimit()
        val response = authApi.exchange(AuthTokenRequestDto(integrityToken))
        if (response.accessToken.isBlank()) {
            throw IOException("BFF boş erişim belirteci döndürdü.")
        }
        cached = CachedToken(
            value = response.accessToken,
            expiresAtMillis = clock() + response.expiresInSeconds * MILLIS_PER_SECOND,
        )
        return response.accessToken
    }

    private data class CachedToken(val value: String, val expiresAtMillis: Long) {
        /**
         * Süre dolmadan [REFRESH_MARGIN_MILLIS] önce yenilenmiş sayılır:
         * tam sınırda gönderilen bir istek sunucuya vardığında süresi
         * dolmuş olabilir.
         */
        fun isUsableAt(nowMillis: Long): Boolean =
            nowMillis < expiresAtMillis - REFRESH_MARGIN_MILLIS
    }

    companion object {
        /**
         * Klasik Play Integrity isteği birkaç saniye sürebiliyor; sınır onu
         * kesmek için değil, askıda kalan çağrının kilidi süresiz tutmasını
         * önlemek için.
         */
        const val DEFAULT_INTEGRITY_TIMEOUT_MILLIS = 15_000L

        private const val HTTP_UPGRADE_REQUIRED = 426
        private const val MILLIS_PER_SECOND = 1_000L
        private const val REFRESH_MARGIN_MILLIS = 30_000L
    }
}

/** Belirteç takas çağrısı. Retrofit arayüzünden ayrı: testlerde taklit edilebilir. */
fun interface AuthApi {
    suspend fun exchange(request: AuthTokenRequestDto): AuthTokenResponseDto
}

/**
 * Nonce çağrısı (issue #103). [AuthApi]'den ayrı bir arayüz çünkü `fun interface`
 * tek soyut metot alır; ayrıca ikisi de **interceptor'sız** istemciden gitmeli.
 */
fun interface AuthNonceApi {
    suspend fun nonce(): AuthNonceResponseDto
}

/**
 * Bütünlük belirteci için tek kullanımlık sunucu nonce'u çağrısı
 * (denetim bulgusu K6). [AuthApi] ve [AuthNonceApi] gibi **interceptor'sız**
 * istemciden gitmeli; aksi halde belirteç yenileme kilidi altında takası
 * tetiklerdi.
 */
fun interface IntegrityNonceApi {
    suspend fun integrityNonce(): AuthNonceResponseDto
}
