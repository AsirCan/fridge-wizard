package com.fridgewizard.backend.security

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Duration
import java.time.Instant
import java.util.Base64

/** Google API'lerine karşı kullanılacak OAuth2 erişim belirteci sağlayıcısı. */
fun interface AccessTokenProvider {
    suspend fun accessToken(): String
}

/**
 * Servis hesabı anahtarıyla OAuth2 erişim belirteci üretir (JWT Bearer akışı).
 *
 * Google'ın istemci kütüphanesi **eklenmedi**: ADR-0006 Karar 5, `:backend`
 * modülünün hosting'e özgü bağımlılık taşımamasını şart koşuyor. Akışın
 * tamamı — RS256 imzalı iddia belirteci ve token uç noktasıyla takas — JVM'in
 * kendi kripto API'si ve modülün zaten kullandığı Ktor istemcisiyle yapılıyor.
 *
 * Belirteç süresi dolana kadar önbellekte tutulur; her istek için yeni takas
 * yapmak hem gecikme hem kota israfı olurdu.
 */
class ServiceAccountTokenProvider(
    private val clientEmail: String,
    privateKeyPem: String,
    private val scope: String,
    private val client: HttpClient,
    private val tokenUri: String = GOOGLE_TOKEN_URI,
    private val clock: () -> Instant = Instant::now,
) : AccessTokenProvider {

    private val privateKey = parsePrivateKey(privateKeyPem)
    private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    private val json = Json { ignoreUnknownKeys = true }

    private val mutex = Mutex()
    private var cached: CachedToken? = null

    override suspend fun accessToken(): String = mutex.withLock {
        val now = clock()
        cached?.takeIf { it.expiresAt.isAfter(now.plus(REFRESH_MARGIN)) }?.let { return it.value }

        val assertion = buildAssertion(now)
        val response = client.submitForm(
            url = tokenUri,
            formParameters = parameters {
                append("grant_type", GRANT_TYPE_JWT_BEARER)
                append("assertion", assertion)
            },
        )
        if (response.status != HttpStatusCode.OK) {
            error("Servis hesabı belirteci alınamadı (HTTP ${response.status.value}).")
        }
        val body = json.parseToJsonElement(response.bodyAsText()).jsonObject
        val token = body["access_token"]?.jsonPrimitive?.content
            ?: error("Token yanıtında access_token yok.")
        val expiresIn = body["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: DEFAULT_EXPIRY_SECONDS

        cached = CachedToken(token, now.plusSeconds(expiresIn))
        token
    }

    /** RS256 imzalı JWT iddia belirteci (Google'ın JWT Bearer akışı). */
    private fun buildAssertion(now: Instant): String {
        val header = encoder.encodeToString("""{"alg":"RS256","typ":"JWT"}""".toByteArray(Charsets.UTF_8))
        val expiry = now.plus(ASSERTION_LIFETIME).epochSecond
        val claims = encoder.encodeToString(
            """{"iss":"$clientEmail","scope":"$scope","aud":"$tokenUri","iat":${now.epochSecond},"exp":$expiry}"""
                .toByteArray(Charsets.UTF_8),
        )
        val signingInput = "$header.$claims"
        val signature = Signature.getInstance("SHA256withRSA").apply {
            initSign(privateKey)
            update(signingInput.toByteArray(Charsets.UTF_8))
        }.sign()
        return "$signingInput.${encoder.encodeToString(signature)}"
    }

    private fun parsePrivateKey(pem: String): java.security.PrivateKey {
        val normalized = pem
            .replace("\\n", "\n")
            .replace("-----BEGIN PRIVATE KEY-----", "")
            .replace("-----END PRIVATE KEY-----", "")
            .replace(Regex("\\s"), "")
        require(normalized.isNotBlank()) { "Servis hesabı özel anahtarı boş." }
        val der = Base64.getDecoder().decode(normalized)
        return KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(der))
    }

    private data class CachedToken(val value: String, val expiresAt: Instant)

    companion object {
        const val GOOGLE_TOKEN_URI = "https://oauth2.googleapis.com/token"
        const val PLAY_INTEGRITY_SCOPE = "https://www.googleapis.com/auth/playintegrity"
        private const val GRANT_TYPE_JWT_BEARER = "urn:ietf:params:oauth:grant-type:jwt-bearer"
        private const val DEFAULT_EXPIRY_SECONDS = 3600L

        /** Süre dolmadan bu kadar önce yenilenir; sınırda yarış olmasın. */
        private val REFRESH_MARGIN: Duration = Duration.ofMinutes(2)
        private val ASSERTION_LIFETIME: Duration = Duration.ofMinutes(30)
    }
}
