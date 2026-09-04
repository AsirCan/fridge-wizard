package com.fridgewizard.backend

import com.fridgewizard.backend.ServerConfig.Companion.DEFAULT_PORT
import com.fridgewizard.backend.ServerConfig.Companion.DEFAULT_RATE_LIMIT_REQUESTS
import com.fridgewizard.backend.ServerConfig.Companion.DEFAULT_RATE_LIMIT_WINDOW_SECONDS
import com.fridgewizard.backend.security.QuotaKeyBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    // --- Paylaşılan kota sayacı (issue #82, ADR-0018) ---------------------

    @Test
    fun `paylasilan sayac tanimli degilse kota ornek basinadir`() {
        val config = ServerConfig.fromEnvironment(minimalEnv)

        assertNull(config.quotaRedisUri)
        assertNull(config.quotaKeySalt)
        assertEquals(QuotaKeyBuilder.DEFAULT_PREFIX, config.quotaKeyPrefix)
    }

    @Test
    fun `redis adresi ve tuz okunur`() {
        val config = ServerConfig.fromEnvironment(
            minimalEnv + mapOf(
                "QUOTA_REDIS_URL" to "rediss://:parola@ornek.host:6380",
                "QUOTA_KEY_SALT" to "tuz",
                "QUOTA_KEY_PREFIX" to "bff:kota:",
            ),
        )

        assertEquals("ornek.host", config.quotaRedisUri?.host)
        assertEquals(6380, config.quotaRedisUri?.port)
        assertEquals(true, config.quotaRedisUri?.useTls)
        assertEquals("tuz", config.quotaKeySalt)
        assertEquals("bff:kota:", config.quotaKeyPrefix)
    }

    /**
     * Sağlayıcılar bağlantı dizesini genellikle `REDIS_URL` adıyla enjekte
     * eder; ayrı bir değişken tanımlamak zorunda kalmamak için o da okunur.
     */
    @Test
    fun `REDIS_URL yedek degisken olarak okunur`() {
        val config = ServerConfig.fromEnvironment(
            minimalEnv + mapOf("REDIS_URL" to "redis://localhost", "QUOTA_KEY_SALT" to "tuz"),
        )

        assertEquals("localhost", config.quotaRedisUri?.host)
    }

    @Test
    fun `QUOTA_REDIS_URL onceliklidir`() {
        val config = ServerConfig.fromEnvironment(
            minimalEnv + mapOf(
                "QUOTA_REDIS_URL" to "redis://kota.host",
                "REDIS_URL" to "redis://baska.host",
                "QUOTA_KEY_SALT" to "tuz",
            ),
        )

        assertEquals("kota.host", config.quotaRedisUri?.host)
    }

    /**
     * Tuz olmadan anahtar ham IP'nin tuzsuz özeti olur; ayrıca örnekler farklı
     * tuz kullanırsa ayrı sayaçlara yazar ve paylaşılan sayaç hiçbir şey
     * çözmez. İkisi de sessizce yanlış çalışan bir servis üretir.
     */
    @Test
    fun `paylasilan sayac tuzsuz acilmaz`() {
        val error = runCatching {
            ServerConfig.fromEnvironment(minimalEnv + ("QUOTA_REDIS_URL" to "redis://localhost"))
        }.exceptionOrNull()

        assertTrue("tuzsuz yapilandirmada hata beklenir, gelen: $error", error is IllegalStateException)
        assertTrue(
            "hata mesajı zorunlu değişkeni adlandırmalı: ${error?.message}",
            error?.message?.contains("QUOTA_KEY_SALT") == true,
        )
    }

    @Test
    fun `gecersiz redis adresi servisi acmaz`() {
        val error = runCatching {
            ServerConfig.fromEnvironment(
                minimalEnv + mapOf("QUOTA_REDIS_URL" to "http://ornek.host", "QUOTA_KEY_SALT" to "tuz"),
            )
        }.exceptionOrNull()

        assertTrue("gelen: $error", error is IllegalArgumentException)
    }

    // --- Uzun pencereli hesap kotası (issue #146, ADR-0022) ---------------

    @Test
    fun `hesap kotasi varsayilan olarak kapalidir`() {
        val config = ServerConfig.fromEnvironment(minimalEnv)

        assertNull("Sayısal değerler bir ürün kararıdır (#107); varsayılan kapalı", config.accountQuotaRequests)
        assertEquals(
            Duration.ofSeconds(ServerConfig.DEFAULT_ACCOUNT_QUOTA_WINDOW_SECONDS),
            config.accountQuotaWindow,
        )
    }

    @Test
    fun `hesap kotasi degiskenleri okunur`() {
        val config = ServerConfig.fromEnvironment(
            minimalEnv + mapOf(
                "ACCOUNT_QUOTA_REQUESTS" to "200",
                "ACCOUNT_QUOTA_WINDOW_SECONDS" to "3600",
            ),
        )

        assertEquals(200, config.accountQuotaRequests)
        assertEquals(Duration.ofSeconds(3600), config.accountQuotaWindow)
    }

    /**
     * `RATE_LIMIT_*`'ten bilinçli olarak farklı: orada varsayılan **çalışan bir
     * kotadır**, burada varsayılan "katman kapalı". Geçersiz değeri sessizce
     * yok saymak, kotanın uygulandığı sanılmasına yol açardı.
     */
    @Test
    fun `gecersiz hesap kotasi sessizce yok sayilmaz`() {
        listOf("sifir" to "ACCOUNT_QUOTA_REQUESTS", "0" to "ACCOUNT_QUOTA_REQUESTS").forEach { (value, key) ->
            val error = runCatching {
                ServerConfig.fromEnvironment(minimalEnv + (key to value))
            }.exceptionOrNull()

            assertTrue("'$value' için hata beklenir, gelen: $error", error is IllegalStateException)
            assertTrue(
                "hata mesajı değişkeni adlandırmalı: ${error?.message}",
                error?.message?.contains(key) == true,
            )
        }

        val windowError = runCatching {
            ServerConfig.fromEnvironment(minimalEnv + ("ACCOUNT_QUOTA_WINDOW_SECONDS" to "-1"))
        }.exceptionOrNull()

        assertTrue("gelen: $windowError", windowError is IllegalStateException)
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
