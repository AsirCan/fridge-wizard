package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/**
 * [AuthNonceService] alan ayrımı doğrulaması (denetim bulgusu K6).
 *
 * Aynı `AUTH_TOKEN_SECRET` kullanılsa bile Google ile giriş nonce'ları
 * (`fw-nonce-v1`) ile Play Integrity nonce'ları (`fw-integrity-nonce-v1`)
 * birbirinin yerine geçememelidir.
 */
class AuthNonceServiceDomainTest {

    private val secret = "n".repeat(AccessTokenService.MIN_SECRET_LENGTH)
    private val now = Instant.parse("2026-11-17T12:00:00Z")

    private fun service(domain: String = AuthNonceService.DOMAIN) = AuthNonceService(
        authTokenSecret = secret,
        clock = { now },
        domain = domain,
    )

    private fun assertNonceRejected(block: suspend () -> Unit) = runTest {
        val error = try {
            block()
            null
        } catch (cause: ApiException) {
            cause
        }
        assertEquals(ApiErrorCode.GOOGLE_NONCE_INVALID.name, error?.code)
    }

    @Test
    fun `giris alani nonce u butunluk alaninda reddedilir`() {
        val signInService = service(AuthNonceService.DOMAIN)
        val integrityService = service(AuthNonceService.INTEGRITY_DOMAIN)

        val issued = signInService.issue()

        assertNonceRejected { integrityService.consume(issued.value) }
    }

    @Test
    fun `butunluk alani nonce u giris alaninda reddedilir`() {
        val signInService = service(AuthNonceService.DOMAIN)
        val integrityService = service(AuthNonceService.INTEGRITY_DOMAIN)

        val issued = integrityService.issue()

        assertNonceRejected { signInService.consume(issued.value) }
    }

    @Test
    fun `ayni alan icindeki nonce dogrulanir`() = runTest {
        val integrityService = service(AuthNonceService.INTEGRITY_DOMAIN)
        val issued = integrityService.issue()

        integrityService.consume(issued.value)
    }
}
