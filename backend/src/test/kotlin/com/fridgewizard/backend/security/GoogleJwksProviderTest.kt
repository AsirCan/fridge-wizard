package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import java.security.interfaces.RSAPublicKey
import java.time.Duration
import java.time.Instant

/**
 * JWKS önbelleği, anahtar rotasyonu ve ağ hatası davranışı (issue #103).
 *
 * Buradaki asıl mesele "anahtar bulunuyor mu" değil, **kaç ağ isteği
 * yapıldığı**: bilinmeyen `kid` her seferinde yeniden çekmeyi tetiklerse
 * rastgele `kid` üreten biri servisi Google'a yönlendirilmiş bir yük
 * üretecine çevirir.
 */
class GoogleJwksProviderTest {

    private val keyPair = GoogleIdTokenFixtures.generateKeyPair()
    private val publicKey = keyPair.public as RSAPublicKey
    private var now: Instant = Instant.parse("2026-09-04T12:00:00Z")

    private fun provider(
        body: String = GoogleIdTokenFixtures.jwksJson(publicKey),
        cacheControl: String? = "public, max-age=3600",
    ): Pair<GoogleJwksProvider, MockEngine> {
        val engine = MockEngine {
            val headers = if (cacheControl == null) {
                headersOf(HttpHeaders.ContentType, "application/json")
            } else {
                headersOf(
                    HttpHeaders.ContentType to listOf("application/json"),
                    HttpHeaders.CacheControl to listOf(cacheControl),
                )
            }
            respond(content = body, headers = headers)
        }
        return GoogleJwksProvider(client = HttpClient(engine), clock = { now }) to engine
    }

    @Test
    fun `anahtar kid ile bulunur`() = runTest {
        val (jwks, _) = provider()
        assertNotNull(jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID))
    }

    @Test
    fun `modulus isaret bayti dogru okunur`() = runTest {
        // RSA modülünün en anlamlı biti her zaman 1'dir; `BigInteger(bytes)`
        // kullanılsaydı sayı negatif okunur ve doğrulama sessizce hep
        // başarısız olurdu. Kurulan anahtarın modülü orijinaliyle aynı olmalı.
        val (jwks, _) = provider()
        val key = jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID)
        assertEquals(publicKey.modulus, key?.modulus)
        assertEquals(publicKey.publicExponent, key?.publicExponent)
    }

    @Test
    fun `max-age icinde ikinci arama ag istegi uretmez`() = runTest {
        val (jwks, engine) = provider()
        jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID)
        jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID)
        assertEquals(1, engine.requestHistory.size)
    }

    @Test
    fun `max-age dolunca yeniden cekilir`() = runTest {
        val (jwks, engine) = provider(cacheControl = "public, max-age=120")
        jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID)
        now = now.plusSeconds(200)
        jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID)
        assertEquals(2, engine.requestHistory.size)
    }

    @Test
    fun `cache-control yoksa varsayilan sure kullanilir`() = runTest {
        val (jwks, engine) = provider(cacheControl = null)
        jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID)
        now = now.plusSeconds(1800)
        jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID)
        // Varsayılan bir saat: yarım saat sonra hâlâ önbellekten okunur.
        assertEquals(1, engine.requestHistory.size)
    }

    @Test
    fun `bilinmeyen kid bir kez yeniden cektirir ve bulunur`() = runTest {
        // Anahtar rotasyonu senaryosu: ilk yanıtta olmayan kid, ikinci
        // yanıtta var.
        val rotatedKey = GoogleIdTokenFixtures.generateKeyPair().public as RSAPublicKey
        var callCount = 0
        val engine = MockEngine {
            callCount++
            val body = if (callCount == 1) {
                GoogleIdTokenFixtures.jwksJson(publicKey, kid = "eski-kid")
            } else {
                GoogleIdTokenFixtures.jwksJson(rotatedKey, kid = "yeni-kid")
            }
            respond(
                content = body,
                headers = headersOf(
                    HttpHeaders.ContentType to listOf("application/json"),
                    HttpHeaders.CacheControl to listOf("public, max-age=3600"),
                ),
            )
        }
        val jwks = GoogleJwksProvider(client = HttpClient(engine), clock = { now })

        assertNotNull(jwks.keyFor("eski-kid"))
        assertNotNull(jwks.keyFor("yeni-kid"))
        assertEquals(2, callCount)
    }

    @Test
    fun `bilinmeyen kid pencere icinde ikinci kez ag istegi uretmez`() = runTest {
        // DoS kapısı: rastgele kid üreten biri dakikada bir istekten fazlasını
        // tetikleyememeli.
        val (jwks, engine) = provider()
        jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID)
        assertEquals(1, engine.requestHistory.size)

        assertNull(jwks.keyFor("rastgele-kid-1"))
        assertEquals(2, engine.requestHistory.size)

        assertNull(jwks.keyFor("rastgele-kid-2"))
        assertNull(jwks.keyFor("rastgele-kid-3"))
        assertEquals("Pencere kapalıyken yeni istek yapılmamalı", 2, engine.requestHistory.size)
    }

    @Test
    fun `pencere acildiktan sonra yeniden cekilir`() = runTest {
        val (jwks, engine) = provider()
        jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID)
        jwks.keyFor("bilinmeyen")
        assertEquals(2, engine.requestHistory.size)

        now = now.plus(Duration.ofMinutes(6))
        jwks.keyFor("bilinmeyen")
        assertEquals(3, engine.requestHistory.size)
    }

    @Test
    fun `JWKS 500 dondurunce UPSTREAM_TIMEOUT olur`() = runTest {
        val engine = MockEngine { respondError(HttpStatusCode.InternalServerError) }
        val jwks = GoogleJwksProvider(client = HttpClient(engine), clock = { now })
        val error = try {
            jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID)
            null
        } catch (cause: ApiException) {
            cause
        }
        // "Google'a ulaşamadım" ile "bu token sahte" aynı şey değildir;
        // kullanıcı yanlış bilgilendirilmemeli (ADR-0008 Karar 3 gerekçesi).
        assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, error?.code)
    }

    @Test
    fun `baglanti hatasi UPSTREAM_TIMEOUT olur`() = runTest {
        val engine = MockEngine { throw IOException("bağlantı yok") }
        val jwks = GoogleJwksProvider(client = HttpClient(engine), clock = { now })
        val error = try {
            jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID)
            null
        } catch (cause: ApiException) {
            cause
        }
        assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, error?.code)
    }

    @Test
    fun `bozuk govde UPSTREAM_TIMEOUT olur`() = runTest {
        val (jwks, _) = provider(body = "bu json degil")
        val error = try {
            jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID)
            null
        } catch (cause: ApiException) {
            cause
        }
        assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, error?.code)
    }

    @Test
    fun `imza disi ve RSA disi anahtarlar elenir`() = runTest {
        val body = """{"keys":[
            {"kty":"EC","use":"sig","kid":"ec-anahtar","crv":"P-256","x":"AA","y":"BB"},
            {"kty":"RSA","use":"enc","kid":"sifreleme-anahtari","n":"AQAB","e":"AQAB"}
        ]}""".trimIndent()
        val (jwks, _) = provider(body = body)
        assertNull(jwks.keyFor("ec-anahtar"))
        assertNull(jwks.keyFor("sifreleme-anahtari"))
    }

    @Test
    fun `alg alani olmayan anahtar kabul edilir`() = runTest {
        // `alg` JWKS'te isteğe bağlıdır; yokluğu eleme sebebi olmamalı.
        val (jwks, _) = provider(body = GoogleIdTokenFixtures.jwksJson(publicKey, includeAlg = false))
        assertNotNull(jwks.keyFor(GoogleIdTokenFixtures.DEFAULT_KID))
    }
}
