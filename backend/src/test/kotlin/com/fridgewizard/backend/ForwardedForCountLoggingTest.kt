package com.fridgewizard.backend

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.security.InMemoryRateLimiter
import com.fridgewizard.backend.security.SharedKeyAuthenticator
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.slf4j.LoggerFactory
import java.time.Duration
import java.time.Instant

/**
 * Erişim logundaki `forwardedForCount` MDC alanını doğrular (denetim bulgusu K3/K6).
 *
 * Operatör ilk Cloud Run dağıtımında `TRUSTED_PROXY_HOPS` ayarını doğrulamak
 * için yalnız girdi **sayısına** bakar; IP adreslerinin kendisi KVKK gereği
 * asla loglanmaz.
 */
class ForwardedForCountLoggingTest {

    private val appender = ListAppender<ILoggingEvent>()
    private lateinit var rootLogger: Logger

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

    private fun lastAccessMdc(): Map<String, String> {
        val mdc = appender.list.lastOrNull { it.mdcPropertyMap.containsKey("durationMs") }?.mdcPropertyMap
        assertNotNull("erişim logu MDC alanlarını taşımalı", mdc)
        return mdc!!
    }

    private fun loggedText(): String =
        appender.list.joinToString("\n") { event ->
            event.formattedMessage + " " + event.mdcPropertyMap.entries.joinToString(" ")
        }

    @Test
    fun `x forwarded for yoksa forwardedForCount sifir loglanir`() = testApplication {
        installServer()

        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)

        assertEquals("0", lastAccessMdc()["forwardedForCount"])
    }

    @Test
    fun `virgullu ve bosluklu girdiler ayiklanarak sayilir ve adres loglanmaz`() = testApplication {
        installServer()

        val response = client.get("/health") {
            header("X-Forwarded-For", "198.51.100.1, , 203.0.113.7,   ")
        }
        assertEquals(HttpStatusCode.OK, response.status)

        assertEquals("2", lastAccessMdc()["forwardedForCount"])
        val logged = loggedText()
        assertFalse("IP adresi log'a düştü:\n$logged", logged.contains("198.51.100.1"))
        assertFalse("IP adresi log'a düştü:\n$logged", logged.contains("203.0.113.7"))
    }

    @Test
    fun `birden cok x forwarded for basligi toplanir`() = testApplication {
        installServer()

        val response = client.get("/health") {
            header("X-Forwarded-For", "198.51.100.1")
            header("X-Forwarded-For", "203.0.113.7, 10.0.0.1")
        }
        assertEquals(HttpStatusCode.OK, response.status)

        assertEquals("3", lastAccessMdc()["forwardedForCount"])
        val logged = loggedText()
        assertFalse(logged.contains("198.51.100.1"))
        assertFalse(logged.contains("203.0.113.7"))
        assertFalse(logged.contains("10.0.0.1"))
    }

    @Test
    fun `ardisik istekte onceki forwardedForCount degeri tasinmaz`() = testApplication {
        installServer()

        assertEquals(
            HttpStatusCode.OK,
            client.get("/health") { header("X-Forwarded-For", "198.51.100.1, 203.0.113.7") }.status,
        )
        assertEquals("2", lastAccessMdc()["forwardedForCount"])

        assertEquals(HttpStatusCode.OK, client.get("/health").status)
        assertEquals("0", lastAccessMdc()["forwardedForCount"])
    }
}
