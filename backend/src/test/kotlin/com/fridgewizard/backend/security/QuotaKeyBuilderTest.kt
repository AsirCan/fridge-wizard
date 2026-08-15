package com.fridgewizard.backend.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kota anahtarı üretimi (issue #82).
 *
 * İki koşul aynı anda sağlanmalı ve ikisi birbirine ters çeker: anahtar tüm
 * örneklerde **aynı** olmalı (yoksa paylaşılan sayaç yoktur) ama ham çağıran
 * kimliğini **taşımamalı** (yoksa kota deposu kişisel veri deposu olur).
 */
class QuotaKeyBuilderTest {

    private fun builder(salt: String = "ortak-tuz", prefix: String = QuotaKeyBuilder.DEFAULT_PREFIX) =
        QuotaKeyBuilder(prefix, salt.toByteArray())

    @Test
    fun `ayni tuz ayni anahtari uretir`() {
        val first = builder().keyFor("ip:203.0.113.7")
        val second = builder().keyFor("ip:203.0.113.7")

        assertEquals("ayri ornekler ayni anahtari uretmezse paylasilan sayac yoktur", first, second)
    }

    @Test
    fun `farkli tuz farkli anahtar uretir`() {
        assertNotEquals(
            builder(salt = "tuz-a").keyFor("ip:203.0.113.7"),
            builder(salt = "tuz-b").keyFor("ip:203.0.113.7"),
        )
    }

    @Test
    fun `farkli cagiran farkli anahtar`() {
        val keyBuilder = builder()
        assertNotEquals(keyBuilder.keyFor("ip:203.0.113.7"), keyBuilder.keyFor("ip:203.0.113.8"))
    }

    @Test
    fun `anahtar ham kimligi tasimaz`() {
        val key = builder().keyFor("ip:203.0.113.7")

        assertFalse(key.contains("203.0.113.7"))
        assertFalse(key.contains("ip:"))
    }

    @Test
    fun `anahtar sabit uzunlukta ve on ekli`() {
        val keyBuilder = builder(prefix = "test:")
        val short = keyBuilder.keyFor("a")
        val long = keyBuilder.keyFor("a".repeat(4_096))

        assertTrue(short.startsWith("test:"))
        assertEquals("anahtar uzunlugu girdiden bagimsiz olmali", short.length, long.length)
        assertEquals("test:".length + 32, short.length)
        assertTrue("onaltilik gosterim bekleniyor", short.removePrefix("test:").all { it in "0123456789abcdef" })
    }

    @Test
    fun `bos tuz kabul edilmez`() {
        val error = runCatching { QuotaKeyBuilder("p:", ByteArray(0)) }.exceptionOrNull()
        assertTrue("bos tuz sessizce kabul edilmemeli", error is IllegalArgumentException)
    }

    /**
     * Anahtar üreticisi istek yolunda ve iş parçacıkları arasında paylaşılıyor;
     * `Mac` nesnesi iş parçacığı güvenli değildir. Aynı girdi farklı iş
     * parçacıklarında farklı anahtar üretirse kota sessizce bölünürdü.
     */
    @Test
    fun `es zamanli kullanimda anahtar kararlidir`() {
        val keyBuilder = builder()
        val expected = keyBuilder.keyFor("ip:203.0.113.7")

        val results = (1..8).map {
            Thread {
                repeat(200) { check(keyBuilder.keyFor("ip:203.0.113.7") == expected) }
            }
        }
        results.forEach(Thread::start)
        results.forEach(Thread::join)
    }
}
