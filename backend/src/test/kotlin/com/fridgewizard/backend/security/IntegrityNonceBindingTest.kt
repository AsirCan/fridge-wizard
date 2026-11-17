package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.Base64

/**
 * Play Integrity belirtecinin sunucu nonce'una bağlanması (denetim bulgusu K6).
 *
 * Tek kullanımlık depo, alan ayrımı, geriye uyumluluk (`requireIntegrityNonce`)
 * ve karar yükünden `requestDetails.nonce` okunması ağ çağrısı olmadan
 * doğrulanır.
 */
class IntegrityNonceBindingTest {

    private val secret = "n".repeat(AccessTokenService.MIN_SECRET_LENGTH)
    private var now: Instant = Instant.parse("2026-11-17T12:00:00Z")

    private class InMemoryNonceStore : NonceSingleUseStore {
        private val used = mutableSetOf<String>()
        override suspend fun claim(key: String, ttl: Duration): Boolean = used.add(key)
    }

    private fun integrityNonceService(
        store: NonceSingleUseStore? = InMemoryNonceStore(),
    ) = AuthNonceService(
        authTokenSecret = secret,
        clock = { now },
        singleUseStore = store,
        domain = AuthNonceService.INTEGRITY_DOMAIN,
    )

    private fun tokenService() = AccessTokenService(secret, Duration.ofMinutes(15)) { now }

    private fun issuer(
        requestNonce: String?,
        integrityNonceService: AuthNonceService? = integrityNonceService(),
        requireIntegrityNonce: Boolean = false,
    ) = TokenIssuer(
        integrityVerifier = IntegrityVerifier {
            VerifiedDevice(deviceId = "cihaz", requestNonce = requestNonce)
        },
        accessTokenService = tokenService(),
        integrityNonceService = integrityNonceService,
        requireIntegrityNonce = requireIntegrityNonce,
    )

    private fun encodePlayNonce(serverNonce: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(serverNonce.toByteArray(Charsets.UTF_8))

    private suspend fun assertIntegrityRejected(block: suspend () -> Unit) {
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue("ApiException bekleniyordu, gelen: $error", error is ApiException)
        assertEquals(
            ApiErrorCode.INTEGRITY_VERIFICATION_FAILED.name,
            (error as ApiException).code,
        )
    }

    @Test
    fun `gecerli bagli nonce ile erisim belirteci uretilir`() = runTest {
        val nonceService = integrityNonceService()
        val issuedNonce = nonceService.issue().value

        val issuedToken = issuer(
            requestNonce = encodePlayNonce(issuedNonce),
            integrityNonceService = nonceService,
        ).issue("butunluk-belirteci")

        val identity = tokenService().verify(issuedToken.token)
        assertEquals("device:cihaz", identity.id)
    }

    @Test
    fun `ayni butunluk nonce u ikinci kez reddedilir`() = runTest {
        val nonceService = integrityNonceService()
        val encodedNonce = encodePlayNonce(nonceService.issue().value)
        val issuer = issuer(requestNonce = encodedNonce, integrityNonceService = nonceService)

        issuer.issue("butunluk-belirteci-1")
        assertIntegrityRejected { issuer.issue("butunluk-belirteci-2") }
    }

    /**
     * Eski istemci Play Integrity'ye **rastgele** bir nonce verir; o değer
     * sunucu nonce'u biçiminde değildir. Zorunluluk kapalıyken bu bir saldırı
     * değil eski sürümdür ve kabul edilmeli — ilk yazımda reddediliyordu ve bu,
     * yayındaki bütün istemcileri kilitlerdi.
     */
    @Test
    fun `eski istemcinin rastgele nonce u zorunluluk kapaliyken kabul edilir`() = runTest {
        val nonceService = integrityNonceService()
        val legacyRandom = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32) { it.toByte() })

        listOf("gecersiz!base64?", legacyRandom, encodePlayNonce("cop.nonce.degeri")).forEach { raw ->
            issuer(requestNonce = raw, integrityNonceService = nonceService).issue("butunluk-belirteci")
        }
    }

    @Test
    fun `bicimsiz nonce zorunluluk aciksa reddedilir`() = runTest {
        val nonceService = integrityNonceService()

        assertIntegrityRejected {
            issuer(requestNonce = "gecersiz!base64?", integrityNonceService = nonceService, requireIntegrityNonce = true)
                .issue("butunluk-belirteci")
        }
        assertIntegrityRejected {
            issuer(
                requestNonce = encodePlayNonce("cop.nonce.degeri"),
                integrityNonceService = nonceService,
                requireIntegrityNonce = true,
            ).issue("butunluk-belirteci")
        }
    }

    @Test
    fun `baska alana ait sunucu nonce u reddedilir`() = runTest {
        // Google giriş alanından üretilen nonce bütünlük takasında kabul edilmemeli.
        val signInNonceService = AuthNonceService(secret, clock = { now })
        val wrongDomainNonce = encodePlayNonce(signInNonceService.issue().value)
        val nonceService = integrityNonceService()

        assertIntegrityRejected {
            issuer(requestNonce = wrongDomainNonce, integrityNonceService = nonceService)
                .issue("butunluk-belirteci")
        }
    }

    @Test
    fun `suresi dolmus butunluk nonce u reddedilir`() = runTest {
        val nonceService = integrityNonceService()
        val encodedNonce = encodePlayNonce(nonceService.issue().value)
        now = now.plusSeconds(AuthNonceService.DEFAULT_TTL.seconds + 1)

        assertIntegrityRejected {
            issuer(requestNonce = encodedNonce, integrityNonceService = nonceService)
                .issue("butunluk-belirteci")
        }
    }

    @Test
    fun `nonce yokken zorunlu degilse eski istemci kabul edilir`() = runTest {
        val issuedToken = issuer(
            requestNonce = null,
            integrityNonceService = integrityNonceService(),
            requireIntegrityNonce = false,
        ).issue("butunluk-belirteci")

        assertEquals("device:cihaz", tokenService().verify(issuedToken.token).id)
    }

    @Test
    fun `nonce yokken zorunlu ise reddedilir`() = runTest {
        assertIntegrityRejected {
            issuer(
                requestNonce = null,
                integrityNonceService = integrityNonceService(),
                requireIntegrityNonce = true,
            ).issue("butunluk-belirteci")
        }
    }

    @Test
    fun `integrityNonceService null iken eski davranis korunur`() = runTest {
        val issuedToken = issuer(
            requestNonce = "cop-deger",
            integrityNonceService = null,
            requireIntegrityNonce = true,
        ).issue("butunluk-belirteci")

        assertEquals("device:cihaz", tokenService().verify(issuedToken.token).id)
    }

    @Test
    fun `play integrity karari requestDetails nonce alanini tasir`() = runTest {
        fun verdictJson(nonceField: String?): String {
            val nonceLine = nonceField?.let { ""","nonce":"$it"""" }.orEmpty()
            return """
                {
                  "tokenPayloadExternal": {
                    "requestDetails": {
                      "requestPackageName": "com.fridgewizard.app",
                      "timestampMillis": "${now.toEpochMilli()}"
                      $nonceLine
                    },
                    "appIntegrity": { "appRecognitionVerdict": "PLAY_RECOGNIZED" },
                    "deviceIntegrity": { "deviceRecognitionVerdict": ["MEETS_DEVICE_INTEGRITY"] }
                  }
                }
            """.trimIndent()
        }

        fun verifierFor(body: String): PlayIntegrityVerifier {
            val engine = MockEngine {
                respond(
                    content = body,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
            return PlayIntegrityVerifier(
                packageName = "com.fridgewizard.app",
                accessTokenProvider = { "erisim" },
                client = HttpClient(engine),
                clock = { now },
            )
        }

        val withNonce = verifierFor(verdictJson("abc123_nonce")).verify("butunluk-belirteci")
        assertEquals("abc123_nonce", withNonce.requestNonce)

        val withoutNonce = verifierFor(verdictJson(null)).verify("butunluk-belirteci")
        assertNull(withoutNonce.requestNonce)
    }

    @Test
    fun `permissive verifier requestNonce alanini null birakir`() = runTest {
        val device = PermissiveIntegrityVerifier().verify("butunluk-belirteci")
        assertNull(device.requestNonce)
    }
}
