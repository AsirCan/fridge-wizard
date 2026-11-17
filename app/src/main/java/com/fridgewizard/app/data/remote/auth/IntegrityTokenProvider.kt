package com.fridgewizard.app.data.remote.auth

import android.content.Context
import android.util.Base64
import java.security.SecureRandom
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
     * [nonce] verildiğinde Play Integrity isteğine bağlanır (sunucu tarafından
     * üretilmiş tek kullanımlık nonce'un URL-güvenli base64 karşılığı, denetim
     * bulgusu K6). `null` ise sağlayıcı kendi varsayılanına düşer — eski
     * sunucularla geriye uyumluluk için bilinçli bırakıldı.
     *
     * @throws IntegrityUnavailableException Play Services yok/eski ya da
     *   servis geçici olarak yanıt vermiyor.
     */
    suspend fun integrityToken(nonce: String?): String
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
 * [cloudProjectNumber] normalde **gerekmez**: uygulama Play'den kurulduğunda
 * Play Console projesi kullanılır. Numara yalnız **Play dışı** dağıtımda —
 * `adb install` ile kurulan bir debug/staging APK'sı gibi — zorunludur; aksi
 * halde API `-16: The provided cloud project number is invalid` döner.
 *
 * Bu, yerelde giriş akışını denemenin önündeki gerçek engeldi ve ölçülerek
 * bulundu (issue #103). Değer `local.properties`'ten gelir, kaynak kodda
 * tutulmaz; verilmezse davranış eskisi gibi kalır ve Play kurulumları
 * etkilenmez.
 */
class PlayIntegrityTokenProvider(
    private val context: Context,
    private val requestHashProvider: () -> String? = { null },
    private val cloudProjectNumber: Long? = null,
) : IntegrityTokenProvider {

    override suspend fun integrityToken(nonce: String?): String {
        val manager = try {
            IntegrityManagerFactory.create(context.applicationContext)
        } catch (cause: Throwable) {
            throw IntegrityUnavailableException("Play Integrity yöneticisi oluşturulamadı.", cause)
        }

        // Nonce Play Integrity için **zorunludur**; verilmezse `build()`
        // `IllegalStateException: Missing required properties: nonce` fırlatır.
        //
        // İlk hâlinde `requestHashProvider` varsayılanı `{ null }` idi ve
        // `setNonce` hiç çağrılmıyordu — yani bu sağlayıcı **her çağrıda**
        // patlıyordu. Fark edilmemesinin sebebi ölçüldü: debug `shared-key`
        // modunda koştuğu için bu sınıfa hiç girmiyor, birim testleri sahte
        // sağlayıcı kullanıyor ve staging/release gerçek BFF'e karşı hiç
        // denenmemişti (issue #103 çalışılırken cihazda bulundu).
        //
        // Sunucu nonce'u (`nonce`) verilmişse UTF-8 baytları dolgusuz
        // URL-güvenli base64'e çevrilir: Play Integrity yalnız web-safe base64
        // kabul ediyor, sunucu nonce'ları ise `.` içeriyor (denetim bulgusu
        // K6). `nonce == null` ise eski davranış korunur: `requestHashProvider`
        // ya da kriptografik rastgele değer kullanılır.
        val playNonce = if (nonce != null) {
            Base64.encodeToString(
                nonce.toByteArray(Charsets.UTF_8),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
            )
        } else {
            requestHashProvider() ?: randomNonce()
        }
        val request = try {
            IntegrityTokenRequest.builder()
                .setNonce(playNonce)
                .apply { cloudProjectNumber?.let { setCloudProjectNumber(it) } }
                .build()
        } catch (cause: Throwable) {
            throw IntegrityUnavailableException("Play Integrity isteği kurulamadı.", cause)
        }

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

    /**
     * Play Integrity'nin şart koştuğu nonce.
     *
     * URL-güvenli base64, dolgusuz: API base64 dışı karakter kabul etmiyor ve
     * 16–500 karakter arası istiyor. 32 bayt → 43 karakter, aralığın içinde.
     */
    private fun randomNonce(): String {
        val bytes = ByteArray(NONCE_BYTES).also(secureRandom::nextBytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private companion object {
        const val NONCE_BYTES = 32
        val secureRandom = SecureRandom()
    }
}
