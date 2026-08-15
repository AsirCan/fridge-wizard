package com.fridgewizard.backend.redis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** `REDIS_URL` ayrıştırması (issue #82). */
class RedisUriTest {

    @Test
    fun `sade adres varsayilan portu kullanir`() {
        val uri = RedisUri.parse("redis://localhost")

        assertEquals("localhost", uri.host)
        assertEquals(RedisUri.DEFAULT_PORT, uri.port)
        assertFalse(uri.useTls)
        assertNull(uri.password)
        assertEquals(0, uri.database)
    }

    @Test
    fun `rediss semasi tls ister`() {
        assertTrue(RedisUri.parse("rediss://ornek.upstash.io:6379").useTls)
    }

    @Test
    fun `kullanicisiz parola ayristirilir`() {
        val uri = RedisUri.parse("rediss://:s3cr3t@ornek.host:6380/2")

        assertNull(uri.username)
        assertEquals("s3cr3t", uri.password)
        assertEquals(6380, uri.port)
        assertEquals(2, uri.database)
    }

    @Test
    fun `kullanici adi ve parola birlikte ayristirilir`() {
        val uri = RedisUri.parse("rediss://default:s3cr3t@ornek.host")

        assertEquals("default", uri.username)
        assertEquals("s3cr3t", uri.password)
    }

    /**
     * Bağlantı sorunlarını ayıklarken adres loglanır. Parolanın log toplayıcıya
     * düşmesi, sırrı sır olmaktan çıkarır.
     */
    @Test
    fun `aciklama parolayi gizler`() {
        val description = RedisUri.parse("rediss://default:s3cr3t@ornek.host:6380/2").describe()

        assertFalse(description.contains("s3cr3t"))
        assertTrue(description.contains("ornek.host:6380"))
        assertEquals("rediss://***@ornek.host:6380/2", description)
        assertEquals(description, RedisUri.parse("rediss://default:s3cr3t@ornek.host:6380/2").toString())
    }

    @Test
    fun `desteklenmeyen sema reddedilir`() {
        val error = runCatching { RedisUri.parse("http://ornek.host") }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error!!.message!!.contains("redis://"))
    }

    @Test
    fun `sayi olmayan veritabani reddedilir`() {
        assertTrue(
            runCatching { RedisUri.parse("redis://ornek.host/abc") }.exceptionOrNull()
                is IllegalArgumentException,
        )
    }

    @Test
    fun `host icermeyen adres reddedilir`() {
        assertTrue(
            runCatching { RedisUri.parse("redis:///") }.exceptionOrNull() is IllegalArgumentException,
        )
    }
}
