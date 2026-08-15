package com.fridgewizard.backend

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.security.AccessTokenAuthenticator
import com.fridgewizard.backend.security.AccessTokenService
import com.fridgewizard.backend.security.PermissiveIntegrityVerifier
import com.fridgewizard.backend.security.InMemoryRateLimiter
import com.fridgewizard.backend.security.SharedKeyAuthenticator
import com.fridgewizard.backend.security.TokenIssuer
import io.ktor.client.request.header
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * Kısa ömürlü belirteç akışının uçtan uca davranışı (issue #1, ADR-0008).
 *
 * `ContractParityTest` paylaşılan anahtar modunu koruyor; burada üretim modu
 * doğrulanıyor. İki modun **birbirine sızmaması** ayrıca test ediliyor: aksi
 * halde üretimde paylaşılan anahtar da geçerli olurdu ve modun gerekçesi
 * boşa çıkardı.
 */
class AuthTokenFlowTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val secret = "s".repeat(AccessTokenService.MIN_SECRET_LENGTH)
    private var now: Instant = Instant.parse("2026-08-08T12:00:00Z")

    private val sampleRecipeRequest = """
        {"ingredients":[{"name":"yumurta"}],"servings":2,"language":"tr"}
    """.trimIndent()

    /** Üretim modu: bütünlük belirteci → erişim belirteci → korumalı çağrı. */
    private fun ApplicationTestBuilder.installIntegrityMode(
        ttl: Duration = Duration.ofMinutes(15),
        maxRequests: Int = 100,
    ) {
        val accessTokenService = AccessTokenService(secret, ttl, clock = { now })
        application {
            bffModule(
                authenticator = AccessTokenAuthenticator(accessTokenService),
                rateLimiter = InMemoryRateLimiter(maxRequests, Duration.ofMinutes(1)) { now },
                recipeGenerator = DeterministicRecipeGenerator(),
                tokenIssuer = TokenIssuer(PermissiveIntegrityVerifier(), accessTokenService),
            )
        }
    }

    private suspend fun ApplicationTestBuilder.requestToken(
        integrityToken: String = "gecerli-butunluk-belirteci",
    ): HttpResponse = client.post("/api/v1/auth/token") {
        contentType(ContentType.Application.Json)
        setBody("""{"integrityToken":"$integrityToken"}""")
    }

    private suspend fun HttpResponse.body(): JsonObject =
        json.parseToJsonElement(bodyAsText()).jsonObject

    private fun JsonObject.errorCode(): String =
        this["error"]!!.jsonObject["code"]!!.jsonPrimitive.content

    @Test
    fun `butunluk belirteci kisa omurlu erisim belirteciyle takas edilir`() = testApplication {
        installIntegrityMode()

        val response = requestToken()

        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.body()
        assertTrue(body["accessToken"]!!.jsonPrimitive.content.isNotBlank())
        assertEquals("Bearer", body["tokenType"]!!.jsonPrimitive.content)
        assertEquals(900L, body["expiresInSeconds"]!!.jsonPrimitive.content.toLong())
    }

    @Test
    fun `alinan belirtecle korumali cagri gecer`() = testApplication {
        installIntegrityMode()
        val token = requestToken().body()["accessToken"]!!.jsonPrimitive.content

        val response = client.post("/api/v1/recipes/generate") {
            header("Authorization", "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(sampleRecipeRequest)
        }

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun `belirtecsiz korumali cagri 401 doner`() = testApplication {
        installIntegrityMode()

        val response = client.post("/api/v1/recipes/generate") {
            contentType(ContentType.Application.Json)
            setBody(sampleRecipeRequest)
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertEquals(ApiErrorCode.MISSING_AUTH_TOKEN.name, response.body().errorCode())
    }

    /**
     * Üretim modunda `X-API-Key` kabul edilmemeli. İki yolun aynı anda açık
     * olması, paylaşılan anahtarın üretimde de geçerli olması demekti.
     */
    @Test
    fun `uretim modunda paylasilan anahtar kabul edilmez`() = testApplication {
        installIntegrityMode()

        val response = client.post("/api/v1/recipes/generate") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(sampleRecipeRequest)
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertEquals(ApiErrorCode.MISSING_AUTH_TOKEN.name, response.body().errorCode())
    }

    @Test
    fun `suresi dolan belirtec 401 ve EXPIRED kodu doner`() = testApplication {
        installIntegrityMode(ttl = Duration.ofMinutes(15))
        val token = requestToken().body()["accessToken"]!!.jsonPrimitive.content

        now = now.plus(Duration.ofMinutes(16))

        val response = client.post("/api/v1/recipes/generate") {
            header("Authorization", "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(sampleRecipeRequest)
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertEquals(ApiErrorCode.EXPIRED_AUTH_TOKEN.name, response.body().errorCode())
    }

    @Test
    fun `kurcalanmis belirtec 403 doner`() = testApplication {
        installIntegrityMode()
        val token = requestToken().body()["accessToken"]!!.jsonPrimitive.content
        val tampered = token.dropLast(3) + "AAA"

        val response = client.post("/api/v1/recipes/generate") {
            header("Authorization", "Bearer $tampered")
            contentType(ContentType.Application.Json)
            setBody(sampleRecipeRequest)
        }

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertEquals(ApiErrorCode.INVALID_AUTH_TOKEN.name, response.body().errorCode())
    }

    @Test
    fun `bos butunluk belirteci reddedilir`() = testApplication {
        installIntegrityMode()

        val response = requestToken(integrityToken = "")

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertEquals(ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name, response.body().errorCode())
    }

    /** Belirteç uç noktası da kotaya tabi; Play Integrity kotası zorlanamasın. */
    @Test
    fun `belirtec uc noktasi kotaya tabidir`() = testApplication {
        installIntegrityMode(maxRequests = 2)

        repeat(2) { assertEquals(HttpStatusCode.OK, requestToken().status) }
        val limited = requestToken()

        assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        assertNotNull("Retry-After başlığı olmalı", limited.headers["Retry-After"])
    }

    /**
     * Paylaşılan anahtar modunda `/auth/token` **yayımlanmaz**: QA fikstürü ve
     * TestSprite kontrat planı bu modda koşuyor, olmayan uç nokta 404 verir.
     */
    @Test
    fun `paylasilan anahtar modunda belirtec uc noktasi yoktur`() = testApplication {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator("test-key"),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)) { now },
                recipeGenerator = DeterministicRecipeGenerator(),
            )
        }

        val response = requestToken()

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    /** Mevcut paylaşılan anahtar yolu bu değişiklikle kırılmamalı. */
    @Test
    fun `paylasilan anahtar modu calismaya devam eder`() = testApplication {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator("test-key"),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)) { now },
                recipeGenerator = DeterministicRecipeGenerator(),
            )
        }

        val response = client.post("/api/v1/recipes/generate") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(sampleRecipeRequest)
        }

        assertEquals(HttpStatusCode.OK, response.status)
    }
}
