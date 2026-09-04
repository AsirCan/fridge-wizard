package com.fridgewizard.app.data.remote.auth

import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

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
        val integrityToken = integrityTokenProvider.integrityToken()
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

    private suspend fun refreshLocked(): String {
        val integrityToken = integrityTokenProvider.integrityToken()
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

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
        const val REFRESH_MARGIN_MILLIS = 30_000L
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
