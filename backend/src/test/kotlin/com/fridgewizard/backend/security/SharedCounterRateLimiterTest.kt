package com.fridgewizard.backend.security

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * Paylaşılan sayaç davranışı (issue #82).
 *
 * Buradaki asıl soru "kota doğru mu sayıyor" değil — o, deponun işi ve
 * `RedisQuotaStoreIntegrationTest` gerçek Redis'e karşı ölçüyor. Burada
 * ölçülen: **birden çok örnek tek sayaca yazdığında toplam kota sabit kalıyor
 * mu** ve depo kaybolduğunda servis ne yapıyor.
 */
class SharedCounterRateLimiterTest {

    private var now: Instant = Instant.parse("2026-08-15T09:00:00Z")
    private val window: Duration = Duration.ofSeconds(60)

    private fun instance(
        store: QuotaStore,
        maxRequests: Int = 2,
        salt: String = "ortak-tuz",
        fallback: RateLimiter = InMemoryRateLimiter(maxRequests, window) { now },
        retryAfterFailure: Duration = SharedCounterRateLimiter.DEFAULT_RETRY_AFTER_FAILURE,
    ) = SharedCounterRateLimiter(
        store = store,
        maxRequests = maxRequests,
        window = window,
        keyBuilder = QuotaKeyBuilder(QuotaKeyBuilder.DEFAULT_PREFIX, salt.toByteArray()),
        fallback = fallback,
        clock = { now },
        retryAfterFailure = retryAfterFailure,
    )

    /**
     * Issue #82'nin kabul ölçütü: *"Birden çok örnekle koşarken toplam kota
     * yapılandırılan değeri aşmaz."* Karşılığı
     * `InMemoryRateLimiterTest.ayri ornekler ayri sayac tutar` — orada aynı
     * senaryo kotayı üçe katlıyor.
     */
    @Test
    fun `paylasilan sayacta kota ornek sayisindan bagimsizdir`() = runBlocking {
        val store = FakeQuotaStore()
        val instances = List(3) { instance(store, maxRequests = 2) }

        val accepted = instances.sumOf { limiter ->
            (1..2).count { limiter.checkRetryAfterSeconds("ip:203.0.113.7") == null }
        }

        assertEquals("uc ornek, tek sayac: toplam kota degismemeli", 2, accepted)
    }

    @Test
    fun `farkli cagiranlar birbirini etkilemez`() = runBlocking {
        val store = FakeQuotaStore()
        val first = instance(store, maxRequests = 1)
        val second = instance(store, maxRequests = 1)

        assertNull(first.checkRetryAfterSeconds("ip:198.51.100.1"))
        assertNull("ayri cagiran ayri anahtar", second.checkRetryAfterSeconds("ip:198.51.100.2"))
        assertNotNull("ayni cagiran, ikinci ornek: kota dolu", second.checkRetryAfterSeconds("ip:198.51.100.1"))
    }

    @Test
    fun `retry-after deponun verdigi beklemeden yukari yuvarlanir`() = runBlocking {
        val store = FakeQuotaStore()
        val limiter = instance(store, maxRequests = 1)

        assertNull(limiter.checkRetryAfterSeconds("client"))
        now = now.plusMillis(1_500)

        // Kalan 58,5 sn; saniyeye yuvarlanırken aşağı yuvarlamak istemciye
        // "şimdi dene" der ve ikinci bir 429 üretirdi.
        assertEquals(59, limiter.checkRetryAfterSeconds("client"))
    }

    @Test
    fun `pencere kaydiginda paylasilan kota yenilenir`() = runBlocking {
        val store = FakeQuotaStore()
        val first = instance(store, maxRequests = 1)
        val second = instance(store, maxRequests = 1)

        assertNull(first.checkRetryAfterSeconds("client"))
        assertNotNull(second.checkRetryAfterSeconds("client"))

        now = now.plusSeconds(61)
        assertNull("pencere gectikten sonra hangi ornek olursa olsun izin verilmeli", second.checkRetryAfterSeconds("client"))
    }

    @Test
    fun `cagiran kimligi depoya ham gitmez`() = runBlocking {
        val store = FakeQuotaStore()
        val limiter = instance(store)

        limiter.checkRetryAfterSeconds("ip:203.0.113.7")

        val keys = store.observedKeys
        assertEquals(1, keys.size)
        val key = keys.single()
        assertTrue("anahtar on eki korunmali", key.startsWith(QuotaKeyBuilder.DEFAULT_PREFIX))
        assertFalse("ham IP depoya yazilmamali", key.contains("203.0.113.7"))
    }

    // --- Depo erişilemediğinde (ADR-0018 Karar 2) -------------------------

    @Test
    fun `depo erisilemezse kota ornek basina uygulanmaya devam eder`() = runBlocking {
        val store = FakeQuotaStore()
        val limiter = instance(store, maxRequests = 2)
        store.failWith = { QuotaStoreUnavailableException("baglanti yok") }

        assertNull("fail-closed degil: istek dusurulmemeli", limiter.checkRetryAfterSeconds("client"))
        assertNull(limiter.checkRetryAfterSeconds("client"))
        assertNotNull("fail-open degil: kota hala uygulanmali", limiter.checkRetryAfterSeconds("client"))
    }

    @Test
    fun `degrade modda depo her istekte yeniden denenmez`() = runBlocking {
        val store = FakeQuotaStore()
        val limiter = instance(store, maxRequests = 100, retryAfterFailure = Duration.ofSeconds(5))
        store.failWith = { QuotaStoreUnavailableException("baglanti yok") }

        repeat(10) { limiter.checkRetryAfterSeconds("client") }

        assertEquals(
            "olu depoya her istekte dokunmak, her istege baglanti zaman asimi eklerdi",
            1,
            store.callCount,
        )
    }

    @Test
    fun `bekleme suresi dolunca depo yeniden denenir ve mod duzelir`() = runBlocking {
        val store = FakeQuotaStore()
        val limiter = instance(store, maxRequests = 100, retryAfterFailure = Duration.ofSeconds(5))
        store.failWith = { QuotaStoreUnavailableException("baglanti yok") }

        limiter.checkRetryAfterSeconds("client")
        assertEquals(QuotaMode.SHARED_DEGRADED, limiter.mode())

        store.failWith = null
        now = now.plusSeconds(6)
        assertNull(limiter.checkRetryAfterSeconds("client"))

        assertEquals(QuotaMode.SHARED, limiter.mode())
        assertEquals(2, store.callCount)
    }

    /**
     * Yedek sayaç, depo çalışırken de besleniyor. Beslenmeseydi arıza anında
     * sıfırdan başlar ve her çağırana bir pencere dolusu bedava istek verirdi —
     * yani degrade mod, tam da maliyetin arttığı anda kotayı gevşetirdi.
     */
    @Test
    fun `yedek sayac depo calisirken de beslenir`() = runBlocking {
        val store = FakeQuotaStore()
        val limiter = instance(store, maxRequests = 2)

        assertNull(limiter.checkRetryAfterSeconds("client"))
        assertNull(limiter.checkRetryAfterSeconds("client"))

        store.failWith = { QuotaStoreUnavailableException("baglanti koptu") }

        assertNotNull(
            "yedek sayac bu cagiranin kotasini zaten dolu gormeli",
            limiter.checkRetryAfterSeconds("client"),
        )
    }

    @Test
    fun `reddedilen istek yedek sayaca islenmez`() = runBlocking {
        val store = FakeQuotaStore()
        val fallback = InMemoryRateLimiter(3, window) { now }
        val limiter = instance(store, maxRequests = 1, fallback = fallback)

        assertNull(limiter.checkRetryAfterSeconds("client"))
        repeat(5) { assertNotNull(limiter.checkRetryAfterSeconds("client")) }

        // Yerel sayaçta yalnız kabul edilen tek istek olmalı; reddedilenler de
        // işlenseydi yerel sayaç paylaşılandan hızlı dolar ve degrade mod
        // gereğinden sert olurdu.
        store.failWith = { QuotaStoreUnavailableException("koptu") }
        assertNull(limiter.checkRetryAfterSeconds("client"))
        assertNull(limiter.checkRetryAfterSeconds("client"))
        assertNotNull(limiter.checkRetryAfterSeconds("client"))
    }

    @Test
    fun `saglikli durumda mod paylasilan`() = runBlocking {
        val limiter = instance(FakeQuotaStore())
        assertEquals(QuotaMode.SHARED, limiter.mode())
        limiter.checkRetryAfterSeconds("client")
        assertEquals(QuotaMode.SHARED, limiter.mode())
    }

    /**
     * Script hatası (`-ERR`) bir kusurdur ama isteği düşürmez: kullanıcı
     * tarafında tam kesinti yerine degrade kota görünür, neden log'a yazılır.
     */
    @Test
    fun `script hatasi da degrade moda dusurur`() = runBlocking {
        val store = FakeQuotaStore()
        val limiter = instance(store, maxRequests = 2)
        store.failWith = { QuotaStoreUnavailableException("Kota script'i reddedildi: ERR ...") }

        assertNull(limiter.checkRetryAfterSeconds("client"))
        assertEquals(QuotaMode.SHARED_DEGRADED, limiter.mode())
    }
}
