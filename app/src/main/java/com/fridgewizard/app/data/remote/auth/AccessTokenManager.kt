package com.fridgewizard.app.data.remote.auth

import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** BFF'in `POST /api/v1/auth/token` isteği (ADR-0008). */
@Serializable
data class AuthTokenRequestDto(val integrityToken: String)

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

    /** Oturum kapatma / veri silme akışları için (issue #18). */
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
