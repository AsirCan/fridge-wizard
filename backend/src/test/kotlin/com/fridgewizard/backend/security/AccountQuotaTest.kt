package com.fridgewizard.backend.security

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * Uzun pencereli hesap kotası (issue #146, ADR-0022).
 *
 * Buradaki üç davranış kusurun kendisini tarif ediyor: cihaz kimliği uzun
 * pencere için **yeterince yaşamıyor**, hesap kimliği yaşıyor, ve anonim
 * çağırana uzun pencereli kota uygulanmıyor. Kusurun aylarca fark
 * edilmemesinin sebebi tam olarak bu testlerin yokluğuydu.
 */
class AccountQuotaTest {

    private val now = Instant.parse("2026-09-04T12:00:00Z")
    private val secret = "s".repeat(AccessTokenService.MIN_SECRET_LENGTH)
    private val dailyWindow: Duration = Duration.ofDays(1)

    /** Sayacın gerçekten çağrılıp çağrılmadığını görünür kılar. */
    private class RecordingLimiter(private val retryAfterSeconds: Int?) : RateLimiter {
        val seenKeys = mutableListOf<String>()

        override suspend fun checkRetryAfterSeconds(clientId: String): Int? {
            seenKeys += clientId
            return retryAfterSeconds
        }

        override fun mode(): QuotaMode = QuotaMode.IN_MEMORY
    }

    private fun quota(limit: Int, limiter: RateLimiter) =
        AccountQuota(limiter = limiter, limit = limit, window = dailyWindow)

    private fun tokenService() = AccessTokenService(secret, Duration.ofMinutes(15)) { now }

    // --- Kabul ölçütü: anonim çağrıda uzun pencereli kota uygulanmaz ---

    @Test
    fun `anonim cagriya uzun pencereli kota uygulanmaz`() = runTest {
        // Her çağrıyı reddeden bir sayaç: kapı çalışmazsa test kırmızı olur.
        val limiter = RecordingLimiter(retryAfterSeconds = 3600)
        val anonymous = ClientIdentity(id = "device:abc", accountId = null)

        val retryAfter = quota(limit = 1, limiter = limiter).retryAfterSecondsFor(anonymous)

        assertNull("Anonim çağıranın uzun pencereli kotası olmamalı", retryAfter)
        // Sayaca hiç dokunulmaması ayrıca önemli: dokunulsaydı 15 dakikada bir
        // dönen cihaz kimlikleri paylaşılan depoda çöp anahtar biriktirirdi.
        assertTrue("Anonim çağrıda sayaca dokunulmamalı, görülen: ${limiter.seenKeys}", limiter.seenKeys.isEmpty())
    }

    @Test
    fun `hesap bagli cagriya uzun pencereli kota uygulanir`() = runTest {
        val limiter = RecordingLimiter(retryAfterSeconds = 3600)
        val signedIn = ClientIdentity(id = "account:hesap-1", accountId = "hesap-1")

        val retryAfter = quota(limit = 1, limiter = limiter).retryAfterSecondsFor(signedIn)

        assertEquals(3600, retryAfter)
        assertEquals(listOf("${AccountQuota.KEY_PREFIX}hesap-1"), limiter.seenKeys)
    }

    // --- Kabul ölçütü: cihaz değişse de aynı kota anahtarı ---

    @Test
    fun `giris yapmis kullanici cihaz degisse de ayni kotaya duser`() = runTest {
        val service = tokenService()
        // Aynı hesap, iki farklı cihaz kimliği: telefon değişimi ya da —
        // gerçekte çok daha sık — sıradan bir belirteç yenilemesi.
        val firstDevice = service.verify(service.issue("cihaz-A", accountId = "hesap-1").token)
        val secondDevice = service.verify(service.issue("cihaz-B", accountId = "hesap-1").token)
        val quota = quota(limit = 2, InMemoryRateLimiter(2, dailyWindow) { now })

        assertNull("1. istek geçmeli", quota.retryAfterSecondsFor(firstDevice))
        assertNull("2. istek geçmeli", quota.retryAfterSecondsFor(secondDevice))
        // Üçüncü istek reddedilmeli: iki cihaz **tek** kovayı paylaşıyor.
        assertNotNull("Kota iki cihaz arasında paylaşılmalı", quota.retryAfterSecondsFor(firstDevice))
    }

    @Test
    fun `cihaz kimligi degisirse hesapsiz kota kovasi da degisir`() = runTest {
        // Bugünkü davranışın kaydı: hesap yokken kimlik cihazdan türer ve her
        // belirteç takasında değişir. Kısa pencere için sorun değil (anahtar
        // 15 dk yaşar, pencere 1 dk), uzun pencere için **imkânsız**.
        val service = tokenService()

        val first = service.verify(service.issue("cihaz-A").token)
        val second = service.verify(service.issue("cihaz-B").token)

        assertNotEquals("Cihaz kimliği kalıcı değildir", first.id, second.id)
        assertNull(first.accountId)
        assertNull(second.accountId)
    }

    // --- İki katmanın anahtarları çakışmamalı ---

    @Test
    fun `uzun pencereli anahtar kisa pencereli kimlikle cakismaz`() {
        val identity = ClientIdentity(id = "account:hesap-1", accountId = "hesap-1")

        // Aynı dize olsaydı iki katman paylaşılan depoda aynı sayaca yazardı:
        // iki farklı sınır ve iki farklı pencere tek anahtarı taşıyamaz.
        assertNotEquals(identity.id, AccountQuota.keyFor(identity.accountId!!))
    }

    @Test
    fun `gecersiz sinir ve pencere reddedilir`() {
        val limiter = RecordingLimiter(retryAfterSeconds = null)

        assertTrue(
            runCatching { AccountQuota(limiter, limit = 0, window = dailyWindow) }.exceptionOrNull()
                is IllegalArgumentException,
        )
        assertTrue(
            runCatching { AccountQuota(limiter, limit = 1, window = Duration.ZERO) }.exceptionOrNull()
                is IllegalArgumentException,
        )
    }
}
