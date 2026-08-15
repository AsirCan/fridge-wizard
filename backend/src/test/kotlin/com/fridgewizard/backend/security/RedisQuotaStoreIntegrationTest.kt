package com.fridgewizard.backend.security

import com.fridgewizard.backend.redis.RedisReply
import com.fridgewizard.backend.redis.RedisUri
import com.fridgewizard.backend.redis.RespRedisClient
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * Kayan pencere script'inin **gerçek Redis'e karşı** davranışı (issue #82).
 *
 * Neden ayrı bir test: sahte istemciye karşı yeşil olan bir komut dizisi
 * gerçek sunucuda yanlış olabilir. Lua'daki sayı biçimlendirmesi bunun somut
 * örneğidir — Lua 5.1 sayıları çift duyarlıklıdır ve milisaniye zaman
 * damgaları `tostring` ile üstel biçime düşerek hassasiyet kaybeder. Bu tür
 * bir hata yalnız burada görünür.
 *
 * **Koşma koşulu:** `QUOTA_REDIS_TEST_URL` tanımlı olmalı. CI'da
 * `pr-validation.yml` bir `redis:7-alpine` servis konteyneri kaldırır ve
 * değişkeni verir, yani required check içinde koşar. Yerelde:
 *
 * ```
 * docker run -d --rm -p 6399:6379 redis:7-alpine
 * QUOTA_REDIS_TEST_URL=redis://127.0.0.1:6399 ./gradlew :backend:test
 * ```
 *
 * Saat **enjekte edilir** (`tryAcquire(..., now)`): script zamanı sunucudan
 * okumadığı için pencere kayması `Thread.sleep` olmadan sınanabiliyor. Bu,
 * testi hızlı ve flaky olmaktan uzak tutar.
 */
class RedisQuotaStoreIntegrationTest {

    private val window: Duration = Duration.ofSeconds(60)
    private val now: Instant = Instant.parse("2026-08-15T09:00:00Z")

    private lateinit var client: RespRedisClient
    private lateinit var keyPrefix: String

    @Before
    fun connect() {
        val url = System.getenv(REDIS_URL_ENV)
        Assume.assumeTrue(
            "$REDIS_URL_ENV tanımlı değil; gerçek Redis'e karşı koşan kota testleri atlandı " +
                "(TEST_LOG.md'ye kaydedilir).",
            !url.isNullOrBlank(),
        )
        client = RespRedisClient(RedisUri.parse(url!!), readTimeout = Duration.ofSeconds(5))
        // Her koşu kendi anahtar uzayında: paralel koşular ve artık kayıtlar
        // birbirini kirletmesin.
        keyPrefix = "fw:test:${UUID.randomUUID()}:"
    }

    @After
    fun disconnect() {
        if (::client.isInitialized) {
            // Yalnız bu koşunun anahtarları silinir. `FLUSHDB` daha kısa olurdu
            // ama testin yanlışlıkla paylaşılan bir Redis'e yöneltilmesi
            // hâlinde başka bir şeyin verisini siler.
            runBlocking {
                client.command(
                    "EVAL",
                    "for _, k in ipairs(redis.call('KEYS', ARGV[1])) do redis.call('DEL', k) end return 1",
                    "0",
                    "$keyPrefix*",
                )
            }
            client.close()
        }
    }

    private fun store(instanceId: String = "orn") = RedisQuotaStore(client, instanceId = instanceId)

    private fun key(name: String = "client") = keyPrefix + name

    @Test
    fun `sinir altinda izin verilir ustunde reddedilir`() = runBlocking {
        val store = store()
        val key = key()

        repeat(3) { assertEquals(QuotaDecision.Allowed, store.tryAcquire(key, 3, window, now)) }

        val decision = store.tryAcquire(key, 3, window, now)
        assertTrue("dorduncu istek reddedilmeli", decision is QuotaDecision.Rejected)
        assertEquals(60_000, (decision as QuotaDecision.Rejected).retryAfterMillis)
    }

    /**
     * Issue #82'nin kabul ölçütü, gerçek sayaç üzerinde: *"Birden çok örnekle
     * koşarken toplam kota yapılandırılan değeri aşmaz."*
     */
    @Test
    fun `uc ornek tek sayaca yazar ve toplam kota degismez`() = runBlocking {
        val key = key()
        val instances = List(3) { store(instanceId = "orn$it") }

        val accepted = instances.sumOf { instance ->
            (1..5).count { instance.tryAcquire(key, 4, window, now) == QuotaDecision.Allowed }
        }

        assertEquals("uc ornek 15 istek denedi; kota 4 ise 4 kabul edilmeli", 4, accepted)
    }

    /**
     * Vuruş üyesi örnek başına benzersiz değilse `ZADD` var olan üyenin skorunu
     * günceller: küme tek elemanda kalır ve kota **hiç dolmaz**. Bu test o
     * hatayı gerçek `ZADD` semantiğiyle yakalar.
     */
    @Test
    fun `ayni ornekten gelen vuruslar birbirinin uzerine yazmaz`() = runBlocking {
        val store = store(instanceId = "tek-ornek")
        val key = key()

        repeat(2) { assertEquals(QuotaDecision.Allowed, store.tryAcquire(key, 2, window, now)) }

        assertTrue(store.tryAcquire(key, 2, window, now) is QuotaDecision.Rejected)
        assertEquals(2, zcard(key))
    }

    @Test
    fun `pencere kaydiginda kota yenilenir`() = runBlocking {
        val store = store()
        val key = key()

        assertEquals(QuotaDecision.Allowed, store.tryAcquire(key, 1, window, now))
        assertTrue(store.tryAcquire(key, 1, window, now) is QuotaDecision.Rejected)

        val afterWindow = now.plusSeconds(61)
        assertEquals(QuotaDecision.Allowed, store.tryAcquire(key, 1, window, afterWindow))
        assertEquals("eskiyen vurus kumeden dusmeli", 1, zcard(key))
    }

    /**
     * Reddedilen istek pencereye **yazılmaz**. Yazılsaydı ısrarla deneyen bir
     * çağıranın penceresi her denemede tazelenir ve kota süresiz cezaya
     * dönüşürdü.
     */
    @Test
    fun `reddedilen istek pencereyi tazelemez`() = runBlocking {
        val store = store()
        val key = key()

        assertEquals(QuotaDecision.Allowed, store.tryAcquire(key, 1, window, now))
        repeat(5) { attempt ->
            store.tryAcquire(key, 1, window, now.plusSeconds(attempt.toLong() + 1))
        }

        assertEquals("yalnizca kabul edilen vurus kayitli olmali", 1, zcard(key))
        assertEquals(
            QuotaDecision.Allowed,
            store.tryAcquire(key, 1, window, now.plusSeconds(61)),
        )
    }

    @Test
    fun `bekleme suresi en eski vurusa gore hesaplanir`() = runBlocking {
        val store = store()
        val key = key()

        store.tryAcquire(key, 1, window, now)
        val decision = store.tryAcquire(key, 1, window, now.plusMillis(1_500))

        assertEquals(58_500, (decision as QuotaDecision.Rejected).retryAfterMillis)
    }

    /**
     * Milisaniye zaman damgası Lua'da `tostring` ile biçimlenirse üstel gösterime
     * düşer ve pencere sınırı saatler kayar. Skorun tam değerini okuyarak
     * hassasiyet kaybı olmadığını doğruluyoruz.
     */
    @Test
    fun `zaman damgasi hassasiyet kaybetmez`() = runBlocking {
        val store = store()
        val key = key()

        store.tryAcquire(key, 1, window, now)

        val scores = (client.command("ZRANGE", key, "0", "-1", "WITHSCORES") as RedisReply.Items).values
        val score = (scores[1] as RedisReply.Text).value!!.toDouble().toLong()
        assertEquals(now.toEpochMilli(), score)
    }

    @Test
    fun `anahtar pencere kadar yasar`() = runBlocking {
        val store = store()
        val key = key()

        store.tryAcquire(key, 5, window, now)

        val ttl = (client.command("PTTL", key) as RedisReply.Number).value
        assertTrue("kalan omur 0 ile pencere arasinda olmali, gelen: $ttl", ttl in 1..window.toMillis())
    }

    /**
     * Sunucu yeniden başladığında script önbelleği boşalır. `NOSCRIPT` ele
     * alınmazsa kota kalıcı olarak degrade moda düşerdi.
     */
    @Test
    fun `script onbellegi bosaldiginda yeniden yuklenir`() = runBlocking {
        val store = store()
        val key = key()
        store.tryAcquire(key, 5, window, now)

        client.command("SCRIPT", "FLUSH")

        assertEquals(QuotaDecision.Allowed, store.tryAcquire(key, 5, window, now))
    }

    @Test
    fun `farkli anahtarlar bagimsizdir`() = runBlocking {
        val store = store()

        assertEquals(QuotaDecision.Allowed, store.tryAcquire(key("a"), 1, window, now))
        assertEquals(QuotaDecision.Allowed, store.tryAcquire(key("b"), 1, window, now))
        assertTrue(store.tryAcquire(key("a"), 1, window, now) is QuotaDecision.Rejected)
    }

    private suspend fun zcard(key: String): Long =
        (client.command("ZCARD", key) as RedisReply.Number).value

    private companion object {
        const val REDIS_URL_ENV = "QUOTA_REDIS_TEST_URL"
    }
}
