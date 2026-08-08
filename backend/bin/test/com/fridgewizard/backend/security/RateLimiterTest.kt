package com.fridgewizard.backend.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * Kota davranışı (issue #1). Saat enjekte edilir; testler gerçek zamana
 * bağlanmaz — aksi halde CI'da flaky olurdu.
 */
class RateLimiterTest {

    private var now: Instant = Instant.parse("2026-07-31T10:00:00Z")

    private fun limiter(maxRequests: Int, windowSeconds: Long) =
        RateLimiter(maxRequests, Duration.ofSeconds(windowSeconds)) { now }

    @Test
    fun `sinir altinda istekler gecer`() {
        val rateLimiter = limiter(maxRequests = 3, windowSeconds = 60)
        repeat(3) { assertNull(rateLimiter.checkRetryAfterSeconds("client")) }
    }

    @Test
    fun `sinir asildiginda retry-after doner`() {
        val rateLimiter = limiter(maxRequests = 2, windowSeconds = 60)
        rateLimiter.checkRetryAfterSeconds("client")
        rateLimiter.checkRetryAfterSeconds("client")

        val retryAfter = rateLimiter.checkRetryAfterSeconds("client")
        assertNotNull("ucuncu istek reddedilmeli", retryAfter)
        assertEquals(60, retryAfter)
    }

    @Test
    fun `pencere kaydiginda kota yenilenir`() {
        val rateLimiter = limiter(maxRequests = 1, windowSeconds = 60)
        assertNull(rateLimiter.checkRetryAfterSeconds("client"))
        assertNotNull(rateLimiter.checkRetryAfterSeconds("client"))

        now = now.plusSeconds(61)
        assertNull("pencere gectikten sonra tekrar izin verilmeli", rateLimiter.checkRetryAfterSeconds("client"))
    }

    @Test
    fun `izlenen cagiran sayisi sinirlidir`() {
        val rateLimiter = RateLimiter(
            maxRequests = 5,
            window = Duration.ofSeconds(60),
            maxTrackedClients = 2,
        ) { now }
        assertNull(rateLimiter.checkRetryAfterSeconds("client-a"))
        assertNull(rateLimiter.checkRetryAfterSeconds("client-b"))
        assertNotNull(
            "tablo doluyken yeni cagiran reddedilmeli",
            rateLimiter.checkRetryAfterSeconds("client-c"),
        )
        assertNull("bilinen cagiran etkilenmemeli", rateLimiter.checkRetryAfterSeconds("client-a"))
    }

    @Test
    fun `penceresi gecen cagiranlar tablodan dusurulur`() {
        val rateLimiter = RateLimiter(
            maxRequests = 5,
            window = Duration.ofSeconds(60),
            maxTrackedClients = 1,
        ) { now }
        assertNull(rateLimiter.checkRetryAfterSeconds("client-a"))

        now = now.plusSeconds(61)
        assertNull(
            "suresi gecen kayit temizlendikten sonra yeni cagirana yer acilmali",
            rateLimiter.checkRetryAfterSeconds("client-b"),
        )
    }

    @Test
    fun `kota cagiran basinadir`() {
        val rateLimiter = limiter(maxRequests = 1, windowSeconds = 60)
        assertNull(rateLimiter.checkRetryAfterSeconds("client-a"))
        assertNull("farkli cagiran etkilenmemeli", rateLimiter.checkRetryAfterSeconds("client-b"))
        assertNotNull(rateLimiter.checkRetryAfterSeconds("client-a"))
    }
}
