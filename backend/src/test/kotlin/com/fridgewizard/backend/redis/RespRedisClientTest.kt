package com.fridgewizard.backend.redis

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

/**
 * RESP2 tel biçimi (issue #82).
 *
 * Elle yazılmış bir protokol istemcisinin bedeli budur: çerçeveleme testle
 * bağlanmazsa, hata ancak üretimde ve kota sessizce degrade moda düşerek
 * görünür.
 */
class RespRedisClientTest {

    private fun client(server: FakeRespServer, readTimeout: Duration = Duration.ofSeconds(2)) =
        RespRedisClient(server.uri, readTimeout = readTimeout, connectTimeout = Duration.ofSeconds(2))

    @Test
    fun `komut resp dizisi olarak kodlanir`() = runBlocking {
        FakeRespServer { "+PONG\r\n" }.use { server ->
            client(server).use { redis ->
                val reply = redis.command("PING")

                assertEquals(RedisReply.Text("PONG"), reply)
                assertEquals(listOf(listOf("PING")), server.received.toList())
            }
        }
    }

    @Test
    fun `cok argumanli komut sirayla gonderilir`() = runBlocking {
        FakeRespServer { ":1\r\n" }.use { server ->
            client(server).use { redis ->
                redis.command("EVALSHA", "abc", "1", "fw:quota:key", "42")

                assertEquals(
                    listOf("EVALSHA", "abc", "1", "fw:quota:key", "42"),
                    server.received.single(),
                )
            }
        }
    }

    /**
     * Uzunluk **bayt** cinsindendir. Karakter sayısı gönderilirse Türkçe bir
     * anahtar çerçeveyi kaydırır ve bağlantı bir daha toparlanmaz.
     */
    @Test
    fun `utf-8 argumanlar bayt uzunluguyla kodlanir`() = runBlocking {
        FakeRespServer { "+OK\r\n" }.use { server ->
            client(server).use { redis ->
                redis.command("SET", "çöğüşı", "değer")

                assertEquals(listOf("SET", "çöğüşı", "değer"), server.received.single())
            }
        }
    }

    @Test
    fun `tamsayi yaniti ayristirilir`() = runBlocking {
        FakeRespServer { ":42\r\n" }.use { server ->
            client(server).use { redis ->
                assertEquals(RedisReply.Number(42), redis.command("ZCARD", "k"))
            }
        }
    }

    @Test
    fun `bulk yanit ve yoklugu ayristirilir`() = runBlocking {
        FakeRespServer { command -> if (command[1] == "var") "\$5\r\ndeger\r\n" else "\$-1\r\n" }.use { server ->
            client(server).use { redis ->
                assertEquals(RedisReply.Text("deger"), redis.command("GET", "var"))
                assertNull((redis.command("GET", "yok") as RedisReply.Text).value)
            }
        }
    }

    @Test
    fun `dizi yaniti tamsayi listesine cevrilir`() = runBlocking {
        FakeRespServer { "*2\r\n:0\r\n:58500\r\n" }.use { server ->
            client(server).use { redis ->
                assertEquals(listOf(0L, 58_500L), redis.command("EVAL", "...").asLongList())
            }
        }
    }

    @Test
    fun `bulk elemanli dizi de tamsayiya cevrilir`() = runBlocking {
        FakeRespServer { "*2\r\n\$1\r\n1\r\n\$1\r\n0\r\n" }.use { server ->
            client(server).use { redis ->
                assertEquals(listOf(1L, 0L), redis.command("EVAL", "...").asLongList())
            }
        }
    }

    @Test
    fun `hata yaniti komut istisnasina cevrilir`() = runBlocking {
        FakeRespServer { "-NOSCRIPT No matching script.\r\n" }.use { server ->
            client(server).use { redis ->
                val error = runCatching { redis.command("EVALSHA", "abc") }.exceptionOrNull()

                assertTrue(error is RedisCommandException)
                assertTrue((error as RedisCommandException).isNoScript)
            }
        }
    }

    @Test
    fun `komut hatasi baglantiyi yakmaz`() = runBlocking {
        FakeRespServer { command ->
            if (command[0] == "EVALSHA") "-NOSCRIPT yok\r\n" else "+OK\r\n"
        }.use { server ->
            client(server).use { redis ->
                runCatching { redis.command("EVALSHA", "abc") }
                redis.command("EVAL", "script")

                assertEquals("ikinci komut ayni baglantidan gitmeli", 1, server.connectionCount.get())
            }
        }
    }

    @Test
    fun `baglanti havuzdan yeniden kullanilir`() = runBlocking {
        FakeRespServer { "+PONG\r\n" }.use { server ->
            client(server).use { redis ->
                repeat(5) { redis.command("PING") }

                assertEquals(1, server.connectionCount.get())
                assertEquals(5, server.received.size)
            }
        }
    }

    @Test
    fun `sunucu baglantiyi kapatirsa ulasilamaz hatasi doner`() = runBlocking {
        FakeRespServer { null }.use { server ->
            client(server).use { redis ->
                val error = runCatching { redis.command("PING") }.exceptionOrNull()

                assertTrue("gelen: $error", error is RedisUnavailableException)
            }
        }
    }

    /**
     * Kota kontrolü isteğin önünde durur; yanıtsız bir sunucu her isteği
     * süresiz bekletirse kota deposunun arızası servisin arızası olurdu.
     */
    @Test
    fun `yanit gelmezse zaman asimina ugrar`() = runBlocking {
        FakeRespServer { "" }.use { server ->
            client(server, readTimeout = Duration.ofMillis(200)).use { redis ->
                val started = System.nanoTime()
                val error = runCatching { redis.command("PING") }.exceptionOrNull()
                val elapsedMillis = (System.nanoTime() - started) / 1_000_000

                assertTrue("gelen: $error", error is RedisUnavailableException)
                assertTrue("zaman asimi sinirin cok uzerinde: $elapsedMillis ms", elapsedMillis < 5_000)
            }
        }
    }

    @Test
    fun `ulasilamayan adres baglanti hatasi verir`() = runBlocking {
        // Ayrılmış (RFC 5737) adres: yönlendirilmez, bağlantı kurulmaz.
        val redis = RespRedisClient(
            RedisUri.parse("redis://192.0.2.1:6379"),
            connectTimeout = Duration.ofMillis(300),
            readTimeout = Duration.ofMillis(300),
        )
        redis.use {
            val error = runCatching { it.command("PING") }.exceptionOrNull()
            assertTrue("gelen: $error", error is RedisUnavailableException)
        }
    }

    @Test
    fun `parola verildiginde auth el sikismasi yapilir`() = runBlocking {
        FakeRespServer { "+OK\r\n" }.use { server ->
            val uri = server.uri.copy(password = "s3cr3t", database = 3)
            RespRedisClient(uri, readTimeout = Duration.ofSeconds(2)).use { redis ->
                redis.command("PING")

                assertEquals(
                    listOf(listOf("AUTH", "s3cr3t"), listOf("SELECT", "3"), listOf("PING")),
                    server.received.toList(),
                )
            }
        }
    }

    @Test
    fun `kullanici adi verildiginde auth iki argumanli gonderilir`() = runBlocking {
        FakeRespServer { "+OK\r\n" }.use { server ->
            val uri = server.uri.copy(username = "default", password = "s3cr3t")
            RespRedisClient(uri, readTimeout = Duration.ofSeconds(2)).use { redis ->
                redis.command("PING")

                assertEquals(listOf("AUTH", "default", "s3cr3t"), server.received.first())
            }
        }
    }

    @Test
    fun `bos komut reddedilir`() = runBlocking {
        FakeRespServer { "+OK\r\n" }.use { server ->
            client(server).use { redis ->
                assertTrue(
                    runCatching { redis.command() }.exceptionOrNull() is IllegalArgumentException,
                )
            }
        }
    }
}

/** Testlerde istemciyi kapatmayı unutmamak için. */
private inline fun <T : RedisClient, R> T.use(block: (T) -> R): R = try {
    block(this)
} finally {
    close()
}
