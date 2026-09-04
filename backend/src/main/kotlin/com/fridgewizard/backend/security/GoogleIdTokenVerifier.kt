package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.security.Signature
import java.time.Duration
import java.time.Instant
import java.util.Base64

/**
 * Google ID token doğrulaması (issue #103, ADR-0021).
 *
 * Play Integrity "bu istek gerçek uygulamamızdan mı geliyor?" sorusunu, bu
 * doğrulama "hangi hesap?" sorusunu yanıtlar. **İki ayrı soru, ikisi de
 * gerekli**; bu sınıf birincinin yerine geçmez.
 */
fun interface GoogleIdentityVerifier {
    /**
     * Doğrularsa hesabı döner; aksi halde [ApiException] fırlatır.
     *
     * [expectedNonce] bilerek zorunludur: isteğe bağlı olsaydı çağıranın onu
     * geçmeyi unutması, tekrar saldırısı korumasını sessizce kapatırdı.
     */
    suspend fun verify(idToken: String, expectedNonce: String): VerifiedAccount
}

/**
 * Doğrulanmış Google hesabı.
 *
 * **Yalnız `sub` taşınır.** E-posta kullanıcı tarafından değiştirilebilir ve
 * yeniden kullanılabilir; `sub` Google hesapları arasında benzersizdir ve asla
 * yeniden atanmaz. Ad, e-posta ve avatar token'da bulunsa da **okunmaz bile** —
 * okunmayan veri loglanamaz, sızdırılamaz ve Data Safety yüzeyini büyütmez.
 */
data class VerifiedAccount(val subject: String)

class GoogleIdTokenVerifier(
    private val expectedAudience: String,
    private val jwks: GoogleJwksProvider,
    private val clock: () -> Instant = Instant::now,
    private val clockSkew: Duration = DEFAULT_CLOCK_SKEW,
) : GoogleIdentityVerifier {

    private val logger = LoggerFactory.getLogger(GoogleIdTokenVerifier::class.java)
    private val json = Json { ignoreUnknownKeys = true }
    private val decoder: Base64.Decoder = Base64.getUrlDecoder()

    init {
        require(expectedAudience.isNotBlank()) {
            "GOOGLE_WEB_CLIENT_ID boş olamaz; `aud` kontrolü olmadan başka bir " +
                "uygulamaya verilmiş token bu serviste geçerli olurdu."
        }
    }

    override suspend fun verify(idToken: String, expectedNonce: String): VerifiedAccount {
        val parts = idToken.split('.')
        if (parts.size != EXPECTED_PART_COUNT) {
            throw invalid("Malformed ID token.")
        }
        val (headerSegment, payloadSegment, signatureSegment) = parts

        val header = decodeObject(headerSegment)

        // Algoritma **beyaz listeyle** okunur. `AccessTokenService` kendi
        // belirtecinde algoritmayı hiç okumuyor çünkü tek imzalayan biziz;
        // burada imzalayan Google ve `kid` rotasyonu var, yani header okunmak
        // zorunda. Beyaz liste olmadan `alg: none` (imza yok) ve `HS256`
        // (açık anahtarı HMAC sırrı sanma) saldırıları açılırdı.
        val algorithm = header["alg"]?.jsonPrimitive?.contentOrNull()
        if (algorithm != GoogleJwksProvider.RS256) {
            logger.warn("ID token beklenmeyen alg ile geldi: {}", algorithm)
            throw invalid("Unsupported ID token algorithm.")
        }

        val kid = header["kid"]?.jsonPrimitive?.contentOrNull()
            ?: throw invalid("ID token header is missing kid.")

        val key = jwks.keyFor(kid) ?: throw invalid("ID token signing key is not known.")

        val signature = try {
            decoder.decode(signatureSegment)
        } catch (_: IllegalArgumentException) {
            throw invalid("Malformed ID token signature.")
        }

        val signatureValid = try {
            Signature.getInstance(SIGNATURE_ALGORITHM).apply {
                initVerify(key)
                update("$headerSegment.$payloadSegment".toByteArray(Charsets.UTF_8))
            }.verify(signature)
        } catch (cause: Exception) {
            logger.warn("ID token imza doğrulaması hata verdi: {}", cause::class.simpleName)
            false
        }
        if (!signatureValid) {
            throw invalid("ID token signature is not valid.")
        }

        // Talepler **yalnız imza doğrulandıktan sonra** okunur: imzasız bir
        // yükten alınan `sub`, saldırganın yazdığı metinden başka bir şey değildir.
        val claims = decodeObject(payloadSegment)

        val issuer = claims["iss"]?.jsonPrimitive?.contentOrNull()
        if (issuer !in VALID_ISSUERS) {
            throw invalid("Unexpected ID token issuer.")
        }

        val audience = claims["aud"]?.jsonPrimitive?.contentOrNull()
        if (audience != expectedAudience) {
            // Kontrol edilmezse **başka bir uygulamaya verilmiş** token bu
            // serviste geçerli olurdu; bu doğrulamanın en kritik adımı budur.
            throw invalid("ID token was not issued for this application.")
        }

        val now = clock()
        val expiresAt = claims["exp"]?.jsonPrimitive?.contentOrNull()?.toLongOrNull()
            ?: throw invalid("ID token is missing exp.")
        if (Instant.ofEpochSecond(expiresAt).isBefore(now.minus(clockSkew))) {
            throw invalid("ID token has expired.")
        }

        val issuedAt = claims["iat"]?.jsonPrimitive?.contentOrNull()?.toLongOrNull()
            ?: throw invalid("ID token is missing iat.")
        if (Instant.ofEpochSecond(issuedAt).isAfter(now.plus(clockSkew))) {
            throw invalid("ID token was issued in the future.")
        }

        val nonce = claims["nonce"]?.jsonPrimitive?.contentOrNull()
        if (nonce == null || !constantTimeEquals(nonce, expectedNonce)) {
            // Ayrı kod: "nonce tutmadı" ile "imza geçersiz" farklı olaylardır
            // ve operasyonda ayrı ayrı izlenebilmeleri gerekir.
            throw ApiException(
                ApiErrorCode.GOOGLE_NONCE_INVALID,
                "ID token nonce does not match the issued nonce.",
            )
        }

        val subject = claims["sub"]?.jsonPrimitive?.contentOrNull()
        if (subject.isNullOrBlank()) {
            throw invalid("ID token is missing sub.")
        }

        return VerifiedAccount(subject = subject)
    }

    private fun decodeObject(segment: String): kotlinx.serialization.json.JsonObject {
        val raw = try {
            String(decoder.decode(segment), Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            throw invalid("Malformed ID token segment.")
        }
        // Dışarıdan gelen JSON regex'le okunmaz. `AccessTokenService` kendi
        // ürettiği üç alanlık yükü regex'le okuyabiliyor; burada yük saldırgan
        // kontrolünde ve yapısı beklenenden sapabilir.
        return try {
            json.parseToJsonElement(raw).jsonObject
        } catch (_: Exception) {
            throw invalid("Malformed ID token segment.")
        }
    }

    private fun invalid(message: String) = ApiException(ApiErrorCode.GOOGLE_ID_TOKEN_INVALID, message)

    /** Nonce karşılaştırması zamanlama sızdırmamalı. */
    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    private fun kotlinx.serialization.json.JsonPrimitive.contentOrNull(): String? =
        if (this is kotlinx.serialization.json.JsonNull) null else content

    companion object {
        private const val EXPECTED_PART_COUNT = 3
        private const val SIGNATURE_ALGORITHM = "SHA256withRSA"

        /**
         * Google iki biçimi de yayımlıyor; ikisi de geçerlidir.
         * Yalnız birini kabul etmek, hiçbir güvenlik kazancı olmadan gerçek
         * kullanıcıları reddetmek olurdu.
         */
        private val VALID_ISSUERS = setOf("accounts.google.com", "https://accounts.google.com")

        /** Cihaz ve sunucu saatleri arasındaki makul sapma payı. */
        private val DEFAULT_CLOCK_SKEW: Duration = Duration.ofMinutes(2)
    }
}
