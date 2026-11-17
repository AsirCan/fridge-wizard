package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import org.slf4j.LoggerFactory
import java.util.Base64

/**
 * İstemci kimliği doğrulaması (ADR-0006 Karar 4, ADR-0008).
 *
 * İki mod desteklenir ve seçim yapılandırmadadır:
 *
 * - **`shared-key`** — `X-API-Key` başlığı. QA mock fikstürüyle birebir aynı
 *   sözleşme. Yerel geliştirme ve TestSprite kontrat planı buna bağlıdır;
 *   üretimde kullanılmaz.
 * - **`integrity-token`** — `Authorization: Bearer <token>`. Belirteç
 *   `POST /api/v1/auth/token` uç noktasından, Play Integrity doğrulaması
 *   karşılığında alınır. Üretim modu budur.
 *
 * Statik anahtarın üretim için neden yetersiz olduğu ADR-0006'da kayıtlı:
 * APK'ya gömülen her sır çıkarılabilir ve sızdığında rotasyon tüm kurulu
 * istemcileri kırar. Asıl savunma yine de kota ve rate limit'tir — bütünlük
 * doğrulaması maliyeti sınırlar, sıfırlamaz.
 */
fun interface ClientAuthenticator {
    /** Geçersizse [ApiException] fırlatır; geçerliyse çağıran kimliğini döner. */
    fun authenticate(credentials: AuthCredentials): ClientIdentity
}

/** İstekten çıkarılan kimlik bilgileri; hangisinin kullanılacağını mod belirler. */
data class AuthCredentials(
    val apiKey: String? = null,
    val bearerToken: String? = null,
)

/**
 * Kota ve loglama için çağıran kimliği. Kişisel veri taşımaz.
 *
 * [accountId] Google ile giriş yapılmışsa doludur (issue #103) ve **ham Google
 * `sub` değildir**: HMAC'lenmiş bir türevdir, yani depoya ya da loga düşse bile
 * hesabı geri vermez.
 */
data class ClientIdentity(val id: String, val accountId: String? = null)

/**
 * Paylaşılan anahtar doğrulaması. Anahtar **ortam değişkeninden** okunur;
 * kaynak kodda ve APK'da sabit anahtar yoktur.
 */
class SharedKeyAuthenticator(private val expectedKey: String) : ClientAuthenticator {

    init {
        require(expectedKey.isNotBlank()) {
            "API anahtarı boş olamaz; FRIDGE_WIZARD_API_KEY ortam değişkenini ayarlayın."
        }
    }

    override fun authenticate(credentials: AuthCredentials): ClientIdentity {
        val apiKey = credentials.apiKey
        if (apiKey.isNullOrEmpty()) {
            throw ApiException(ApiErrorCode.MISSING_API_KEY, "X-API-Key header is required.")
        }
        // Sabit süreli karşılaştırma: anahtar uzunluğu/önekini zamanlama
        // üzerinden sızdırmamak için.
        if (!constantTimeEquals(apiKey, expectedKey)) {
            throw ApiException(ApiErrorCode.INVALID_API_KEY, "The provided API key is not valid.")
        }
        return ClientIdentity(id = "shared-key")
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        val aBytes = a.encodeToByteArray()
        val bBytes = b.encodeToByteArray()
        var result = aBytes.size xor bBytes.size
        val max = maxOf(aBytes.size, bBytes.size)
        for (i in 0 until max) {
            val x = aBytes.getOrElse(i) { 0 }.toInt()
            val y = bBytes.getOrElse(i) { 0 }.toInt()
            result = result or (x xor y)
        }
        return result == 0
    }
}

/**
 * Kısa ömürlü erişim belirteci doğrulaması (üretim modu).
 *
 * `X-API-Key` bu modda **kabul edilmez**: iki yolun aynı anda açık olması,
 * paylaşılan anahtarın üretimde de geçerli olması demekti ve modun tüm
 * gerekçesini boşa çıkarırdı.
 */
class AccessTokenAuthenticator(
    private val accessTokenService: AccessTokenService,
) : ClientAuthenticator {

    override fun authenticate(credentials: AuthCredentials): ClientIdentity =
        accessTokenService.verify(credentials.bearerToken)
}

/**
 * Bütünlük belirtecini kısa ömürlü erişim belirteciyle takas eder.
 *
 * Doğrulama ile belirteç üretimini tek yerde birleştirir; rota katmanı
 * doğrulamanın nasıl yapıldığını bilmez.
 */
class TokenIssuer(
    private val integrityVerifier: IntegrityVerifier,
    private val accessTokenService: AccessTokenService,
    /** Google ile giriş yapılandırılmamışsa null; o zaman hesap yolu kapalıdır. */
    private val googleIdentityVerifier: GoogleIdentityVerifier? = null,
    private val nonceService: AuthNonceService? = null,
    private val accountIdHasher: AccountIdHasher? = null,
    /**
     * Play Integrity belirtecinin taşıdığı sunucu nonce'unu doğrular
     * (denetim bulgusu K6). `null` ise bütünlük nonce'u kontrol edilmez
     * (mevcut davranış korunur).
     */
    private val integrityNonceService: AuthNonceService? = null,
    /**
     * `true` ise sunucu nonce'u taşımayan bütünlük belirteçleri reddedilir.
     * İstemci sürümü kullanıcılara ulaşana dek `false` tutulmalıdır.
     */
    private val requireIntegrityNonce: Boolean = false,
) {
    private val logger = LoggerFactory.getLogger(TokenIssuer::class.java)

    /**
     * [googleIdToken] verilmişse hesap da doğrulanır (issue #103).
     *
     * Bütünlük doğrulaması **her durumda** yapılır: giriş, Play Integrity'nin
     * yerine geçmez, üstüne biner.
     */
    suspend fun issue(
        integrityToken: String,
        googleIdToken: String? = null,
        nonce: String? = null,
    ): IssuedToken {
        val device = integrityVerifier.verify(integrityToken)
        verifyIntegrityNonce(device.requestNonce)
        if (googleIdToken.isNullOrBlank()) {
            return accessTokenService.issue(device.deviceId)
        }

        val verifier = googleIdentityVerifier
        val nonces = nonceService
        val hasher = accountIdHasher
        if (verifier == null || nonces == null || hasher == null) {
            // Yapılandırma eksikken sessizce "hesabı yok say" davranışı olmaz:
            // istemci giriş yaptığını sanır, sunucu cihaz belirteci verir ve
            // uyuşmazlık ancak çok sonra fark edilirdi.
            throw ApiException(
                ApiErrorCode.GOOGLE_ID_TOKEN_INVALID,
                "Google sign-in is not configured on this server.",
            )
        }

        nonces.consume(nonce)
        val account = verifier.verify(googleIdToken, nonce!!)
        return accessTokenService.issue(device.deviceId, hasher.hash(account.subject))
    }

    /**
     * Play Integrity kararındaki `requestDetails.nonce` alanını sunucu
     * nonce'uyla doğrular (denetim bulgusu K6).
     *
     * İstemci, nokta içeren sunucu nonce'unu Play Integrity'nin URL-güvenli
     * base64 şartını karşılamak için dolgusuz base64url ile gönderir; burada
     * UTF-8'e geri çözülüp tek kullanımlık depodan tüketilir.
     */
    private suspend fun verifyIntegrityNonce(requestNonce: String?) {
        val service = integrityNonceService ?: return

        // Eski istemci de nonce **gönderir**: Play Integrity nonce'u zorunlu
        // tutar ve eski sürüm 32 baytlık rastgele bir değer üretir. Yani
        // "nonce var" ile "sunucu nonce'u var" aynı şey değil. Sunucu
        // nonce'unun biçimine (`rastgele.sonKullanma.imza`) uymayan her değer
        // eski istemci sayılır; yalnız **biçimi tutan ama geçersiz** olan
        // (süresi dolmuş, imzası tutmayan, ikinci kez kullanılan) reddedilir.
        // İlk yazımda biçimsiz değer de reddediliyordu ve bu, zorunluluk kapalıyken
        // bile bütün eski istemcileri kilitlerdi.
        val serverNonce = requestNonce?.let(::decodeServerNonce)
        if (serverNonce == null) {
            if (requireIntegrityNonce) throw invalidIntegrityNonce()
            logger.info("bütünlük belirteci sunucu nonce'u taşımıyor; eski istemci")
            return
        }

        try {
            service.consume(serverNonce)
        } catch (cause: ApiException) {
            if (cause.code == ApiErrorCode.GOOGLE_NONCE_INVALID.name) throw invalidIntegrityNonce()
            throw cause
        }
    }

    /** base64url'den çözülen değer sunucu nonce'u biçimindeyse onu, değilse `null` döner. */
    private fun decodeServerNonce(raw: String): String? {
        val decoded = try {
            String(Base64.getUrlDecoder().decode(raw), Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            return null
        }
        return decoded.takeIf { SERVER_NONCE_SHAPE.matches(it) }
    }

    private fun invalidIntegrityNonce() =
        ApiException(ApiErrorCode.INTEGRITY_VERIFICATION_FAILED, "Integrity nonce is not valid.")

    private companion object {
        /** `AuthNonceService.issue()` çıktısının biçimi. */
        val SERVER_NONCE_SHAPE = Regex("""[A-Za-z0-9_-]{16,64}\.[0-9]{1,12}\.[A-Za-z0-9_-]{20,64}""")
    }
}
