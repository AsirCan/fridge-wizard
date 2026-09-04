package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * Giriş nonce'unun üretimi ve tüketimi (issue #103, ADR-0021).
 *
 * Nonce **durum tutmaz**: imzalıdır, yani her örnek onu paylaşılan bir depo
 * olmadan doğrulayabilir. Testler bu sözleşmeyi ve tek kullanımlık katmanın
 * yokluğunda ne kaybedildiğini sabitler.
 */
class AuthNonceServiceTest {

    // Tekrarlanan karakter, deponun diğer testlerindeki kalıbın aynısı
    // (`AccessTokenServiceTest`, `AuthTokenFlowTest`, `AccountIdHasherTest`).
    // Sebebi yalnız okunabilirlik değil: entropisi yüksek bir test dizesi
    // `gitleaks`'in `generic-api-key` kuralına takılır ve sır taraması kapısını
    // yanlış pozitifle kırmızıya çevirir. İlk hâli tam olarak buna takıldı.
    private val secret = "n".repeat(AccessTokenService.MIN_SECRET_LENGTH)
    private var now: Instant = Instant.parse("2026-09-04T12:00:00Z")

    private fun service(
        store: NonceSingleUseStore? = null,
        ttl: Duration = AuthNonceService.DEFAULT_TTL,
        withSecret: String = secret,
    ) = AuthNonceService(
        authTokenSecret = withSecret,
        timeToLive = ttl,
        clock = { now },
        singleUseStore = store,
    )

    private fun assertRejected(block: suspend () -> Unit) = runTest {
        val error = try {
            block()
            null
        } catch (cause: ApiException) {
            cause
        }
        assertEquals(ApiErrorCode.GOOGLE_NONCE_INVALID.name, error?.code)
    }

    @Test
    fun `uretilen nonce dogrulanir`() = runTest {
        val service = service()
        val issued = service.issue()
        service.consume(issued.value)
        assertEquals(AuthNonceService.DEFAULT_TTL.seconds, issued.expiresInSeconds)
    }

    @Test
    fun `her nonce farklidir`() {
        val service = service()
        val first = service.issue().value
        val second = service.issue().value
        // Aynı saniyede üretilen iki nonce da ayrışmalı: rastgelelik zamandan
        // değil SecureRandom'dan geliyor.
        assertNotEquals(first, second)
    }

    @Test
    fun `suresi gecmis nonce reddedilir`() {
        val service = service()
        val issued = service.issue()
        now = now.plusSeconds(AuthNonceService.DEFAULT_TTL.seconds + 1)
        assertRejected { service.consume(issued.value) }
    }

    @Test
    fun `kurcalanmis imza reddedilir`() {
        val service = service()
        val issued = service.issue()
        val tampered = issued.value.dropLast(4) + "AAAA"
        assertRejected { service.consume(tampered) }
    }

    @Test
    fun `sure alani degistirilirse reddedilir`() {
        // İmza gövdeyi kapsıyor: süreyi uzatmaya çalışmak imzayı bozar.
        val service = service()
        val parts = service.issue().value.split('.')
        val extended = "${parts[0]}.${now.epochSecond + 99_999}.${parts[2]}"
        assertRejected { service.consume(extended) }
    }

    @Test
    fun `baska sirla uretilmis nonce reddedilir`() {
        val issued = service(
            withSecret = "x".repeat(AccessTokenService.MIN_SECRET_LENGTH),
        ).issue()
        assertRejected { service().consume(issued.value) }
    }

    @Test
    fun `bicimsiz nonce reddedilir`() {
        assertRejected { service().consume("iki.parca") }
    }

    @Test
    fun `bos nonce reddedilir`() {
        assertRejected { service().consume(null) }
        assertRejected { service().consume("") }
    }

    @Test
    fun `tek kullanimlik depo ikinci kullanimi reddeder`() {
        val store = FakeNonceStore()
        val service = service(store = store)
        val issued = service.issue()
        assertRejected {
            service.consume(issued.value)
            service.consume(issued.value)
        }
    }

    @Test
    fun `depo yoksa ayni nonce ikinci kez kullanilabilir`() = runTest {
        // Dürüst kayıt: depo olmadan nonce **tek kullanımlık değildir**, yalnız
        // iki dakikayla sınırlıdır. Bu test o kaybı görünür kılıyor; sessizce
        // "koruma var" sanmak daha kötü olurdu.
        val service = service(store = null)
        val issued = service.issue()
        service.consume(issued.value)
        service.consume(issued.value)
    }

    @Test
    fun `depo hata verirse giris engellenmez`() = runTest {
        // ADR-0018 Karar 2'nin aynı tercihi: sayaç deposunun arızası,
        // kullanıcının uygulamayı kullanamamasına dönüşmemeli.
        val service = service(store = { _, _ -> error("redis yok") })
        val issued = service.issue()
        service.consume(issued.value)
    }

    @Test
    fun `depo anahtari ham nonce degildir`() = runTest {
        // Nonce bir sırdır; depoya ham hâlde yazmak onu üçüncü bir sisteme
        // taşımak olurdu.
        val store = FakeNonceStore()
        val service = service(store = store)
        val issued = service.issue()
        service.consume(issued.value)
        assertTrue("Depoya en az bir anahtar yazılmalı", store.keys.isNotEmpty())
        assertTrue(
            "Depo anahtarı ham nonce'u içermemeli",
            store.keys.none { it.contains(issued.value) },
        )
    }

    @Test
    fun `kisa sir ile kurulamaz`() {
        assertThrows(IllegalArgumentException::class.java) {
            AuthNonceService(authTokenSecret = "kisa")
        }
    }

    private class FakeNonceStore : NonceSingleUseStore {
        val keys = mutableListOf<String>()
        override suspend fun claim(key: String, ttl: Duration): Boolean {
            keys += key
            return keys.count { it == key } == 1
        }
    }
}
