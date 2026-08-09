package com.fridgewizard.app.data.remote.auth

import android.content.Context
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.IntegrityTokenRequest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Cihazın "bu istek gerçek uygulamamızdan geliyor" kanıtını üretir
 * (issue #7, ADR-0006 Karar 4).
 *
 * Kullanıcıdan hesap açması istenmez; Play Integrity, kimlik yerine
 * **bütünlük** sinyali verir. Kanıt sunucuda doğrulanır (ADR-0008) ve
 * karşılığında kısa ömürlü erişim belirteci alınır.
 *
 * Arayüz olarak ayrıldı: testler Play Services'a bağlı kalmadan token
 * akışını koşabilsin diye.
 */
fun interface IntegrityTokenProvider {
    /**
     * Bütünlük belirteci üretir.
     *
     * @throws IntegrityUnavailableException Play Services yok/eski ya da
     *   servis geçici olarak yanıt vermiyor.
     */
    suspend fun integrityToken(): String
}

/**
 * Bütünlük kanıtı alınamadı.
 *
 * Kimlik doğrulama **başarısızlığından ayrı** tutulur: cihazda Play Services
 * olmaması "sahte istemci" demek değildir ve kullanıcıya öyle gösterilmemeli.
 */
class IntegrityUnavailableException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * Play Integrity API uygulaması.
 *
 * `cloudProjectNumber` **verilmiyor**: uygulama Play'den kurulduğunda Play
 * Console projesi kullanılır ve ayrıca bir numara gerekmez. Numara yalnız
 * Play dışı dağıtımda (ör. doğrudan APK) gerekir; o senaryo ürün kapsamında
 * değil.
 */
class PlayIntegrityTokenProvider(
    private val context: Context,
    private val requestHashProvider: () -> String? = { null },
) : IntegrityTokenProvider {

    override suspend fun integrityToken(): String {
        val manager = try {
            IntegrityManagerFactory.create(context.applicationContext)
        } catch (cause: Throwable) {
            throw IntegrityUnavailableException("Play Integrity yöneticisi oluşturulamadı.", cause)
        }

        val request = IntegrityTokenRequest.builder()
            .apply { requestHashProvider()?.let { setNonce(it) } }
            .build()

        return suspendCancellableCoroutine { continuation ->
            manager.requestIntegrityToken(request)
                .addOnSuccessListener { response ->
                    val token = response.token()
                    if (token.isNullOrBlank()) {
                        continuation.resumeWithException(
                            IntegrityUnavailableException("Play Integrity boş belirteç döndürdü."),
                        )
                    } else {
                        continuation.resume(token)
                    }
                }
                .addOnFailureListener { cause ->
                    continuation.resumeWithException(
                        IntegrityUnavailableException(
                            "Play Integrity belirteci alınamadı: ${cause.message}",
                            cause,
                        ),
                    )
                }
        }
    }
}
