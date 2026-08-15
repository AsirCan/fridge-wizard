package com.fridgewizard.backend.security

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * Kotanın örnek içi davranışı (issue #1). Saat enjekte edilir; testler gerçek
 * zamana bağlanmaz — aksi halde CI'da flaky olurdu.
 *
 * Bu davranış issue #82'den sonra da aynen korunuyor: paylaşılan sayaç
 * erişilemediğinde devreye giren yedek bu sınıftır, yani buradaki kurallar
 * degrade modun tanımıdır.
 */
class InMemoryRateLimiterTest {

    private var now: Instant = Instant.parse("2026-07-31T10:00:00Z")

    private fun limiter(maxRequests: Int, windowSeconds: Long) =
        InMemoryRateLimiter(maxRequests, Duration.ofSeconds(windowSeconds)) { now }

    @Test
    fun `sinir altinda istekler gecer`() = runBlocking {
        val rateLimiter = limiter(maxRequests = 3, windowSeconds = 60)
        repeat(3) { assertNull(rateLimiter.checkRetryAfterSeconds("client")) }
    }

    @Test
    fun `sinir asildiginda retry-after doner`() = runBlocking {
        val rateLimiter = limiter(maxRequests = 2, windowSeconds = 60)
        rateLimiter.checkRetryAfterSeconds("client")
        rateLimiter.checkRetryAfterSeconds("client")

        val retryAfter = rateLimiter.checkRetryAfterSeconds("client")
        assertNotNull("ucuncu istek reddedilmeli", retryAfter)
        assertEquals(60, retryAfter)
    }

    @Test
    fun `pencere kaydiginda kota yenilenir`() = runBlocking {
        val rateLimiter = limiter(maxRequests = 1, windowSeconds = 60)
        assertNull(rateLimiter.checkRetryAfterSeconds("client"))
        assertNotNull(rateLimiter.checkRetryAfterSeconds("client"))

        now = now.plusSeconds(61)
        assertNull("pencere gectikten sonra tekrar izin verilmeli", rateLimiter.checkRetryAfterSeconds("client"))
    }

    @Test
    fun `izlenen cagiran sayisi sinirlidir`() = runBlocking {
        val rateLimiter = InMemoryRateLimiter(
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
    fun `penceresi gecen cagiranlar tablodan dusurulur`() = runBlocking {
        val rateLimiter = InMemoryRateLimiter(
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
    fun `kota cagiran basinadir`() = runBlocking {
        val rateLimiter = limiter(maxRequests = 1, windowSeconds = 60)
        assertNull(rateLimiter.checkRetryAfterSeconds("client-a"))
        assertNull("farkli cagiran etkilenmemeli", rateLimiter.checkRetryAfterSeconds("client-b"))
        assertNotNull(rateLimiter.checkRetryAfterSeconds("client-a"))
    }

    /**
     * Issue #82'nin kanıtladığı hata, bu testin **beklediği** davranıştır:
     * ayrı örnekler ayrı sayaç tutar, yani toplam kota örnek sayısıyla
     * çarpılır. Kayıt altında olması, düzeltmenin (paylaşılan sayaç) neyi
     * değiştirdiğini ölçülebilir kılar — karşılığı
     * `SharedCounterRateLimiterTest.paylasilan sayacta kota ornek sayisindan bagimsizdir`.
     */
    @Test
    fun `ayri ornekler ayri sayac tutar - issue 82 kok nedeni`() = runBlocking {
        val instances = List(3) { limiter(maxRequests = 2, windowSeconds = 60) }

        val accepted = instances.sumOf { instance ->
            (1..2).count { instance.checkRetryAfterSeconds("client") == null }
        }

        assertEquals("uc ornek, ornek basina iki istek: kota uce katlanir", 6, accepted)
    }
}
