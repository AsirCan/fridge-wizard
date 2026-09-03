package com.fridgewizard.backend

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.security.InMemoryRateLimiter
import com.fridgewizard.backend.security.SharedKeyAuthenticator
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.slf4j.LoggerFactory
import java.time.Duration
import java.time.Instant

/**
 * İstek loglaması (issue #1 — yapılandırılmış loglama kabul ölçütü).
 *
 * İki şeyi birden korur:
 *
 * 1. **Hiçbir kişisel veri loglanmaz** — gövde, malzeme adı, görsel ve sorgu
 *    dizesi log satırına düşmemeli. Bu, KVKK/Data Safety beyanının tel
 *    üzerindeki karşılığıdır ve testle sabitlenmezse bir `format { }`
 *    değişikliğiyle sessizce kaybolur.
 * 2. **İstek kimliği uçtan uca taşınır** — istemci bir hata bildirdiğinde
 *    sunucu logunda aynı kimlikle bulunabilsin.
 */
class RequestLoggingTest {

    private val appender = ListAppender<ILoggingEvent>()
    private lateinit var rootLogger: Logger

    private val secretIngredient = "cok-gizli-malzeme-adi"
    private val requestBody = """
        {"ingredients":[{"name":"$secretIngredient"}],"servings":2,"language":"tr"}
    """.trimIndent()

    @Before
    fun attachAppender() {
        rootLogger = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
        appender.start()
        rootLogger.addAppender(appender)
        rootLogger.level = Level.INFO
    }

    @After
    fun detachAppender() {
        rootLogger.detachAppender(appender)
        appender.stop()
    }

    private fun ApplicationTestBuilder.installServer() {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator("test-key"),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)) { Instant.now() },
                recipeGenerator = DeterministicRecipeGenerator(),
            )
        }
    }

    private fun loggedText(): String =
        appender.list.joinToString("\n") { event ->
            event.formattedMessage + " " + event.mdcPropertyMap.entries.joinToString(" ")
        }

    @Test
    fun `istek govdesi ve malzeme adi loglanmaz`() = testApplication {
        installServer()

        val response = client.post("/api/v1/recipes/generate") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }
        assertEquals(HttpStatusCode.OK, response.status)

        val logged = loggedText()
        assertFalse("malzeme adı log'a düştü:\n$logged", logged.contains(secretIngredient))
        assertFalse("istek gövdesi log'a düştü:\n$logged", logged.contains("\"ingredients\""))
    }

    @Test
    fun `api anahtari loglanmaz`() = testApplication {
        installServer()

        client.post("/api/v1/recipes/generate") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }

        assertFalse("API anahtarı log'a düştü", loggedText().contains("test-key"))
    }

    /** Sorgu dizesi kişisel veri taşıyabilir; `path()` bilerek kullanılıyor. */
    @Test
    fun `sorgu dizesi loglanmaz`() = testApplication {
        installServer()

        client.post("/api/v1/recipes/generate?email=kisi@ornek.com") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }

        val logged = loggedText()
        assertFalse("sorgu dizesi log'a düştü:\n$logged", logged.contains("kisi@ornek.com"))
        assertTrue("yol loglanmalı:\n$logged", logged.contains("/api/v1/recipes/generate"))
    }

    @Test
    fun `metot yol durum ve gecikme loglanir`() = testApplication {
        installServer()

        client.post("/api/v1/recipes/generate") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }

        val mdc = appender.list.firstOrNull { it.mdcPropertyMap.containsKey("durationMs") }?.mdcPropertyMap
        assertNotNull("gecikme alanı MDC'de olmalı (p95 ölçümünün girdisi)", mdc)
        assertEquals("POST", mdc!!["method"])
        assertEquals("/api/v1/recipes/generate", mdc["path"])
        assertEquals("200", mdc["status"])
        assertTrue("gecikme sayı olmalı", mdc["durationMs"]!!.toLong() >= 0)
        assertTrue("istek kimliği boş olmamalı", mdc["requestId"]!!.isNotBlank())
    }

    @Test
    fun `istek kimligi yanit basliginda doner`() = testApplication {
        installServer()

        val response = client.post("/api/v1/recipes/generate") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }

        assertNotNull("X-Request-Id yanıtta olmalı", response.headers[REQUEST_ID_HEADER])
    }

    /** İstemcinin gönderdiği kimlik korunur; iki taraf aynı satırı bulabilsin. */
    @Test
    fun `istemcinin gonderdigi istek kimligi korunur`() = testApplication {
        installServer()

        val response = client.post("/api/v1/recipes/generate") {
            header("X-API-Key", "test-key")
            header(REQUEST_ID_HEADER, "istemci-kimlik-123")
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }

        assertEquals("istemci-kimlik-123", response.headers[REQUEST_ID_HEADER])
    }

    /**
     * Dışarıdan gelen kimlik temizlenmezse istemci log satırına satır sonu ya
     * da JSON kaçışı sokup log'u kirletebilirdi.
     */
    @Test
    fun `kirli istek kimligi temizlenir`() = testApplication {
        installServer()

        val response = client.post("/api/v1/recipes/generate") {
            header("X-API-Key", "test-key")
            header(REQUEST_ID_HEADER, "kotu\"kimlik")
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }

        val returned = response.headers[REQUEST_ID_HEADER]!!
        assertEquals("kotukimlik", returned)
    }

    @Test
    fun `asiri uzun istek kimligi kisaltilir`() = testApplication {
        installServer()

        val response = client.post("/api/v1/recipes/generate") {
            header("X-API-Key", "test-key")
            header(REQUEST_ID_HEADER, "a".repeat(500))
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }

        assertEquals(64, response.headers[REQUEST_ID_HEADER]!!.length)
    }

    /**
     * Tanıma sonucu ölçümü (issue #108) log'a **yeni alanlar** ekliyor. Bu
     * eklemenin gizlilik taahhüdünü delmediği ayrıca doğrulanır: politikanın
     * § 3.3'ü görsel ve malzeme adının loglanmadığını söylüyor ve tanıma
     * uç noktasının gövdesi base64 bir **fotoğraftır**.
     *
     * Ölçüm alanlarının kendisi de kontrol ediliyor: sonuç etiketi düşmeli,
     * yoksa ön kapı kararı için gereken sayı hiç toplanmaz.
     */
    @Test
    fun `tanima sonucu loglanir ama gorsel loglanmaz`() = testApplication {
        installServer()

        // Geçerli base64, kısa bir "görsel". Deterministik tanıyıcı içeriğe
        // bakmaz; burada önemli olan gövdenin log'a düşüp düşmediği.
        val imageBase64 = "QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVo="
        val response = client.post("/api/v1/ingredients/recognize") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody("""{"imageBase64":"$imageBase64","language":"tr"}""")
        }
        assertEquals(HttpStatusCode.OK, response.status)

        val logged = loggedText()
        assertFalse("görsel log'a düştü:\n$logged", logged.contains(imageBase64))
        assertFalse("istek gövdesi log'a düştü:\n$logged", logged.contains("imageBase64"))
        assertTrue(
            "tanıma sonucu loglanmadı; ön kapı ölçümü (issue #108) veri toplayamaz:\n$logged",
            logged.contains("recognitionOutcome"),
        )
    }
}
