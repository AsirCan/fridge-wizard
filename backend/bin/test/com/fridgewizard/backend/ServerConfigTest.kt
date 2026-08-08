package com.fridgewizard.backend

import com.fridgewizard.backend.ServerConfig.Companion.DEFAULT_PORT
import com.fridgewizard.backend.ServerConfig.Companion.DEFAULT_RATE_LIMIT_REQUESTS
import com.fridgewizard.backend.ServerConfig.Companion.DEFAULT_RATE_LIMIT_WINDOW_SECONDS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

/**
 * Ortam değişkeni sözleşmesi (ADR-0006 Karar 5). Hosting kararı ertelendiği
 * için servis yapılandırmasını yalnız `env` belirler; ortam okuma testlerinde
 * gerçek `System.getenv()` kullanılmaz, harita enjekte edilir.
 */
class ServerConfigTest {

    private val minimalEnv = mapOf("FRIDGE_WIZARD_API_KEY" to "anahtar")

    @Test
    fun `eksik degiskenler varsayilanlara duser`() {
        val config = ServerConfig.fromEnvironment(minimalEnv)

        assertEquals(DEFAULT_PORT, config.port)
        assertEquals(DEFAULT_RATE_LIMIT_REQUESTS, config.rateLimitRequests)
        assertEquals(Duration.ofSeconds(DEFAULT_RATE_LIMIT_WINDOW_SECONDS), config.rateLimitWindow)
        assertEquals("anahtar", config.apiKey)
    }

    @Test
    fun `PORT degiskeni okunur`() {
        val config = ServerConfig.fromEnvironment(minimalEnv + ("PORT" to "9090"))

        assertEquals(9090, config.port)
    }

    @Test
    fun `sayisal olmayan degerler varsayilana duser`() {
        val config = ServerConfig.fromEnvironment(
            minimalEnv + mapOf(
                "PORT" to "sekiz-bin",
                "RATE_LIMIT_REQUESTS" to "",
                "RATE_LIMIT_WINDOW_SECONDS" to "bir-dakika",
            ),
        )

        assertEquals(DEFAULT_PORT, config.port)
        assertEquals(DEFAULT_RATE_LIMIT_REQUESTS, config.rateLimitRequests)
        assertEquals(Duration.ofSeconds(DEFAULT_RATE_LIMIT_WINDOW_SECONDS), config.rateLimitWindow)
    }

    @Test
    fun `kota degiskenleri okunur`() {
        val config = ServerConfig.fromEnvironment(
            minimalEnv + mapOf(
                "RATE_LIMIT_REQUESTS" to "5",
                "RATE_LIMIT_WINDOW_SECONDS" to "120",
            ),
        )

        assertEquals(5, config.rateLimitRequests)
        assertEquals(Duration.ofSeconds(120), config.rateLimitWindow)
    }

    @Test
    fun `api anahtari yoksa servis acilmaz`() {
        val error = runCatching { ServerConfig.fromEnvironment(emptyMap()) }.exceptionOrNull()

        assertTrue("anahtar yokluğunda hata beklenir, gelen: $error", error is IllegalStateException)
        assertTrue(
            "hata mesajı zorunlu değişkeni adlandırmalı: ${error?.message}",
            error?.message?.contains("FRIDGE_WIZARD_API_KEY") == true,
        )
    }
}
