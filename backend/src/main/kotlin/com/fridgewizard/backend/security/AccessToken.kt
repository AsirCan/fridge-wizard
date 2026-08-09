package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * BFF'in kendi kısa ömürlü erişim belirteci (ADR-0006 Karar 4, issue #1).
 *
 * Biçim JWT'nin kompakt hâlidir (`base64url(header).base64url(payload).imza`,
 * HMAC-SHA256). Kütüphane eklenmedi: doğrulanan tek bir imza algoritması ve üç
 * alanlık bir yük için JWT kütüphanesi, denetlenmesi gereken yüzeyi
 * büyütmekten başka bir şey yapmazdı. Algoritma header'dan **okunmaz**, sabit
 * kabul edilir — "alg: none" ve algoritma karıştırma sınıfı saldırılar bu
 * yüzden burada mümkün değildir.
 *
 * Belirteç kişisel veri taşımaz: `sub` cihaz bütünlük doğrulamasından türeyen
 * opak bir kimliktir, `iat`/`exp` zaman damgalarıdır.
 */
class AccessTokenService(
    secret: String,
    private val timeToLive: Duration,
    private val clock: () -> Instant = Instant::now,
) {
    init {
        require(secret.length >= MIN_SECRET_LENGTH) {
            "AUTH_TOKEN_SECRET en az $MIN_SECRET_LENGTH karakter olmalıdır " +
                "(kısa sır, HMAC'i kaba kuvvete açık bırakır)."
        }
        require(!timeToLive.isNegative && !timeToLive.isZero) {
            "Belirteç ömrü pozitif olmalıdır."
        }
    }

    private val key = SecretKeySpec(secret.toByteArray(Charsets.UTF_8), HMAC_ALGORITHM)
    private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder: Base64.Decoder = Base64.getUrlDecoder()

    /** Doğrulanmış cihaz için belirteç üretir. */
    fun issue(deviceId: String): IssuedToken {
        val issuedAt = clock()
        val expiresAt = issuedAt.plus(timeToLive)
        val header = encoder.encodeToString(HEADER_JSON.toByteArray(Charsets.UTF_8))
        val payload = encoder.encodeToString(
            """{"sub":"$deviceId","iat":${issuedAt.epochSecond},"exp":${expiresAt.epochSecond}}"""
                .toByteArray(Charsets.UTF_8),
        )
        val signingInput = "$header.$payload"
        val signature = encoder.encodeToString(sign(signingInput))
        return IssuedToken(
            token = "$signingInput.$signature",
            expiresInSeconds = timeToLive.seconds,
        )
    }

    /**
     * Belirteci doğrular ve cihaz kimliğini döner.
     *
     * Hata kodları bilerek 401/403 aralığında tutuldu: istemci
     * `ApiErrorMapper` bu iki durumu `AppError.Unauthorized`'a eşliyor, yani
     * yeni kodlar istemci değişikliği gerektirmiyor.
     */
    fun verify(token: String?): ClientIdentity {
        if (token.isNullOrBlank()) {
            throw ApiException(ApiErrorCode.MISSING_AUTH_TOKEN, "Authorization: Bearer <token> is required.")
        }
        val parts = token.split('.')
        if (parts.size != EXPECTED_PART_COUNT) {
            throw ApiException(ApiErrorCode.INVALID_AUTH_TOKEN, "Malformed access token.")
        }
        val (header, payload, signature) = parts

        val expected = sign("$header.$payload")
        val provided = try {
            decoder.decode(signature)
        } catch (_: IllegalArgumentException) {
            throw ApiException(ApiErrorCode.INVALID_AUTH_TOKEN, "Malformed access token.")
        }
        // Sabit süreli karşılaştırma: imza doğrulaması zamanlama sızdırmamalı.
        if (!MessageDigest.isEqual(expected, provided)) {
            throw ApiException(ApiErrorCode.INVALID_AUTH_TOKEN, "Access token signature is not valid.")
        }

        val claims = decodeClaims(payload)
        if (claims.expiresAtEpochSecond <= clock().epochSecond) {
            // Süre dolması ayrı kodla döner: istemci yenilemeyi bundan anlar.
            throw ApiException(ApiErrorCode.EXPIRED_AUTH_TOKEN, "Access token has expired.")
        }
        return ClientIdentity(id = "device:${claims.subject}")
    }

    private fun sign(input: String): ByteArray =
        Mac.getInstance(HMAC_ALGORITHM).apply { init(key) }.doFinal(input.toByteArray(Charsets.UTF_8))

    /**
     * Yükü elle ayrıştırır. Serileştirme kütüphanesine verilmiyor çünkü yük
     * imzası doğrulanmış olsa da yapı beklenenden sapabilir; burada yalnız iki
     * alan okunur ve tipleri katı biçimde beklenir.
     */
    private fun decodeClaims(payload: String): TokenClaims {
        val json = try {
            String(decoder.decode(payload), Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            throw ApiException(ApiErrorCode.INVALID_AUTH_TOKEN, "Malformed access token.")
        }
        val subject = SUBJECT_PATTERN.find(json)?.groupValues?.get(1)
        val expiresAt = EXPIRY_PATTERN.find(json)?.groupValues?.get(1)?.toLongOrNull()
        if (subject.isNullOrBlank() || expiresAt == null) {
            throw ApiException(ApiErrorCode.INVALID_AUTH_TOKEN, "Access token is missing required claims.")
        }
        return TokenClaims(subject, expiresAt)
    }

    private data class TokenClaims(val subject: String, val expiresAtEpochSecond: Long)

    companion object {
        const val MIN_SECRET_LENGTH = 32
        private const val HMAC_ALGORITHM = "HmacSHA256"
        private const val EXPECTED_PART_COUNT = 3
        private const val HEADER_JSON = """{"alg":"HS256","typ":"JWT"}"""
        private val SUBJECT_PATTERN = Regex(""""sub"\s*:\s*"([^"]*)"""")
        private val EXPIRY_PATTERN = Regex(""""exp"\s*:\s*(\d+)""")
    }
}

/** Belirteç ve istemcinin yenileme zamanlaması için kalan ömür. */
data class IssuedToken(val token: String, val expiresInSeconds: Long)
