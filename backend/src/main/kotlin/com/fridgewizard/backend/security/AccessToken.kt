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

    /**
     * Doğrulanmış cihaz (ve varsa hesap) için belirteç üretir.
     *
     * [deviceId] bütünlük doğrulamasından, [accountId] Google ile girişten
     * gelir (issue #103). **İki ayrı soruya cevap verirler** — "bu gerçek
     * uygulamamız mı" ve "hangi hesap" — bu yüzden ikisi de taşınır ve biri
     * diğerinin yerine geçmez. Giriş yapılmamışsa [accountId] null'dur ve
     * `uid` alanı yüke hiç yazılmaz.
     */
    fun issue(deviceId: String, accountId: String? = null): IssuedToken {
        // Yük elle kurulduğu için değerlerin JSON'u bozamayacağı **yazıya
        // bağlanır**. Bugün ikisi de base64url türevidir, ama bu bir
        // varsayımdı; alan sayısı ikiye çıkınca varsayım kural olmalı.
        requireSafeClaim(deviceId, "deviceId")
        accountId?.let { requireSafeClaim(it, "accountId") }

        val issuedAt = clock()
        val expiresAt = issuedAt.plus(timeToLive)
        val header = encoder.encodeToString(HEADER_JSON.toByteArray(Charsets.UTF_8))
        val accountField = accountId?.let { ""","uid":"$it"""" }.orEmpty()
        val payload = encoder.encodeToString(
            """{"sub":"$deviceId"$accountField,"iat":${issuedAt.epochSecond},"exp":${expiresAt.epochSecond}}"""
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
        // Hesap bağlıysa kimlik hesaptan türer: kota ve loglama böylece cihaz
        // değişse de aynı kovada kalır. Giriş yapılmamışsa davranış aynen
        // eskisi gibidir (issue #103).
        val accountId = claims.accountId
        return ClientIdentity(
            id = if (accountId != null) "account:$accountId" else "device:${claims.subject}",
            accountId = accountId,
        )
    }

    private fun requireSafeClaim(value: String, name: String) {
        require(SAFE_CLAIM.matches(value)) {
            "$name yalnız [A-Za-z0-9_-] içerebilir; aksi halde belirteç yükü bozulurdu."
        }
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
        // `uid` isteğe bağlıdır: yokluğu giriş yapılmamış demektir, hata değil.
        val accountId = ACCOUNT_PATTERN.find(json)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
        return TokenClaims(subject, expiresAt, accountId)
    }

    private data class TokenClaims(
        val subject: String,
        val expiresAtEpochSecond: Long,
        val accountId: String? = null,
    )

    companion object {
        const val MIN_SECRET_LENGTH = 32
        private const val HMAC_ALGORITHM = "HmacSHA256"
        private const val EXPECTED_PART_COUNT = 3
        private const val HEADER_JSON = """{"alg":"HS256","typ":"JWT"}"""
        private val SUBJECT_PATTERN = Regex(""""sub"\s*:\s*"([^"]*)"""")
        private val EXPIRY_PATTERN = Regex(""""exp"\s*:\s*(\d+)""")
        private val ACCOUNT_PATTERN = Regex(""""uid"\s*:\s*"([^"]*)"""")

        /** Yükü elle kurduğumuz için talep değerleri JSON'u bozamamalı. */
        private val SAFE_CLAIM = Regex("""[A-Za-z0-9_-]{1,64}""")
    }
}

/** Belirteç ve istemcinin yenileme zamanlaması için kalan ömür. */
data class IssuedToken(val token: String, val expiresInSeconds: Long)
