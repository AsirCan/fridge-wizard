package com.fridgewizard.backend

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.security.AccessTokenAuthenticator
import com.fridgewizard.backend.security.AccessTokenService
import com.fridgewizard.backend.security.AccountIdHasher
import com.fridgewizard.backend.security.AccountQuota
import com.fridgewizard.backend.security.AuthNonceService
import com.fridgewizard.backend.security.GoogleIdTokenFixtures
import com.fridgewizard.backend.security.GoogleIdTokenVerifier
import com.fridgewizard.backend.security.GoogleJwksProvider
import com.fridgewizard.backend.security.PermissiveIntegrityVerifier
import com.fridgewizard.backend.security.InMemoryRateLimiter
import com.fridgewizard.backend.security.SharedKeyAuthenticator
import com.fridgewizard.backend.security.TokenIssuer
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Duration
import java.time.Instant
import java.util.Base64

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
        accountQuota: AccountQuota? = null,
    ) {
        val accessTokenService = AccessTokenService(secret, ttl, clock = { now })
        application {
            bffModule(
                authenticator = AccessTokenAuthenticator(accessTokenService),
                rateLimiter = InMemoryRateLimiter(maxRequests, Duration.ofMinutes(1)) { now },
                recipeGenerator = DeterministicRecipeGenerator(),
                tokenIssuer = TokenIssuer(PermissiveIntegrityVerifier(), accessTokenService),
                accountQuota = accountQuota,
            )
        }
    }

    /** Günlük pencereli, tek istekli hesap kotası; kapının işlediği anı görünür kılar. */
    private fun dailyAccountQuota(limit: Int = 1) = AccountQuota(
        limiter = InMemoryRateLimiter(limit, Duration.ofDays(1)) { now },
        limit = limit,
        window = Duration.ofDays(1),
    )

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

    // --- Google ile giriş (issue #103, ADR-0021) ---

    private val googleKeyPair = GoogleIdTokenFixtures.generateKeyPair()

    /** Üretim modu + Google ile giriş etkin. */
    private fun ApplicationTestBuilder.installGoogleSignIn(
        accountQuota: AccountQuota? = null,
    ): AuthNonceService {
        val accessTokenService = AccessTokenService(secret, Duration.ofMinutes(15), clock = { now })
        val nonceService = AuthNonceService(secret, clock = { now })
        val engine = MockEngine {
            respond(
                content = GoogleIdTokenFixtures.jwksJson(googleKeyPair.public as RSAPublicKey),
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        application {
            bffModule(
                authenticator = AccessTokenAuthenticator(accessTokenService),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)) { now },
                recipeGenerator = DeterministicRecipeGenerator(),
                tokenIssuer = TokenIssuer(
                    integrityVerifier = PermissiveIntegrityVerifier(),
                    accessTokenService = accessTokenService,
                    googleIdentityVerifier = GoogleIdTokenVerifier(
                        expectedAudience = GoogleIdTokenFixtures.WEB_CLIENT_ID,
                        jwks = GoogleJwksProvider(client = HttpClient(engine), clock = { now }),
                        clock = { now },
                    ),
                    nonceService = nonceService,
                    accountIdHasher = AccountIdHasher("t".repeat(AccountIdHasher.MIN_SALT_LENGTH)),
                ),
                nonceService = nonceService,
                accountQuota = accountQuota,
            )
        }
        return nonceService
    }

    private fun googleIdToken(nonce: String) = GoogleIdTokenFixtures.idToken(
        privateKey = googleKeyPair.private as RSAPrivateKey,
        nonce = nonce,
        issuedAt = now.minusSeconds(30),
        expiresAt = now.plusSeconds(3600),
    )

    private suspend fun ApplicationTestBuilder.exchange(
        googleIdToken: String?,
        nonce: String?,
        /**
         * Play Integrity her çağrıda farklı bir belirteç döndürür ve cihaz
         * kimliği onun özetidir (issue #146). Varsayılan sabit değer eski
         * testleri değiştirmiyor; farklı değer vermek "başka bir cihaz / başka
         * bir takas" demektir.
         */
        integrityToken: String = "gecerli-butunluk-belirteci",
    ): HttpResponse = client.post("/api/v1/auth/token") {
        contentType(ContentType.Application.Json)
        val google = googleIdToken?.let { ""","googleIdToken":"$it"""" }.orEmpty()
        val n = nonce?.let { ""","nonce":"$it"""" }.orEmpty()
        setBody("""{"integrityToken":"$integrityToken"$google$n}""")
    }

    @Test
    fun `nonce uc noktasi nonce uretir`() = testApplication {
        installGoogleSignIn()

        val response = client.post("/api/v1/auth/nonce")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.body()
        assertTrue(body["nonce"]!!.jsonPrimitive.content.isNotBlank())
        assertEquals(120L, body["expiresInSeconds"]!!.jsonPrimitive.content.toLong())
    }

    @Test
    fun `hesap bagli takas account kimligi uretir`() = testApplication {
        installGoogleSignIn()
        val nonce = client.post("/api/v1/auth/nonce").body()["nonce"]!!.jsonPrimitive.content

        val response = exchange(googleIdToken(nonce), nonce)

        assertEquals(HttpStatusCode.OK, response.status)
        // Belirtecin taşıdığı kimlik doğrulanır: `uid` varsa kota hesaba düşer.
        val token = response.body()["accessToken"]!!.jsonPrimitive.content
        val identity = AccessTokenService(secret, Duration.ofMinutes(15)) { now }.verify(token)
        assertTrue("Kimlik hesaptan türemeli, gelen: ${identity.id}", identity.id.startsWith("account:"))
        assertNotNull(identity.accountId)
    }

    @Test
    fun `googleIdToken varken nonce zorunludur`() = testApplication {
        installGoogleSignIn()

        val response = exchange(googleIdToken("herhangi"), nonce = null)

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertEquals(ApiErrorCode.GOOGLE_NONCE_INVALID.name, response.body().errorCode())
    }

    @Test
    fun `nonce uyusmazligi reddedilir`() = testApplication {
        installGoogleSignIn()
        val nonce = client.post("/api/v1/auth/nonce").body()["nonce"]!!.jsonPrimitive.content
        val other = client.post("/api/v1/auth/nonce").body()["nonce"]!!.jsonPrimitive.content

        // Token başka bir nonce'la üretildi; sunucu kendi verdiğiyle karşılaştırır.
        val response = exchange(googleIdToken(other), nonce)

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertEquals(ApiErrorCode.GOOGLE_NONCE_INVALID.name, response.body().errorCode())
    }

    @Test
    fun `giris yapilandirilmamisken googleIdToken reddedilir`() = testApplication {
        // Sessizce "hesabı yok say" olmaz: istemci giriş yaptığını sanır,
        // sunucu cihaz belirteci verir ve uyuşmazlık çok sonra fark edilirdi.
        installIntegrityMode()

        val response = exchange(googleIdToken("nonce"), "nonce")

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertEquals(ApiErrorCode.GOOGLE_ID_TOKEN_INVALID.name, response.body().errorCode())
    }

    @Test
    fun `giris yapilandirilmamisken nonce uc noktasi 404 doner`() = testApplication {
        installIntegrityMode()

        assertEquals(HttpStatusCode.NotFound, client.post("/api/v1/auth/nonce").status)
    }

    @Test
    fun `paylasilan anahtar modunda nonce uc noktasi 404 doner`() = testApplication {
        // QA fikstürü ve ContractParityTest bu yolla kırılmadan koşmalı.
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator("test-key"),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)) { now },
                recipeGenerator = DeterministicRecipeGenerator(),
            )
        }

        assertEquals(HttpStatusCode.NotFound, client.post("/api/v1/auth/nonce").status)
    }

    @Test
    fun `googleIdToken olmadan takas eskisi gibi calisir`() = testApplication {
        // Geriye uyumluluk: giriş yapmayan kullanıcı için hiçbir şey değişmedi.
        installGoogleSignIn()

        val response = exchange(googleIdToken = null, nonce = null)

        assertEquals(HttpStatusCode.OK, response.status)
        val token = response.body()["accessToken"]!!.jsonPrimitive.content
        val identity = AccessTokenService(secret, Duration.ofMinutes(15)) { now }.verify(token)
        assertTrue("Kimlik cihazdan türemeli, gelen: ${identity.id}", identity.id.startsWith("device:"))
    }

    // --- Uzun pencereli hesap kotası (issue #146, ADR-0022) ---

    private suspend fun ApplicationTestBuilder.generateRecipe(accessToken: String): HttpResponse =
        client.post("/api/v1/recipes/generate") {
            header("Authorization", "Bearer $accessToken")
            contentType(ContentType.Application.Json)
            setBody(sampleRecipeRequest)
        }

    private suspend fun ApplicationTestBuilder.signedInToken(
        integrityToken: String = "gecerli-butunluk-belirteci",
    ): String {
        val nonce = client.post("/api/v1/auth/nonce").body()["nonce"]!!.jsonPrimitive.content
        return exchange(googleIdToken(nonce), nonce, integrityToken)
            .body()["accessToken"]!!.jsonPrimitive.content
    }

    /** Belirteç yükündeki `sub`; cihaz kimliğinin gerçekten döndüğünü göstermek için. */
    private fun deviceSubjectOf(accessToken: String): String {
        val payload = String(Base64.getUrlDecoder().decode(accessToken.split('.')[1]))
        return json.parseToJsonElement(payload).jsonObject["sub"]!!.jsonPrimitive.content
    }

    /**
     * Kabul ölçütü: uzun pencereli kota anonim çağrıda **uygulanmaz**.
     *
     * Anonim çağıranın kimliği her takasta değiştiği için uzun pencereli bir
     * kota ona zaten uygulanamaz; uygulanıyormuş gibi davranmak, kotanın
     * çalıştığını sanmak olurdu. Bugünkü kısa pencereli davranış aynen kalır.
     */
    @Test
    fun `uzun pencereli kota anonim cagriya uygulanmaz`() = testApplication {
        installIntegrityMode(accountQuota = dailyAccountQuota(limit = 1))
        val token = requestToken().body()["accessToken"]!!.jsonPrimitive.content

        repeat(3) { index ->
            assertEquals("${index + 1}. anonim istek geçmeliydi", HttpStatusCode.OK, generateRecipe(token).status)
        }
    }

    @Test
    fun `uzun pencereli kota giris yapmis cagirana uygulanir`() = testApplication {
        installGoogleSignIn(accountQuota = dailyAccountQuota(limit = 1))
        val token = signedInToken()

        assertEquals(HttpStatusCode.OK, generateRecipe(token).status)
        val limited = generateRecipe(token)

        assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        assertNotNull("Retry-After başlığı olmalı", limited.headers["Retry-After"])
    }

    /**
     * Kabul ölçütü: giriş yapmış kullanıcı **cihaz değişse bile** aynı kota
     * anahtarına düşer.
     *
     * İki takas iki farklı bütünlük belirteciyle yapılıyor, yani iki farklı
     * cihaz kimliği doğuyor (`sub` karşılaştırması bunu kanıtlıyor). Kota yine
     * de tek kovada toplanıyor — uzun pencereli kotayı mümkün kılan tek şey bu.
     */
    @Test
    fun `hesap kotasi cihaz degisince sifirlanmaz`() = testApplication {
        installGoogleSignIn(accountQuota = dailyAccountQuota(limit = 1))

        val firstDevice = signedInToken(integrityToken = "butunluk-belirteci-1")
        val secondDevice = signedInToken(integrityToken = "butunluk-belirteci-2")
        assertNotEquals(
            "İki takas farklı cihaz kimliği üretmeliydi; test aksi halde bir şey kanıtlamaz",
            deviceSubjectOf(firstDevice),
            deviceSubjectOf(secondDevice),
        )

        assertEquals(HttpStatusCode.OK, generateRecipe(firstDevice).status)
        assertEquals(HttpStatusCode.TooManyRequests, generateRecipe(secondDevice).status)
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
