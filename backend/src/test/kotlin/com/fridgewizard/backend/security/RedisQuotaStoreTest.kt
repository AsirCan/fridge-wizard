package com.fridgewizard.backend.security

import com.fridgewizard.backend.redis.RedisClient
import com.fridgewizard.backend.redis.RedisCommandException
import com.fridgewizard.backend.redis.RedisReply
import com.fridgewizard.backend.redis.RedisUnavailableException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * Deponun Redis'e **ne gönderdiği** ve yanıtı nasıl yorumladığı (issue #82).
 *
 * Script'in kendi davranışı burada değil, `RedisQuotaStoreIntegrationTest`
 * içinde gerçek sunucuya karşı ölçülür — sahte istemciye karşı yeşil olan bir
 * komut dizisi gerçek Redis'te reddedilebilir.
 */
class RedisQuotaStoreTest {

    private val now: Instant = Instant.parse("2026-08-15T09:00:00Z")

    private class RecordingRedisClient(
        private val replies: MutableList<Result<RedisReply>>,
    ) : RedisClient {
        val commands = mutableListOf<List<String>>()
        var closed = false
            private set

        override suspend fun command(vararg args: String): RedisReply {
            commands += args.toList()
            return replies.removeFirstOrNull()?.getOrThrow()
                ?: RedisReply.Items(listOf(RedisReply.Number(1), RedisReply.Number(0)))
        }

        override fun close() {
            closed = true
        }
    }

    private fun allowedReply() = Result.success(
        RedisReply.Items(listOf(RedisReply.Number(1), RedisReply.Number(0))) as RedisReply,
    )

    private fun rejectedReply(waitMillis: Long) = Result.success(
        RedisReply.Items(listOf(RedisReply.Number(0), RedisReply.Number(waitMillis))) as RedisReply,
    )

    @Test
    fun `once evalsha gonderilir ve script argumanlari eksiksizdir`() = runBlocking {
        val client = RecordingRedisClient(mutableListOf(allowedReply()))
        val store = RedisQuotaStore(client, instanceId = "orn1")

        val decision = store.tryAcquire("fw:quota:abc", limit = 30, window = Duration.ofSeconds(60), now = now)

        assertEquals(QuotaDecision.Allowed, decision)
        val command = client.commands.single()
        assertEquals("EVALSHA", command[0])
        assertEquals(RedisQuotaStore.SCRIPT_SHA1, command[1])
        assertEquals("1", command[2])
        assertEquals("fw:quota:abc", command[3])
        assertEquals(now.toEpochMilli().toString(), command[4])
        assertEquals("60000", command[5])
        assertEquals("30", command[6])
        assertTrue("vurus uyesi ornek kimligini tasimali", command[7].startsWith("orn1-"))
    }

    /**
     * Vuruş üyesi benzersiz olmazsa `ZADD` mevcut üyenin skorunu günceller;
     * küme büyümez ve kota **hiç dolmaz**.
     */
    @Test
    fun `her vurus benzersiz uye kullanir`() = runBlocking {
        val client = RecordingRedisClient(mutableListOf(allowedReply(), allowedReply()))
        val store = RedisQuotaStore(client, instanceId = "orn1")

        store.tryAcquire("k", 30, Duration.ofSeconds(60), now)
        store.tryAcquire("k", 30, Duration.ofSeconds(60), now)

        assertNotEquals(client.commands[0][7], client.commands[1][7])
    }

    @Test
    fun `farkli orneklerin uyeleri cakismaz`() = runBlocking {
        val first = RecordingRedisClient(mutableListOf(allowedReply()))
        val second = RecordingRedisClient(mutableListOf(allowedReply()))

        RedisQuotaStore(first, instanceId = "orn1").tryAcquire("k", 30, Duration.ofSeconds(60), now)
        RedisQuotaStore(second, instanceId = "orn2").tryAcquire("k", 30, Duration.ofSeconds(60), now)

        assertNotEquals(first.commands[0][7], second.commands[0][7])
    }

    /**
     * Sunucu yeniden başladığında script önbelleği boşalır. `NOSCRIPT`
     * ele alınmazsa kota kalıcı olarak degrade moda düşer ve bir daha
     * toparlanmaz.
     */
    @Test
    fun `noscript yanitinda tam metinle eval gonderilir`() = runBlocking {
        val client = RecordingRedisClient(
            mutableListOf(
                Result.failure(RedisCommandException("NOSCRIPT No matching script.")),
                allowedReply(),
            ),
        )
        val store = RedisQuotaStore(client)

        val decision = store.tryAcquire("k", 30, Duration.ofSeconds(60), now)

        assertEquals(QuotaDecision.Allowed, decision)
        assertEquals(2, client.commands.size)
        assertEquals("EVAL", client.commands[1][0])
        assertEquals(RedisQuotaStore.SLIDING_WINDOW_SCRIPT, client.commands[1][1])
    }

    @Test
    fun `red yaniti bekleme suresiyle donusturulur`() = runBlocking {
        val client = RecordingRedisClient(mutableListOf(rejectedReply(42_000)))
        val store = RedisQuotaStore(client)

        val decision = store.tryAcquire("k", 30, Duration.ofSeconds(60), now)

        assertEquals(QuotaDecision.Rejected(42_000), decision)
    }

    /**
     * Bozuk bir bekleme değeri (saatler arası kayma, script kusuru) pencereden
     * uzun bir `Retry-After` üretirse istemci gereksiz yere uzun süre susardı.
     */
    @Test
    fun `bekleme suresi pencereyle sinirlanir`() = runBlocking {
        val client = RecordingRedisClient(mutableListOf(rejectedReply(9_000_000), rejectedReply(0)))
        val store = RedisQuotaStore(client)

        assertEquals(
            QuotaDecision.Rejected(60_000),
            store.tryAcquire("k", 30, Duration.ofSeconds(60), now),
        )
        assertEquals(
            QuotaDecision.Rejected(1),
            store.tryAcquire("k", 30, Duration.ofSeconds(60), now),
        )
    }

    @Test
    fun `ulasilamayan sunucu depo hatasina cevrilir`() = runBlocking {
        val client = RecordingRedisClient(
            mutableListOf(Result.failure(RedisUnavailableException("baglanti yok"))),
        )
        val store = RedisQuotaStore(client)

        val error = runCatching { store.tryAcquire("k", 30, Duration.ofSeconds(60), now) }.exceptionOrNull()

        assertTrue(error is QuotaStoreUnavailableException)
    }

    @Test
    fun `noscript disindaki komut hatasi da depo hatasina cevrilir`() = runBlocking {
        val client = RecordingRedisClient(
            mutableListOf(Result.failure(RedisCommandException("ERR unknown command"))),
        )
        val store = RedisQuotaStore(client)

        val error = runCatching { store.tryAcquire("k", 30, Duration.ofSeconds(60), now) }.exceptionOrNull()

        assertTrue(error is QuotaStoreUnavailableException)
        assertEquals(1, client.commands.size)
    }

    @Test
    fun `kapatma istemciye iletilir`() {
        val client = RecordingRedisClient(mutableListOf())
        RedisQuotaStore(client).close()
        assertTrue(client.closed)
    }
}
