package com.fridgewizard.backend.report

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.fridgewizard.backend.bffModule
import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.security.AccessTokenAuthenticator
import com.fridgewizard.backend.security.AccessTokenService
import com.fridgewizard.backend.security.ClientAddressResolver
import com.fridgewizard.backend.security.ClientAuthenticator
import com.fridgewizard.backend.security.InMemoryRateLimiter
import com.fridgewizard.backend.security.RateLimiter
import com.fridgewizard.backend.security.SharedKeyAuthenticator
import com.fridgewizard.shared.contract.ReportRequestLimits
import com.fridgewizard.shared.contract.ValidationCode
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
import kotlinx.serialization.encodeToString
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
import java.time.Duration
import java.time.Instant

/**
 * `POST /api/v1/reports` uç noktası kontrat ve gizlilik testleri (issue #235,
 * ADR-0025).
 *
 * Doğrular:
 * - başarılı gönderim (`202 Accepted`) ve kısa gövde,
 * - yorum kırpma (500 karakter),
 * - doğrulama hataları (`400`, geçersiz enum / boyut sınırları),
 * - kimlik doğrulama (`401` / `403`),
 * - saatlik kötüye kullanım sınırı (`429 RATE_LIMITED`),
 * - saklanan kaydın ve logların `subject`/kimlik ve kullanıcı girdisi
 *   içermediği (gizlilik politikası ile birebir uyum).
 */
class ContentReportRouteTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val now = Instant.parse("2026-11-22T15:00:00Z")

    private fun validBody(
        reason: String = "WRONG_ALLERGEN",
        comment: String? = "Tarifte fıstık geçiyor ama uyarı eksik.",
        promptVersion: String = "prompt-v2",
        schemaVersion: String = "1.0",
        language: String = "tr",
        title: String = "Fıstıklı Noodle",
        description: String = "Hızlı Asya usulü noodle",
        ingredientsJson: String = """[{"name":"Yer fıstığı","quantity":30,"unit":"g"}]""",
        stepsJson: String = """["Makarnayı haşlayın.","Fıstık sosunu ekleyin."]""",
        warningsJson: String = """["Susam içerebilir"]""",
        extraTopLevelFields: String = "",
    ): String {
        val commentPart = if (comment == null) "" else """"comment":${Json.encodeToString(comment)},"""
        val extraPart = if (extraTopLevelFields.isBlank()) "" else "$extraTopLevelFields,"
        return """
            {
              $extraPart
              "reason":${Json.encodeToString(reason)},
              $commentPart
              "promptVersion":${Json.encodeToString(promptVersion)},
              "schemaVersion":${Json.encodeToString(schemaVersion)},
              "language":${Json.encodeToString(language)},
              "recipe":{
                "title":${Json.encodeToString(title)},
                "description":${Json.encodeToString(description)},
                "ingredients":$ingredientsJson,
                "steps":$stepsJson,
                "allergenWarnings":$warningsJson
              }
            }
        """.trimIndent()
    }

    private fun ApplicationTestBuilder.install(
        authenticator: ClientAuthenticator = SharedKeyAuthenticator("test-key"),
        store: ContentReportStore = InMemoryContentReportStore(),
        reportRateLimiter: RateLimiter = InMemoryRateLimiter(10, Duration.ofHours(1)) { now },
        reportIpRateLimiter: RateLimiter = InMemoryRateLimiter(
            ReportRequestLimits.MAX_REPORTS_PER_HOUR_PER_IP,
            Duration.ofHours(1),
        ) { now },
        rateLimiter: RateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)) { now },
        clientAddressResolver: ClientAddressResolver = ClientAddressResolver.DIRECT,
    ) {
        application {
            bffModule(
                authenticator = authenticator,
                rateLimiter = rateLimiter,
                recipeGenerator = DeterministicRecipeGenerator(),
                clientAddressResolver = clientAddressResolver,
                contentReportStore = store,
                reportRateLimiter = reportRateLimiter,
                reportIpRateLimiter = reportIpRateLimiter,
            )
        }
    }

    private suspend fun HttpResponse.errorCode(): String =
        json.parseToJsonElement(bodyAsText()).jsonObject["error"]!!.jsonObject["code"]!!.jsonPrimitive.content

    @Test
    fun `gecerli bildirim 202 doner ve depoya kaydedilir`() = testApplication {
        val store = InMemoryContentReportStore()
        install(store = store)

        val response = client.post("/api/v1/reports") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(validBody())
        }

        assertEquals(HttpStatusCode.Accepted, response.status)
        val body = json.parseToJsonElement(response.bodyAsText()).jsonObject
        val reportId = body["reportId"]!!.jsonPrimitive.content
        assertTrue("reportId boş olmamalı", reportId.isNotBlank())
        assertEquals("accepted", body["status"]!!.jsonPrimitive.content)

        val saved = store.snapshot()
        assertEquals(1, saved.size)
        assertEquals(reportId, saved.single().reportId)
        assertEquals("WRONG_ALLERGEN", saved.single().reason)
        assertEquals("Fıstıklı Noodle", saved.single().recipe.title)
        assertEquals(1, saved.single().recipe.ingredients.size)
        assertEquals(2, saved.single().recipe.steps.size)
    }

    @Test
    fun `500 karakteri asan yorum kirpilir ve bos yorum null saklanir`() = testApplication {
        val store = InMemoryContentReportStore()
        install(store = store)

        val longComment = "a".repeat(ReportRequestLimits.MAX_COMMENT_LENGTH + 120)
        val first = client.post("/api/v1/reports") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(validBody(comment = "   $longComment   "))
        }
        assertEquals(HttpStatusCode.Accepted, first.status)

        val second = client.post("/api/v1/reports") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(validBody(comment = "    "))
        }
        assertEquals(HttpStatusCode.Accepted, second.status)

        val saved = store.snapshot()
        assertEquals(2, saved.size)
        assertEquals(ReportRequestLimits.MAX_COMMENT_LENGTH, saved[0].comment!!.length)
        assertNull(saved[1].comment)
    }

    @Test
    fun `gecersiz enum 400 INVALID_REPORT_REASON doner`() = testApplication {
        val store = InMemoryContentReportStore()
        install(store = store)

        val response = client.post("/api/v1/reports") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(validBody(reason = "SPAM_UNKNOWN"))
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals(ValidationCode.INVALID_REPORT_REASON.name, response.errorCode())
        assertTrue("reddedilen istek kaydedilmemeli", store.snapshot().isEmpty())
    }

    @Test
    fun `boyut sinirlari asildiginda 400 INVALID_REPORT_PAYLOAD doner`() = testApplication {
        val store = InMemoryContentReportStore()
        install(store = store)

        val tooLongTitle = client.post("/api/v1/reports") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(validBody(title = "B".repeat(ReportRequestLimits.MAX_RECIPE_TITLE_LENGTH + 1)))
        }
        assertEquals(HttpStatusCode.BadRequest, tooLongTitle.status)
        assertEquals(ValidationCode.INVALID_REPORT_PAYLOAD.name, tooLongTitle.errorCode())

        val tooManySteps = (1..(ReportRequestLimits.MAX_RECIPE_STEPS + 1))
            .joinToString(prefix = "[", postfix = "]") { "\"Adım $it\"" }
        val stepsExceeded = client.post("/api/v1/reports") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(validBody(stepsJson = tooManySteps))
        }
        assertEquals(HttpStatusCode.BadRequest, stepsExceeded.status)
        assertEquals(ValidationCode.INVALID_REPORT_PAYLOAD.name, stepsExceeded.errorCode())

        val tooLongStep = """["${"x".repeat(ReportRequestLimits.MAX_RECIPE_STEP_LENGTH + 1)}"]"""
        val stepTextExceeded = client.post("/api/v1/reports") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(validBody(stepsJson = tooLongStep))
        }
        assertEquals(HttpStatusCode.BadRequest, stepTextExceeded.status)
        assertEquals(ValidationCode.INVALID_REPORT_PAYLOAD.name, stepTextExceeded.errorCode())

        val badLanguage = client.post("/api/v1/reports") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(validBody(language = "de"))
        }
        assertEquals(HttpStatusCode.BadRequest, badLanguage.status)
        assertEquals(ValidationCode.UNSUPPORTED_LANGUAGE.name, badLanguage.errorCode())

        assertTrue("hiçbir geçersiz istek kaydedilmemeli", store.snapshot().isEmpty())
    }

    @Test
    fun `kimliksiz istek 401 gecersiz kimlik 403 doner`() = testApplication {
        install()

        val unauthenticated = client.post("/api/v1/reports") {
            contentType(ContentType.Application.Json)
            setBody(validBody())
        }
        assertEquals(HttpStatusCode.Unauthorized, unauthenticated.status)
        assertEquals(ApiErrorCode.MISSING_API_KEY.name, unauthenticated.errorCode())

        val invalidKey = client.post("/api/v1/reports") {
            header("X-API-Key", "yanlis-anahtar")
            contentType(ContentType.Application.Json)
            setBody(validBody())
        }
        assertEquals(HttpStatusCode.Forbidden, invalidKey.status)
        assertEquals(ApiErrorCode.INVALID_API_KEY.name, invalidKey.errorCode())
    }

    @Test
    fun `saatlik bildirim siniri asildiginda 429 RATE_LIMITED doner`() = testApplication {
        val store = InMemoryContentReportStore()
        install(
            store = store,
            reportRateLimiter = InMemoryRateLimiter(maxRequests = 2, window = Duration.ofHours(1)) { now },
        )

        repeat(2) {
            val ok = client.post("/api/v1/reports") {
                header("X-API-Key", "test-key")
                contentType(ContentType.Application.Json)
                setBody(validBody())
            }
            assertEquals(HttpStatusCode.Accepted, ok.status)
        }

        val limited = client.post("/api/v1/reports") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(validBody())
        }
        assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        assertEquals(ApiErrorCode.RATE_LIMITED.name, limited.errorCode())
        assertNotNull("Retry-After başlığı dönmeli", limited.headers["Retry-After"])
        assertEquals(2, store.snapshot().size)
    }

    /**
     * Yük ile gizlilik politikasının birebir olması ölçütü (issue #235):
     * - Bearer token içindeki `deviceId` ve `accountId` (subject) yalnızca hız
     *   sınırı için geçici kullanılır; saklanan kayda **yazılmaz**.
     * - İstek gövdesine fazladan kullanıcı girdisi (`ingredients`, `allergens`,
     *   `dietTags`, `userId`, `subject`) enjekte edilse bile saklanan kayda
     *   geçmez.
     * - Sunucu loglarına tarif metni, yorum veya kimlik yazılmaz; yalnız anonim
     *   metaveri düşer.
     */
    @Test
    fun `saklanan kayit ve loglar kimlik subject veya kullanici girdisi icermez`() = testApplication {
        val tokenService = AccessTokenService(
            secret = "s".repeat(AccessTokenService.MIN_SECRET_LENGTH),
            timeToLive = Duration.ofMinutes(15),
            clock = { now },
        )
        val isaretDeviceId = "gizli-cihaz-kimligi-999"
        val isaretAccountSubject = "gizli-hesap-subject-888"
        val bearer = tokenService.issue(deviceId = isaretDeviceId, accountId = isaretAccountSubject).token

        val store = InMemoryContentReportStore()
        val appender = ListAppender<ILoggingEvent>()
        val rootLogger = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
        appender.start()
        rootLogger.addAppender(appender)
        rootLogger.level = Level.INFO

        try {
            install(
                authenticator = AccessTokenAuthenticator(tokenService),
                store = store,
            )

            val isaretComment = "Cok ozel kullanici notu 42"
            val isaretTitle = "Cok Ozel Tarif Basligi 77"
            val response = client.post("/api/v1/reports") {
                header("Authorization", "Bearer $bearer")
                contentType(ContentType.Application.Json)
                setBody(
                    validBody(
                        title = isaretTitle,
                        comment = isaretComment,
                        extraTopLevelFields = """
                            "ingredients":[{"name":"buzdolabi-gizli-malzeme"}],
                            "allergens":["gizli-alerjen-profili"],
                            "dietTags":["gizli-diyet-tercihi"],
                            "cuisine":"gizli-mutfak",
                            "userId":"kullanici-kimlik-123",
                            "subject":"jwt-subject-456",
                            "accountId":"hesap-789"
                        """.trimIndent(),
                    ),
                )
            }
            assertEquals(HttpStatusCode.Accepted, response.status)

            val saved = store.snapshot().single()
            val serializedRecord = RedisContentReportStore.reportJson.encodeToString(saved)

            listOf(
                isaretDeviceId,
                isaretAccountSubject,
                bearer,
                "buzdolabi-gizli-malzeme",
                "gizli-alerjen-profili",
                "gizli-diyet-tercihi",
                "gizli-mutfak",
                "kullanici-kimlik-123",
                "jwt-subject-456",
                "hesap-789",
                "\"userId\"",
                "\"subject\"",
                "\"accountId\"",
                "\"deviceId\"",
                "\"allergens\"",
                "\"dietTags\"",
            ).forEach { forbidden ->
                assertFalse(
                    "Saklanan bildirim kaydı yasak değer/alan içeriyor ('$forbidden'): $serializedRecord",
                    serializedRecord.contains(forbidden),
                )
            }

            val logged = appender.list.joinToString("\n") { event ->
                event.formattedMessage + " " + event.mdcPropertyMap.entries.joinToString(" ")
            }
            assertTrue("Anonim metaveri logu düşmeli:\n$logged", logged.contains("contentReportReason"))
            listOf(
                isaretDeviceId,
                isaretAccountSubject,
                bearer,
                isaretComment,
                isaretTitle,
                "buzdolabi-gizli-malzeme",
            ).forEach { forbidden ->
                assertFalse(
                    "Log çıktısı yasak değer içeriyor ('$forbidden'):\n$logged",
                    logged.contains(forbidden),
                )
            }
        } finally {
            rootLogger.detachAppender(appender)
            appender.stop()
        }
    }

    @Test
    fun `farkli belirteclerle ayni IP uzerinden yapilan bildirimler IP sinirinda 429 doner ve IP kayda yazilmaz`() =
        testApplication {
            val tokenService = AccessTokenService(
                secret = "s".repeat(AccessTokenService.MIN_SECRET_LENGTH),
                timeToLive = Duration.ofMinutes(15),
                clock = { now },
            )
            val store = InMemoryContentReportStore()
            install(
                authenticator = AccessTokenAuthenticator(tokenService),
                store = store,
                reportRateLimiter = InMemoryRateLimiter(maxRequests = 10, window = Duration.ofHours(1)) { now },
                reportIpRateLimiter = InMemoryRateLimiter(maxRequests = 3, window = Duration.ofHours(1)) { now },
                clientAddressResolver = ClientAddressResolver(trustedProxyHops = 1),
            )

            // Her istek yeni bir oturumsuz cihaz belirteci alır ama aynı IP'den gelir.
            val sharedIp = "203.0.113.42"
            repeat(3) { idx ->
                val bearer = tokenService.issue(deviceId = "anon-device-$idx").token
                val ok = client.post("/api/v1/reports") {
                    header("Authorization", "Bearer $bearer")
                    header("X-Forwarded-For", sharedIp)
                    contentType(ContentType.Application.Json)
                    setBody(validBody())
                }
                assertEquals(HttpStatusCode.Accepted, ok.status)
            }

            // 4. istek farklı belirteçle gelse de aynı IP sınırına takılıp 429 dönmeli.
            val fourthToken = tokenService.issue(deviceId = "anon-device-3").token
            val limited = client.post("/api/v1/reports") {
                header("Authorization", "Bearer $fourthToken")
                header("X-Forwarded-For", sharedIp)
                contentType(ContentType.Application.Json)
                setBody(validBody())
            }
            assertEquals(HttpStatusCode.TooManyRequests, limited.status)
            assertEquals(ApiErrorCode.RATE_LIMITED.name, limited.errorCode())
            assertNotNull("Retry-After başlığı dönmeli", limited.headers["Retry-After"])
            assertEquals(3, store.snapshot().size)

            // Başka bir IP'den gelen istek hâlâ kabul edilmeli (sınır küresel değil, IP bazlı).
            val otherIp = "198.51.100.7"
            val otherIpToken = tokenService.issue(deviceId = "anon-device-4").token
            val otherIpResponse = client.post("/api/v1/reports") {
                header("Authorization", "Bearer $otherIpToken")
                header("X-Forwarded-For", otherIp)
                contentType(ContentType.Application.Json)
                setBody(validBody())
            }
            assertEquals(HttpStatusCode.Accepted, otherIpResponse.status)
            assertEquals(4, store.snapshot().size)

            // Gizlilik: IP adresleri saklanan kayıtlara hiç yazılmamalı.
            val allSerialized = store.snapshot().joinToString("\n") {
                RedisContentReportStore.reportJson.encodeToString(it)
            }
            assertFalse("IP adresi kayda yazılmamalı", allSerialized.contains(sharedIp))
            assertFalse("Diğer IP adresi kayda yazılmamalı", allSerialized.contains(otherIp))
        }

    @Test
    fun `ReportRequestLimits tavanlarinin tam dolulugundaki Turkce UTF-8 bildirim 202 ile kabul edilir`() =
        testApplication {
            val store = InMemoryContentReportStore()
            install(store = store)

            // Her karakteri 2 bayt UTF-8 olan Türkçe harflerle tüm tavanları doldur.
            val maxIngredientsJson = (1..ReportRequestLimits.MAX_RECIPE_INGREDIENTS).joinToString(
                prefix = "[",
                postfix = "]",
            ) {
                val name = "ş".repeat(ReportRequestLimits.MAX_RECIPE_INGREDIENT_NAME_LENGTH)
                val unit = "ğ".repeat(ReportRequestLimits.MAX_RECIPE_UNIT_LENGTH)
                """{"name":${Json.encodeToString(name)},"quantity":125.5,"unit":${Json.encodeToString(unit)}}"""
            }
            val maxStepsJson = (1..ReportRequestLimits.MAX_RECIPE_STEPS).joinToString(
                prefix = "[",
                postfix = "]",
            ) {
                Json.encodeToString("ü".repeat(ReportRequestLimits.MAX_RECIPE_STEP_LENGTH))
            }
            val maxWarningsJson = (1..ReportRequestLimits.MAX_ALLERGEN_WARNINGS).joinToString(
                prefix = "[",
                postfix = "]",
            ) {
                Json.encodeToString("ç".repeat(ReportRequestLimits.MAX_ALLERGEN_WARNING_LENGTH))
            }
            val maxBody = validBody(
                comment = "ö".repeat(ReportRequestLimits.MAX_COMMENT_LENGTH),
                promptVersion = "v".repeat(ReportRequestLimits.MAX_VERSION_LENGTH),
                schemaVersion = "s".repeat(ReportRequestLimits.MAX_VERSION_LENGTH),
                title = "ı".repeat(ReportRequestLimits.MAX_RECIPE_TITLE_LENGTH),
                description = "ğ".repeat(ReportRequestLimits.MAX_RECIPE_DESCRIPTION_LENGTH),
                ingredientsJson = maxIngredientsJson,
                stepsJson = maxStepsJson,
                warningsJson = maxWarningsJson,
            )

            // Eski 64 KB sabit sınırını kesinlikle aşan geçerli UTF-8 yük.
            val bodyByteSize = maxBody.toByteArray(Charsets.UTF_8).size
            assertTrue(
                "Tavanlarla dolu Türkçe gövde 64 KB'ı aşmalı (ölçülen: $bodyByteSize bayt)",
                bodyByteSize > 64 * 1024,
            )

            val accepted = client.post("/api/v1/reports") {
                header("X-API-Key", "test-key")
                contentType(ContentType.Application.Json)
                setBody(maxBody)
            }
            assertEquals(HttpStatusCode.Accepted, accepted.status)
            assertEquals(1, store.snapshot().size)

            // Hesaplanan tavanın ötesindeki aşırı büyük gövde hâlâ 413 ile reddedilmeli.
            val oversized = client.post("/api/v1/reports") {
                header("X-API-Key", "test-key")
                contentType(ContentType.Application.Json)
                setBody(validBody(description = "ğ".repeat(200_000)))
            }
            assertEquals(HttpStatusCode.PayloadTooLarge, oversized.status)
            assertEquals(ApiErrorCode.PAYLOAD_TOO_LARGE.name, oversized.errorCode())
        }
}
