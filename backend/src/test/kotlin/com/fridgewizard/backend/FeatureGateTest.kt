package com.fridgewizard.backend

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.fridgewizard.backend.importer.ImportUrlGuard
import com.fridgewizard.backend.importer.RecipeImporter
import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.security.AccessTokenService
import com.fridgewizard.backend.security.AccountQuota
import com.fridgewizard.backend.security.AuthCredentials
import com.fridgewizard.backend.security.AuthNonceService
import com.fridgewizard.backend.security.ClientAuthenticator
import com.fridgewizard.backend.security.ClientIdentity
import com.fridgewizard.backend.security.InMemoryRateLimiter
import com.fridgewizard.backend.security.PermissiveIntegrityVerifier
import com.fridgewizard.backend.security.QuotaMode
import com.fridgewizard.backend.security.RateLimiter
import com.fridgewizard.backend.security.SharedKeyAuthenticator
import com.fridgewizard.backend.security.TokenIssuer
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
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
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.testing.testApplication
import io.ktor.utils.io.ByteChannel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.slf4j.LoggerFactory
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

/**
 * Zorunlu güncelleme kapısı (`MIN_SUPPORTED_VERSION_CODE`) ve özellik bazlı
 * kill switch (`DISABLED_FEATURES`) birim ve rota testleri (issue #237).
 *
 * Sıra sözleşmesi: sürüm kapısı → kill switch → (IP hız sınırı, kimlik
 * doğrulama, çağıran/hesap kotası, LLM bütçesi). Her ikisi de `/health` hariç
 * korumalı uçlarda yetki ve kota sayaçlarını tüketmeden önce çalışır.
 */
class FeatureGateTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val apiKey = "test-key"
    private val minimalEnv = mapOf("FRIDGE_WIZARD_API_KEY" to apiKey)
    private val testTokenSecret = "s".repeat(32)

    private val validRecipeBody =
        """{"ingredients":[{"name":"domates","quantity":2,"unit":"piece"}],"language":"tr","servings":2}"""
    private val validRecognizeBody =
        """{"imageBase64":"aGVsbG8=","language":"tr"}"""

    private suspend fun HttpResponse.errorCode(): String =
        json.parseToJsonElement(bodyAsText()).jsonObject["error"]!!.jsonObject["code"]!!.jsonPrimitive.content

    private fun testRecipeImporter(): RecipeImporter {
        val html = """
            <html><head><script type="application/ld+json">
            {"@type":"Recipe","name":"Mercimek çorbası",
             "recipeIngredient":["1 su bardağı mercimek"],
             "recipeInstructions":[{"@type":"HowToStep","text":"Kaynatın."}]}
            </script></head><body></body></html>
        """.trimIndent()
        val engine = MockEngine {
            respond(html, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html; charset=utf-8"))
        }
        val guard = ImportUrlGuard(resolve = { listOf(InetAddress.getByName("93.184.216.34")) })
        return RecipeImporter(HttpClient(engine), guard)
    }

    private class CountingRateLimiter : RateLimiter {
        val calls = AtomicInteger(0)

        override suspend fun checkRetryAfterSeconds(clientId: String): Int? {
            calls.incrementAndGet()
            return null
        }

        override fun mode(): QuotaMode = QuotaMode.IN_MEMORY
    }

    private class CountingAuthenticator(
        private val delegate: ClientAuthenticator,
    ) : ClientAuthenticator {
        val calls = AtomicInteger(0)

        override fun authenticate(credentials: AuthCredentials): ClientIdentity {
            calls.incrementAndGet()
            return delegate.authenticate(credentials)
        }
    }

    // ---------- Sürüm kapısı (MIN_SUPPORTED_VERSION_CODE) ----------

    @Test
    fun `taban kapaliyken basliksiz istek gecer`() = testApplication {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator(apiKey),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                recipeGenerator = DeterministicRecipeGenerator(),
                minSupportedVersionCode = null,
            )
        }

        val response = client.post("/api/v1/recipes/generate") {
            header("X-API-Key", apiKey)
            contentType(ContentType.Application.Json)
            setBody(validRecipeBody)
        }

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun `taban acikken eksik veya gecersiz veya taban alti surum 426 UPGRADE_REQUIRED doner`() = testApplication {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator(apiKey),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                recipeGenerator = DeterministicRecipeGenerator(),
                minSupportedVersionCode = 10,
            )
        }

        val invalidHeaders: List<String?> = listOf(null, "", "   ", "abc", "0", "-1", "9", "+10", "10, 11")
        for (versionHeader in invalidHeaders) {
            val response = client.post("/api/v1/recipes/generate") {
                header("X-API-Key", apiKey)
                versionHeader?.let { header(APP_VERSION_HEADER, it) }
                contentType(ContentType.Application.Json)
                setBody(validRecipeBody)
            }

            assertEquals("header=$versionHeader için 426 beklenirdi", HttpStatusCode.UpgradeRequired, response.status)
            assertEquals("header=$versionHeader için UPGRADE_REQUIRED beklenirdi", "UPGRADE_REQUIRED", response.errorCode())
            assertNull("426 ek Retry-After başlığı taşımamalı", response.headers[HttpHeaders.RetryAfter])
        }
    }

    @Test
    fun `taban acikken birden fazla X-App-Version basligi 426 UPGRADE_REQUIRED doner`() = testApplication {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator(apiKey),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                recipeGenerator = DeterministicRecipeGenerator(),
                minSupportedVersionCode = 10,
            )
        }

        val response = client.post("/api/v1/recipes/generate") {
            header("X-API-Key", apiKey)
            headers.append(APP_VERSION_HEADER, "10")
            headers.append(APP_VERSION_HEADER, "12")
            contentType(ContentType.Application.Json)
            setBody(validRecipeBody)
        }

        assertEquals(HttpStatusCode.UpgradeRequired, response.status)
        assertEquals("UPGRADE_REQUIRED", response.errorCode())
    }

    @Test
    fun `taban acikken taban ve ustu surum normal akistan gecer`() = testApplication {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator(apiKey),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                recipeGenerator = DeterministicRecipeGenerator(),
                minSupportedVersionCode = 10,
            )
        }

        for (version in listOf("10", "11", "250")) {
            val response = client.post("/api/v1/recipes/generate") {
                header("X-API-Key", apiKey)
                header(APP_VERSION_HEADER, version)
                contentType(ContentType.Application.Json)
                setBody(validRecipeBody)
            }
            assertEquals("version=$version geçmeliydi", HttpStatusCode.OK, response.status)
        }
    }

    @Test
    fun `health ucu taban acikken basliksiz 200 doner`() = testApplication {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator(apiKey),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                recipeGenerator = DeterministicRecipeGenerator(),
                minSupportedVersionCode = 10,
            )
        }

        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun `auth uclari taban acikken basliksiz 426 doner ve ip kotasi tuketmez`() = testApplication {
        val ipLimiter = CountingRateLimiter()
        val tokenIssuer = TokenIssuer(
            integrityVerifier = PermissiveIntegrityVerifier(),
            accessTokenService = AccessTokenService(testTokenSecret, Duration.ofMinutes(15)),
        )
        val nonceService = AuthNonceService(authTokenSecret = testTokenSecret)
        val integrityNonceService = AuthNonceService(
            authTokenSecret = testTokenSecret,
            domain = AuthNonceService.INTEGRITY_DOMAIN,
        )

        application {
            bffModule(
                authenticator = SharedKeyAuthenticator(apiKey),
                rateLimiter = CountingRateLimiter(),
                recipeGenerator = DeterministicRecipeGenerator(),
                tokenIssuer = tokenIssuer,
                nonceService = nonceService,
                integrityNonceService = integrityNonceService,
                ipRateLimiter = ipLimiter,
                minSupportedVersionCode = 10,
            )
        }

        val tokenBlocked = client.post("/api/v1/auth/token") {
            contentType(ContentType.Application.Json)
            setBody("""{"integrityToken":"gecerli-token"}""")
        }
        assertEquals(HttpStatusCode.UpgradeRequired, tokenBlocked.status)
        assertEquals("UPGRADE_REQUIRED", tokenBlocked.errorCode())

        val nonceBlocked = client.post("/api/v1/auth/nonce")
        assertEquals(HttpStatusCode.UpgradeRequired, nonceBlocked.status)
        assertEquals("UPGRADE_REQUIRED", nonceBlocked.errorCode())

        val integrityNonceBlocked = client.post("/api/v1/auth/integrity-nonce")
        assertEquals(HttpStatusCode.UpgradeRequired, integrityNonceBlocked.status)
        assertEquals("UPGRADE_REQUIRED", integrityNonceBlocked.errorCode())

        assertEquals("426 auth uçlarında IP hız sınırını tüketmemeli", 0, ipLimiter.calls.get())

        val nonceAllowed = client.post("/api/v1/auth/nonce") {
            header(APP_VERSION_HEADER, "10")
        }
        assertEquals(HttpStatusCode.OK, nonceAllowed.status)
        assertEquals(1, ipLimiter.calls.get())
    }

    @Test
    fun `426 reddi kimlik dogrulama kota ve LLM butcesini tuketmez`() = testApplication {
        val authenticator = CountingAuthenticator { ClientIdentity(id = "user-1", accountId = "acc-1") }
        val ipLimiter = CountingRateLimiter()
        val callerLimiter = CountingRateLimiter()
        val accountLimiter = CountingRateLimiter()
        val llmBudget = CountingRateLimiter()
        val reportLimiter = CountingRateLimiter()
        val reportIpLimiter = CountingRateLimiter()

        application {
            bffModule(
                authenticator = authenticator,
                rateLimiter = callerLimiter,
                recipeGenerator = DeterministicRecipeGenerator(),
                accountQuota = AccountQuota(accountLimiter, limit = 10, window = Duration.ofHours(1)),
                recipeImporter = testRecipeImporter(),
                ipRateLimiter = ipLimiter,
                llmBudget = llmBudget,
                reportRateLimiter = reportLimiter,
                reportIpRateLimiter = reportIpLimiter,
                minSupportedVersionCode = 20,
            )
        }

        val endpoints = listOf(
            "/api/v1/recipes/generate" to validRecipeBody,
            "/api/v1/recipes/import" to """{"url":"https://ornek.test/tarif"}""",
            "/api/v1/ingredients/recognize" to validRecognizeBody,
            "/api/v1/reports" to """{}""",
        )

        for ((path, payload) in endpoints) {
            val response = client.post(path) {
                header(APP_VERSION_HEADER, "19")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
            assertEquals("$path için 426 beklenirdi", HttpStatusCode.UpgradeRequired, response.status)
            assertEquals("UPGRADE_REQUIRED", response.errorCode())
        }

        assertEquals("426 IP hız sınırını tüketmemeli", 0, ipLimiter.calls.get())
        assertEquals("426 kimlik doğrulamayı çağırmamalı", 0, authenticator.calls.get())
        assertEquals("426 çağıran kotasını tüketmemeli", 0, callerLimiter.calls.get())
        assertEquals("426 hesap kotasını tüketmemeli", 0, accountLimiter.calls.get())
        assertEquals("426 LLM bütçesini tüketmemeli", 0, llmBudget.calls.get())
        assertEquals("426 bildirim kotasını tüketmemeli", 0, reportLimiter.calls.get())
        assertEquals("426 bildirim IP kotasını tüketmemeli", 0, reportIpLimiter.calls.get())
    }

    // ---------- Kill switch (DISABLED_FEATURES) ----------

    @Test
    fun `kill switch kapali ucta 503 FEATURE_DISABLED doner Retry-After yoktur ve diger uclar etkilenmez`() =
        testApplication {
            application {
                bffModule(
                    authenticator = SharedKeyAuthenticator(apiKey),
                    rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                    recipeGenerator = DeterministicRecipeGenerator(),
                    recipeImporter = testRecipeImporter(),
                    disabledFeatures = setOf(Feature.RECIPES_GENERATE),
                )
            }

            val blocked = client.post("/api/v1/recipes/generate") {
                header("X-API-Key", apiKey)
                contentType(ContentType.Application.Json)
                setBody(validRecipeBody)
            }
            assertEquals(HttpStatusCode.ServiceUnavailable, blocked.status)
            assertEquals("FEATURE_DISABLED", blocked.errorCode())
            assertNull("503 FEATURE_DISABLED Retry-After taşımamalı", blocked.headers[HttpHeaders.RetryAfter])

            val recognizeOpen = client.post("/api/v1/ingredients/recognize") {
                header("X-API-Key", apiKey)
                contentType(ContentType.Application.Json)
                setBody(validRecognizeBody)
            }
            assertEquals(HttpStatusCode.OK, recognizeOpen.status)

            val importOpen = client.post("/api/v1/recipes/import") {
                header("X-API-Key", apiKey)
                contentType(ContentType.Application.Json)
                setBody("""{"url":"https://ornek.test/tarif"}""")
            }
            assertEquals(HttpStatusCode.OK, importOpen.status)

            val healthOpen = client.get("/health")
            assertEquals(HttpStatusCode.OK, healthOpen.status)
        }

    @Test
    fun `kill switch kapali ucta kimlik dogrulama kota ve LLM butcesi tuketilmez`() = testApplication {
        val authenticator = CountingAuthenticator { ClientIdentity(id = "user-1", accountId = "acc-1") }
        val ipLimiter = CountingRateLimiter()
        val callerLimiter = CountingRateLimiter()
        val accountLimiter = CountingRateLimiter()
        val llmBudget = CountingRateLimiter()
        val reportLimiter = CountingRateLimiter()
        val reportIpLimiter = CountingRateLimiter()

        application {
            bffModule(
                authenticator = authenticator,
                rateLimiter = callerLimiter,
                recipeGenerator = DeterministicRecipeGenerator(),
                accountQuota = AccountQuota(accountLimiter, limit = 10, window = Duration.ofHours(1)),
                recipeImporter = testRecipeImporter(),
                ipRateLimiter = ipLimiter,
                llmBudget = llmBudget,
                reportRateLimiter = reportLimiter,
                reportIpRateLimiter = reportIpLimiter,
                disabledFeatures = setOf(
                    Feature.RECIPES_GENERATE,
                    Feature.RECIPES_IMPORT,
                    Feature.INGREDIENTS_RECOGNIZE,
                    Feature.REPORTS,
                ),
            )
        }

        val endpoints = listOf(
            "/api/v1/recipes/generate" to validRecipeBody,
            "/api/v1/recipes/import" to """{"url":"https://ornek.test/tarif"}""",
            "/api/v1/ingredients/recognize" to validRecognizeBody,
            "/api/v1/reports" to """{}""",
        )

        for ((path, payload) in endpoints) {
            val response = client.post(path) {
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
            assertEquals("$path için 503 beklenirdi", HttpStatusCode.ServiceUnavailable, response.status)
            assertEquals("FEATURE_DISABLED", response.errorCode())
            assertNull("$path için Retry-After olmamalı", response.headers[HttpHeaders.RetryAfter])
        }

        assertEquals("503 IP hız sınırını tüketmemeli", 0, ipLimiter.calls.get())
        assertEquals("503 kimlik doğrulamayı çağırmamalı", 0, authenticator.calls.get())
        assertEquals("503 çağıran kotasını tüketmemeli", 0, callerLimiter.calls.get())
        assertEquals("503 hesap kotasını tüketmemeli", 0, accountLimiter.calls.get())
        assertEquals("503 LLM bütçesini tüketmemeli", 0, llmBudget.calls.get())
        assertEquals("503 bildirim kotasını tüketmemeli", 0, reportLimiter.calls.get())
        assertEquals("503 bildirim IP kotasını tüketmemeli", 0, reportIpLimiter.calls.get())
    }

    @Test
    fun `eski surum ve kapali uc birlikteyken 426 once doner`() = testApplication {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator(apiKey),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                recipeGenerator = DeterministicRecipeGenerator(),
                minSupportedVersionCode = 10,
                disabledFeatures = setOf(Feature.RECIPES_GENERATE),
            )
        }

        val oldVersionResponse = client.post("/api/v1/recipes/generate") {
            header("X-API-Key", apiKey)
            header(APP_VERSION_HEADER, "9")
            contentType(ContentType.Application.Json)
            setBody(validRecipeBody)
        }
        assertEquals(HttpStatusCode.UpgradeRequired, oldVersionResponse.status)
        assertEquals("UPGRADE_REQUIRED", oldVersionResponse.errorCode())

        val currentVersionResponse = client.post("/api/v1/recipes/generate") {
            header("X-API-Key", apiKey)
            header(APP_VERSION_HEADER, "10")
            contentType(ContentType.Application.Json)
            setBody(validRecipeBody)
        }
        assertEquals(HttpStatusCode.ServiceUnavailable, currentVersionResponse.status)
        assertEquals("FEATURE_DISABLED", currentVersionResponse.errorCode())
    }

    @Test
    fun `buyuk govdeli gorsel isteginde erken 426 ve 503 temiz yanit doner`() = testApplication {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator(apiKey),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                recipeGenerator = DeterministicRecipeGenerator(),
                minSupportedVersionCode = 10,
                disabledFeatures = setOf(Feature.INGREDIENTS_RECOGNIZE),
            )
        }

        // 256 KB'lık sahte base64 gövde: erken ret sırasında drain koruması çalışmalı.
        val largeRecognizeBody = """{"imageBase64":"${"A".repeat(256 * 1024)}","language":"tr"}"""

        val upgradeResp = client.post("/api/v1/ingredients/recognize") {
            header("X-API-Key", apiKey)
            header(APP_VERSION_HEADER, "5")
            contentType(ContentType.Application.Json)
            setBody(largeRecognizeBody)
        }
        assertEquals(HttpStatusCode.UpgradeRequired, upgradeResp.status)
        assertEquals("UPGRADE_REQUIRED", upgradeResp.errorCode())

        val disabledResp = client.post("/api/v1/ingredients/recognize") {
            header("X-API-Key", apiKey)
            header(APP_VERSION_HEADER, "10")
            contentType(ContentType.Application.Json)
            setBody(largeRecognizeBody)
        }
        assertEquals(HttpStatusCode.ServiceUnavailable, disabledResp.status)
        assertEquals("FEATURE_DISABLED", disabledResp.errorCode())
    }

    @Test
    fun `tanima ucuna 3 MB govdeyle eski surum ve kill switch baglanti kopmadan tam 426 ve 503 doner`(): Unit = runBlocking {
        val server = embeddedServer(Netty, port = 0, host = "127.0.0.1") {
            bffModule(
                authenticator = SharedKeyAuthenticator(apiKey),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                recipeGenerator = DeterministicRecipeGenerator(),
                minSupportedVersionCode = 10,
                disabledFeatures = setOf(Feature.INGREDIENTS_RECOGNIZE),
            )
        }.start(wait = false)

        try {
            val port = server.engine.resolvedConnectors().first().port
            // ~3 MB meşru base64 gövde: eski 1 MB boşaltma sınırını aşar ancak
            // tanıma ucunun ham gövde sınırının (~5,6 MB) altındadır. Gerçek
            // TCP akışı üzerinde istemcinin yükleme sırasında IOException almadan
            // 426/503 gövdesini tam okuduğunu doğrular.
            val bodyBytes = """{"imageBase64":"${"A".repeat(3 * 1024 * 1024)}","language":"tr"}"""
                .toByteArray(Charsets.UTF_8)

            fun postRecognize(appVersion: String): Triple<Int, String, String?> {
                val conn = URI.create("http://127.0.0.1:$port/api/v1/ingredients/recognize")
                    .toURL()
                    .openConnection() as HttpURLConnection
                try {
                    conn.requestMethod = "POST"
                    conn.doOutput = true
                    conn.connectTimeout = 5_000
                    conn.readTimeout = 10_000
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.setRequestProperty("X-API-Key", apiKey)
                    conn.setRequestProperty(APP_VERSION_HEADER, appVersion)
                    conn.setFixedLengthStreamingMode(bodyBytes.size)
                    conn.outputStream.use { it.write(bodyBytes) }
                    val status = conn.responseCode
                    val stream = conn.errorStream ?: conn.inputStream
                    val responseBody = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    return Triple(status, responseBody, conn.getHeaderField("Retry-After"))
                } finally {
                    conn.disconnect()
                }
            }

            val (upgradeStatus, upgradeBody, upgradeRetryAfter) = postRecognize("5")
            assertEquals(HttpStatusCode.UpgradeRequired.value, upgradeStatus)
            val upgradeCode = json.parseToJsonElement(upgradeBody)
                .jsonObject["error"]!!.jsonObject["code"]!!.jsonPrimitive.content
            assertEquals("UPGRADE_REQUIRED", upgradeCode)
            assertNull("426 Retry-After taşımamalı", upgradeRetryAfter)

            val (disabledStatus, disabledBody, disabledRetryAfter) = postRecognize("10")
            assertEquals(HttpStatusCode.ServiceUnavailable.value, disabledStatus)
            val disabledCode = json.parseToJsonElement(disabledBody)
                .jsonObject["error"]!!.jsonObject["code"]!!.jsonPrimitive.content
            assertEquals("FEATURE_DISABLED", disabledCode)
            assertNull("503 FEATURE_DISABLED Retry-After taşımamalı", disabledRetryAfter)
        } finally {
            server.stop(100L, 500L)
        }
    }

    @Test
    fun `Content-Length ucun govde sinirini asiyorsa bosaltmadan dogrudan 426 doner`(): Unit = runBlocking {
        val server = embeddedServer(Netty, port = 0, host = "127.0.0.1") {
            bffModule(
                authenticator = SharedKeyAuthenticator(apiKey),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                recipeGenerator = DeterministicRecipeGenerator(),
                minSupportedVersionCode = 10,
            )
        }.start(wait = false)

        try {
            val port = server.engine.resolvedConnectors().first().port
            // Bildirilen boyut JSON ucunun 100 KB sınırını aşıyor; gövde baytı hiç
            // gönderilmediği halde sunucu boşaltmayı atlayıp süre sınırını beklemeden
            // doğrudan 426 UPGRADE_REQUIRED dönmelidir.
            Socket("127.0.0.1", port).use { socket ->
                socket.soTimeout = 2_000
                val headers = buildString {
                    append("POST /api/v1/recipes/generate HTTP/1.1\r\n")
                    append("Host: 127.0.0.1:$port\r\n")
                    append("$APP_VERSION_HEADER: 5\r\n")
                    append("Content-Type: application/json\r\n")
                    append("Content-Length: 524288\r\n")
                    append("Connection: close\r\n")
                    append("\r\n")
                }
                socket.getOutputStream().write(headers.toByteArray(Charsets.US_ASCII))
                socket.getOutputStream().flush()

                val rawResponse = socket.getInputStream().bufferedReader(Charsets.UTF_8).use { it.readText() }
                assertTrue("Yanıt 426 durum kodu taşımalı: $rawResponse", rawResponse.startsWith("HTTP/1.1 426"))
                assertTrue(
                    "Yanıt UPGRADE_REQUIRED kodu taşımalı: $rawResponse",
                    rawResponse.contains("\"UPGRADE_REQUIRED\""),
                )
            }
        } finally {
            server.stop(100L, 500L)
        }
    }

    @Test
    fun `yavas istemcide govde bosaltma sure siniri ile kesilir`(): Unit = runBlocking {
        val stalledChannel = ByteChannel(autoFlush = true)
        try {
            val startNanos = System.nanoTime()
            drainChannelBounded(stalledChannel, maxBytes = 1024 * 1024, timeoutMillis = 150L)
            val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
            assertTrue("Süre sınırı makul sürede dönmeli (geçen: ${elapsedMs}ms)", elapsedMs < 2_000L)
        } finally {
            stalledChannel.cancel(null)
        }
    }

    // ---------- Yapılandırma ayrıştırma (fail-fast) ----------

    @Test
    fun `bos veya eksik surum tabani ve kill switch kapali baslar`() {
        val missing = ServerConfig.fromEnvironment(minimalEnv)
        assertNull(missing.minSupportedVersionCode)
        assertTrue(missing.disabledFeatures.isEmpty())

        val blank = ServerConfig.fromEnvironment(
            minimalEnv + mapOf(
                "MIN_SUPPORTED_VERSION_CODE" to "   ",
                "DISABLED_FEATURES" to "",
            ),
        )
        assertNull(blank.minSupportedVersionCode)
        assertTrue(blank.disabledFeatures.isEmpty())
    }

    @Test
    fun `gecerli surum tabani ve kill switch degerleri trim edilerek okunur`() {
        val config = ServerConfig.fromEnvironment(
            minimalEnv + mapOf(
                "MIN_SUPPORTED_VERSION_CODE" to " 42 ",
                "DISABLED_FEATURES" to " recipes_generate , recipes_import , ingredients_recognize , reports ",
            ),
        )

        assertEquals(42, config.minSupportedVersionCode)
        assertEquals(
            setOf(
                Feature.RECIPES_GENERATE,
                Feature.RECIPES_IMPORT,
                Feature.INGREDIENTS_RECOGNIZE,
                Feature.REPORTS,
            ),
            config.disabledFeatures,
        )
    }

    @Test
    fun `gecersiz MIN_SUPPORTED_VERSION_CODE baslangicta fail-fast firlatir`() {
        for (invalid in listOf("0", "-1", "x", "1.5", "999999999999")) {
            val error = runCatching {
                ServerConfig.fromEnvironment(minimalEnv + ("MIN_SUPPORTED_VERSION_CODE" to invalid))
            }.exceptionOrNull()

            assertTrue("'$invalid' için IllegalStateException beklenirdi, gelen: $error", error is IllegalStateException)
            assertTrue(
                "hata mesajı değişkeni adlandırmalı: ${error?.message}",
                error?.message?.contains("MIN_SUPPORTED_VERSION_CODE") == true,
            )
        }
    }

    @Test
    fun `bilinmeyen DISABLED_FEATURES adi baslangicta fail-fast firlatir`() {
        for (invalid in listOf("bilinmeyen", "recipes_generate,yanlis_uc", "RECIPES_GENERATE")) {
            val error = runCatching {
                ServerConfig.fromEnvironment(minimalEnv + ("DISABLED_FEATURES" to invalid))
            }.exceptionOrNull()

            assertTrue("'$invalid' için IllegalStateException beklenirdi, gelen: $error", error is IllegalStateException)
            assertTrue(
                "hata mesajı değişkeni adlandırmalı: ${error?.message}",
                error?.message?.contains("DISABLED_FEATURES") == true,
            )
        }
    }

    @Test
    fun `reports yalniz recipes_generate ve ingredients_recognize kapaliyken kapatilabilir`() {
        val disallowed = listOf(
            "reports",
            "reports,recipes_generate",
            "reports,ingredients_recognize",
            "reports,recipes_import",
        )
        for (raw in disallowed) {
            val error = runCatching {
                ServerConfig.fromEnvironment(minimalEnv + ("DISABLED_FEATURES" to raw))
            }.exceptionOrNull()

            assertTrue("'$raw' için IllegalStateException beklenirdi, gelen: $error", error is IllegalStateException)
            assertTrue(
                "hata mesajı ADR-0025/reports kuralını açıklamalı: ${error?.message}",
                error?.message?.contains("reports") == true,
            )
        }

        val allowed = ServerConfig.fromEnvironment(
            minimalEnv + ("DISABLED_FEATURES" to "recipes_generate,ingredients_recognize,reports"),
        )
        assertEquals(
            setOf(Feature.RECIPES_GENERATE, Feature.INGREDIENTS_RECOGNIZE, Feature.REPORTS),
            allowed.disabledFeatures,
        )
    }

    // ---------- Gözlemlenebilirlik ----------

    @Test
    fun `RequestContext MDC appVersion alanini temizleyip en fazla 10 rakamla loglar`() = testApplication {
        val rootLogger = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
        val appender = ListAppender<ILoggingEvent>().apply { start() }
        rootLogger.addAppender(appender)
        try {
            application {
                bffModule(
                    authenticator = SharedKeyAuthenticator(apiKey),
                    rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                    recipeGenerator = DeterministicRecipeGenerator(),
                )
            }

            // Kirli ve uzun başlık: yalnız ASCII rakamlar, en fazla 10 karakter.
            assertEquals("1234567890", FeatureGate.sanitizeAppVersionForLog("v123\"456\n789012345"))
            assertNull(FeatureGate.sanitizeAppVersionForLog("abc-no-digits"))

            client.get("/health") {
                header(APP_VERSION_HEADER, "v123\"456789012345;fake")
            }
            val firstAccess = appender.list.last { it.loggerName == "com.fridgewizard.backend.access" }
            assertEquals("1234567890", firstAccess.mdcPropertyMap["appVersion"])

            // Başlıksız istek: "-"
            client.get("/health")
            val secondAccess = appender.list.last { it.loggerName == "com.fridgewizard.backend.access" }
            assertEquals("-", secondAccess.mdcPropertyMap["appVersion"])
        } finally {
            rootLogger.detachAppender(appender)
            appender.stop()
        }
    }

    @Test
    fun `426 ve 503 FEATURE_DISABLED ayri taninabilir olay logu birakir ve 5xx error seviyesi uretmez`() =
        testApplication {
            val rootLogger = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
            val appender = ListAppender<ILoggingEvent>().apply { start() }
            rootLogger.addAppender(appender)
            try {
                application {
                    bffModule(
                        authenticator = SharedKeyAuthenticator(apiKey),
                        rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                        recipeGenerator = DeterministicRecipeGenerator(),
                        minSupportedVersionCode = 10,
                        disabledFeatures = setOf(Feature.RECIPES_GENERATE),
                    )
                }

                client.post("/api/v1/recipes/generate") {
                    header(APP_VERSION_HEADER, "7")
                    contentType(ContentType.Application.Json)
                    setBody(validRecipeBody)
                }

                val upgradeEvent = appender.list.firstOrNull {
                    it.loggerName == "com.fridgewizard.backend.gate" &&
                        it.mdcPropertyMap["gateEvent"] == FeatureGate.EVENT_UPGRADE_REQUIRED
                }
                assertNotNull("426 için ayrı gate olay logu olmalı", upgradeEvent)
                assertEquals(Level.INFO, upgradeEvent!!.level)
                assertEquals("UPGRADE_REQUIRED", upgradeEvent.mdcPropertyMap["errorCode"])
                assertEquals("7", upgradeEvent.mdcPropertyMap["appVersion"])
                assertEquals("10", upgradeEvent.mdcPropertyMap["minSupportedVersion"])

                val upgradeAccess = appender.list.last { it.loggerName == "com.fridgewizard.backend.access" }
                assertEquals("426", upgradeAccess.mdcPropertyMap["status"])
                assertEquals("UPGRADE_REQUIRED", upgradeAccess.mdcPropertyMap["errorCode"])
                assertEquals("7", upgradeAccess.mdcPropertyMap["appVersion"])

                client.post("/api/v1/recipes/generate") {
                    header(APP_VERSION_HEADER, "10")
                    contentType(ContentType.Application.Json)
                    setBody(validRecipeBody)
                }

                val disabledEvent = appender.list.firstOrNull {
                    it.loggerName == "com.fridgewizard.backend.gate" &&
                        it.mdcPropertyMap["gateEvent"] == FeatureGate.EVENT_FEATURE_DISABLED
                }
                assertNotNull("503 FEATURE_DISABLED için ayrı gate olay logu olmalı", disabledEvent)
                assertEquals(Level.INFO, disabledEvent!!.level)
                assertEquals("FEATURE_DISABLED", disabledEvent.mdcPropertyMap["errorCode"])
                assertEquals("recipes_generate", disabledEvent.mdcPropertyMap["feature"])
                assertEquals("10", disabledEvent.mdcPropertyMap["appVersion"])

                val disabledAccess = appender.list.last { it.loggerName == "com.fridgewizard.backend.access" }
                assertEquals("503", disabledAccess.mdcPropertyMap["status"])
                assertEquals("FEATURE_DISABLED", disabledAccess.mdcPropertyMap["errorCode"])
                assertFalse(
                    "Planlı 503 FEATURE_DISABLED ERROR düzeyinde log üretmemeli",
                    appender.list.any { it.level == Level.ERROR },
                )
            } finally {
                rootLogger.detachAppender(appender)
                appender.stop()
            }
        }
}
