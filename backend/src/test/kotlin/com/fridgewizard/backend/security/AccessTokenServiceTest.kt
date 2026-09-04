package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.Base64

/**
 * Kısa ömürlü erişim belirteci (issue #1, ADR-0008).
 *
 * Belirtecin kendisi güvenlik sınırıdır: imzası kurcalanabiliyorsa ya da
 * süresi dolmuş belirteç kabul ediliyorsa, Play Integrity doğrulaması da
 * anlamını yitirir.
 */
class AccessTokenServiceTest {

    private val secret = "b".repeat(AccessTokenService.MIN_SECRET_LENGTH)
    private var now: Instant = Instant.parse("2026-08-08T12:00:00Z")

    private fun service(ttl: Duration = Duration.ofMinutes(15)) =
        AccessTokenService(secret, ttl, clock = { now })

    @Test
    fun `uretilen belirtec dogrulanir ve cihaz kimligini tasir`() {
        val service = service()

        val issued = service.issue("cihaz-1")

        assertEquals(ClientIdentity("device:cihaz-1"), service.verify(issued.token))
        assertEquals(900L, issued.expiresInSeconds)
    }

    @Test
    fun `eksik belirtec MISSING_AUTH_TOKEN doner`() {
        val service = service()

        assertEquals(ApiErrorCode.MISSING_AUTH_TOKEN.name, codeOf { service.verify(null) })
        assertEquals(ApiErrorCode.MISSING_AUTH_TOKEN.name, codeOf { service.verify("   ") })
    }

    @Test
    fun `bicimsiz belirtec INVALID_AUTH_TOKEN doner`() {
        val service = service()

        assertEquals(ApiErrorCode.INVALID_AUTH_TOKEN.name, codeOf { service.verify("abc") })
        assertEquals(ApiErrorCode.INVALID_AUTH_TOKEN.name, codeOf { service.verify("a.b") })
        assertEquals(ApiErrorCode.INVALID_AUTH_TOKEN.name, codeOf { service.verify("a.b.c.d") })
    }

    /** Yükü değiştirip imzayı olduğu gibi bırakmak reddedilmelidir. */
    @Test
    fun `kurcalanmis yuk reddedilir`() {
        val service = service()
        val issued = service.issue("cihaz-1")
        val (header, _, signature) = issued.token.split('.')
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val forgedPayload = encoder.encodeToString(
            """{"sub":"baska-cihaz","iat":${now.epochSecond},"exp":${now.epochSecond + 900}}"""
                .toByteArray(Charsets.UTF_8),
        )

        val forged = "$header.$forgedPayload.$signature"

        assertEquals(ApiErrorCode.INVALID_AUTH_TOKEN.name, codeOf { service.verify(forged) })
    }

    /** Başka bir sırla üretilmiş belirteç kabul edilmemelidir. */
    @Test
    fun `baska sirla imzalanmis belirtec reddedilir`() {
        val other = AccessTokenService("z".repeat(AccessTokenService.MIN_SECRET_LENGTH), Duration.ofMinutes(15)) { now }
        val foreignToken = other.issue("cihaz-1").token

        assertEquals(ApiErrorCode.INVALID_AUTH_TOKEN.name, codeOf { service().verify(foreignToken) })
    }

    @Test
    fun `suresi dolmus belirtec EXPIRED_AUTH_TOKEN doner`() {
        val service = service(Duration.ofMinutes(15))
        val issued = service.issue("cihaz-1")

        // Süre içindeyken geçerli.
        now = now.plus(Duration.ofMinutes(14))
        assertEquals(ClientIdentity("device:cihaz-1"), service.verify(issued.token))

        now = now.plus(Duration.ofMinutes(2))
        assertEquals(ApiErrorCode.EXPIRED_AUTH_TOKEN.name, codeOf { service.verify(issued.token) })
    }

    /**
     * `alg` header'dan okunmadığı için "alg: none" saldırısı burada mümkün
     * değil; header değiştirilirse imza doğrulaması zaten düşer.
     */
    @Test
    fun `header degisikligi imzayi gecersiz kilar`() {
        val service = service()
        val issued = service.issue("cihaz-1")
        val (_, payload, signature) = issued.token.split('.')
        val noneHeader = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"none","typ":"JWT"}""".toByteArray(Charsets.UTF_8))

        assertEquals(
            ApiErrorCode.INVALID_AUTH_TOKEN.name,
            codeOf { service.verify("$noneHeader.$payload.$signature") },
        )
    }

    @Test
    fun `kisa sir ile kurulum reddedilir`() {
        val error = runCatching { AccessTokenService("kisa", Duration.ofMinutes(15)) }.exceptionOrNull()
        assertTrue("kısa sır engellenmeli, gelen: $error", error is IllegalArgumentException)
    }

    @Test
    fun `sifir veya negatif omur reddedilir`() {
        listOf(Duration.ZERO, Duration.ofSeconds(-1)).forEach { ttl ->
            val error = runCatching { AccessTokenService(secret, ttl) }.exceptionOrNull()
            assertTrue("geçersiz ömür engellenmeli ($ttl), gelen: $error", error is IllegalArgumentException)
        }
    }

    /** Farklı cihazlar farklı kota anahtarına düşmelidir. */
    @Test
    fun `farkli cihazlar farkli kimlik uretir`() {
        val service = service()

        assertNotEquals(
            service.verify(service.issue("cihaz-1").token),
            service.verify(service.issue("cihaz-2").token),
        )
    }

    // --- Google ile giriş: belirteç iki talep taşır (issue #103, ADR-0021) ---

    @Test
    fun `hesap bagliyken kimlik hesaptan turer`() {
        val service = service()

        val issued = service.issue("cihaz-1", accountId = "a1b2c3d4e5f6")

        assertEquals(
            ClientIdentity(id = "account:a1b2c3d4e5f6", accountId = "a1b2c3d4e5f6"),
            service.verify(issued.token),
        )
    }

    @Test
    fun `hesapsiz belirtec eski davranisi korur`() {
        // Geriye uyumluluk: giriş yapmamış kullanıcı için hiçbir şey değişmedi.
        val service = service()

        val identity = service.verify(service.issue("cihaz-1").token)

        assertEquals(ClientIdentity(id = "device:cihaz-1", accountId = null), identity)
    }

    @Test
    fun `ayni hesap farkli cihazlarda ayni kimlige duser`() {
        // Kotanın hesaba bağlanmasının amacı bu: cihaz değişse de kova aynı.
        val service = service()

        val first = service.verify(service.issue("cihaz-1", accountId = "hesap-1").token)
        val second = service.verify(service.issue("cihaz-2", accountId = "hesap-1").token)

        assertEquals(first, second)
    }

    @Test
    fun `guvensiz talep degeri reddedilir`() {
        // Yük elle kuruluyor; tırnak içeren bir değer JSON'u bozar ve
        // belirtece istediğini yazdırabilirdi.
        val service = service()

        assertThrows(IllegalArgumentException::class.java) {
            service.issue("cihaz-1", accountId = """x","sub":"yonetici""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            service.issue("""cihaz","uid":"sahte""")
        }
    }

    private fun codeOf(block: () -> Unit): String {
        val error = runCatching(block).exceptionOrNull()
        assertTrue("ApiException bekleniyordu, gelen: $error", error is ApiException)
        return (error as ApiException).code
    }
}
