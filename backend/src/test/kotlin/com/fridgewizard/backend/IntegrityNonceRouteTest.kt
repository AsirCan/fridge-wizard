package com.fridgewizard.backend

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.security.AccessTokenAuthenticator
import com.fridgewizard.backend.security.AccessTokenService
import com.fridgewizard.backend.security.AuthNonceService
import com.fridgewizard.backend.security.InMemoryRateLimiter
import com.fridgewizard.backend.security.IntegrityVerifier
import com.fridgewizard.backend.security.NonceSingleUseStore
import com.fridgewizard.backend.security.PermissiveIntegrityVerifier
import com.fridgewizard.backend.security.SharedKeyAuthenticator
import com.fridgewizard.backend.security.TokenIssuer
import com.fridgewizard.backend.security.VerifiedDevice
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.Base64

/**
 * `/api/v1/auth/integrity-nonce` rotası, uçtan uca akış ve `INTEGRITY_NONCE_REQUIRED`
 * yapılandırma ayrıştırması (denetim bulgusu K6).
 */
class IntegrityNonceRouteTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val secret = "s".repeat(AccessTokenService.MIN_SECRET_LENGTH)
    private val now: Instant = Instant.parse("2026-11-17T12:00:00Z")

    private class InMemoryNonceStore : NonceSingleUseStore {
        private val seen = mutableSetOf<String>()
        override suspend fun claim(key: String, ttl: Duration): Boolean = seen.add(key)
    }

    private fun ApplicationTestBuilder.installIntegrityServer(
        wireNonceService: Boolean = true,
        requireIntegrityNonce: Boolean = false,
        maxIpRequests: Int = 100,
    ) {
        val accessTokenService = AccessTokenService(secret, Duration.ofMinutes(15), clock = { now })
        val integrityNonceService = if (wireNonceService) {
            AuthNonceService(
                authTokenSecret = secret,
                clock = { now },
                singleUseStore = InMemoryNonceStore(),
                domain = AuthNonceService.INTEGRITY_DOMAIN,
            )
        } else {
            null
        }
        val delegate = PermissiveIntegrityVerifier()
        // Play Services taklidi: istemcinin gönderdiği base64url nonce'u kararın
        // `requestNonce` alanı olarak geri yansıtır.
        val echoingVerifier = IntegrityVerifier { integrityToken ->
            VerifiedDevice(
                deviceId = delegate.verify(integrityToken).deviceId,
                requestNonce = integrityToken,
            )
        }
        val limiter = InMemoryRateLimiter(maxIpRequests, Duration.ofMinutes(1)) { now }

        application {
            bffModule(
                authenticator = AccessTokenAuthenticator(accessTokenService),
                rateLimiter = limiter,
                recipeGenerator = DeterministicRecipeGenerator(),
                tokenIssuer = TokenIssuer(
                    integrityVerifier = echoingVerifier,
                    accessTokenService = accessTokenService,
                    integrityNonceService = integrityNonceService,
                    requireIntegrityNonce = requireIntegrityNonce,
                ),
                ipRateLimiter = limiter,
                integrityNonceService = integrityNonceService,
            )
        }
    }

    private suspend fun HttpResponse.jsonBody(): JsonObject =
        json.parseToJsonElement(bodyAsText()).jsonObject

    @Test
    fun `baglandiginda integrity nonce uc noktasi 200 ve beklenen alanlari doner`() = testApplication {
        installIntegrityServer(wireNonceService = true)

        val response = client.post("/api/v1/auth/integrity-nonce")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.jsonBody()
        assertTrue(body["nonce"]!!.jsonPrimitive.content.isNotBlank())
        assertEquals(AuthNonceService.DEFAULT_TTL.seconds, body["expiresInSeconds"]!!.jsonPrimitive.content.toLong())
    }

    @Test
    fun `integrityNonceService verilmezse uc nokta 404 doner`() = testApplication {
        installIntegrityServer(wireNonceService = false)

        val response = client.post("/api/v1/auth/integrity-nonce")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun `paylasilan anahtar modunda integrity nonce uc noktasi 404 doner`() = testApplication {
        val integrityNonceService = AuthNonceService(
            authTokenSecret = secret,
            clock = { now },
            domain = AuthNonceService.INTEGRITY_DOMAIN,
        )
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator("test-key"),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)) { now },
                recipeGenerator = DeterministicRecipeGenerator(),
                tokenIssuer = null,
                integrityNonceService = integrityNonceService,
            )
        }

        val response = client.post("/api/v1/auth/integrity-nonce")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun `integrity nonce uc noktasi adres kotasina tabidir`() = testApplication {
        installIntegrityServer(wireNonceService = true, maxIpRequests = 1)

        assertEquals(HttpStatusCode.OK, client.post("/api/v1/auth/integrity-nonce").status)
        val limited = client.post("/api/v1/auth/integrity-nonce")

        assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        assertNotNull("Retry-After başlığı olmalı", limited.headers["Retry-After"])
    }

    @Test
    fun `tam akis alinan nonce u base64url ile tasiyip belirtec alir ve tekrari reddeder`() = testApplication {
        installIntegrityServer(wireNonceService = true, requireIntegrityNonce = true)

        val nonceResponse = client.post("/api/v1/auth/integrity-nonce")
        assertEquals(HttpStatusCode.OK, nonceResponse.status)
        val serverNonce = nonceResponse.jsonBody()["nonce"]!!.jsonPrimitive.content
        val encodedPlayNonce = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(serverNonce.toByteArray(Charsets.UTF_8))

        val tokenResponse = client.post("/api/v1/auth/token") {
            contentType(ContentType.Application.Json)
            setBody("""{"integrityToken":"$encodedPlayNonce"}""")
        }

        assertEquals(HttpStatusCode.OK, tokenResponse.status)
        assertTrue(tokenResponse.jsonBody()["accessToken"]!!.jsonPrimitive.content.isNotBlank())

        // Aynı bütünlük belirtecinin tekrar oynatılması tek kullanımlık depoya takılmalı.
        val replay = client.post("/api/v1/auth/token") {
            contentType(ContentType.Application.Json)
            setBody("""{"integrityToken":"$encodedPlayNonce"}""")
        }
        assertEquals(HttpStatusCode.Forbidden, replay.status)
        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            replay.jsonBody()["error"]!!.jsonObject["code"]!!.jsonPrimitive.content,
        )
    }

    // --- ServerConfig: INTEGRITY_NONCE_REQUIRED ayrıştırması ----------------

    private val minimalEnv = mapOf("FRIDGE_WIZARD_API_KEY" to "anahtar")

    @Test
    fun `INTEGRITY_NONCE_REQUIRED varsayilan olarak false okunur`() {
        assertFalse(ServerConfig.fromEnvironment(minimalEnv).requireIntegrityNonce)
        assertFalse(ServerConfig.fromEnvironment(minimalEnv + ("INTEGRITY_NONCE_REQUIRED" to "  ")).requireIntegrityNonce)
    }

    @Test
    fun `INTEGRITY_NONCE_REQUIRED true ve FALSE degerlerini okur`() {
        assertTrue(ServerConfig.fromEnvironment(minimalEnv + ("INTEGRITY_NONCE_REQUIRED" to "true")).requireIntegrityNonce)
        assertFalse(ServerConfig.fromEnvironment(minimalEnv + ("INTEGRITY_NONCE_REQUIRED" to "FALSE")).requireIntegrityNonce)
        assertTrue(ServerConfig.fromEnvironment(minimalEnv + ("INTEGRITY_NONCE_REQUIRED" to " True ")).requireIntegrityNonce)
    }

    @Test
    fun `INTEGRITY_NONCE_REQUIRED gecersiz degerde IllegalStateException firlatir`() {
        val error = runCatching {
            ServerConfig.fromEnvironment(minimalEnv + ("INTEGRITY_NONCE_REQUIRED" to "evet"))
        }.exceptionOrNull()

        assertTrue("IllegalStateException bekleniyordu, gelen: $error", error is IllegalStateException)
        assertTrue(
            "Hata mesajı değişkeni adlandırmalı: ${error?.message}",
            error?.message?.contains("INTEGRITY_NONCE_REQUIRED") == true,
        )
    }
}
