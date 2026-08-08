package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Paylaşılan anahtar doğrulaması (ADR-0006 Karar 4). Eksik anahtar 401,
 * yanlış anahtar 403 üretir; ayrım istemcinin hata eşlemesinin parçasıdır.
 */
class SharedKeyAuthenticatorTest {

    private val authenticator = SharedKeyAuthenticator("dogru-anahtar")

    private fun codeOf(apiKey: String?): String {
        val error = runCatching { authenticator.authenticate(AuthCredentials(apiKey = apiKey)) }.exceptionOrNull()
        assertTrue("anahtar '$apiKey' reddedilmeliydi, gelen: $error", error is ApiException)
        return (error as ApiException).code
    }

    @Test
    fun `dogru anahtar cagiran kimligi doner`() {
        assertEquals(ClientIdentity("shared-key"), authenticator.authenticate(AuthCredentials(apiKey = "dogru-anahtar")))
    }

    @Test
    fun `eksik anahtar MISSING_API_KEY doner`() {
        assertEquals(ApiErrorCode.MISSING_API_KEY.name, codeOf(null))
        assertEquals(ApiErrorCode.MISSING_API_KEY.name, codeOf(""))
    }

    @Test
    fun `yanlis anahtar INVALID_API_KEY doner`() {
        assertEquals(ApiErrorCode.INVALID_API_KEY.name, codeOf("yanlis-anahtar"))
        // Önek eşleşmesi yeterli değildir; karşılaştırma tam eşitlik arar.
        assertEquals(ApiErrorCode.INVALID_API_KEY.name, codeOf("dogru-anahtar-uzatilmis"))
        assertEquals(ApiErrorCode.INVALID_API_KEY.name, codeOf("dogru"))
        assertEquals(ApiErrorCode.INVALID_API_KEY.name, codeOf(" dogru-anahtar"))
    }

    @Test
    fun `bos beklenen anahtarla kurulum reddedilir`() {
        listOf("", "   ").forEach { key ->
            val error = runCatching { SharedKeyAuthenticator(key) }.exceptionOrNull()
            assertTrue("boş anahtarla kurulum engellenmeli, gelen: $error", error is IllegalArgumentException)
        }
    }

    @Test
    fun `cok baytli anahtar dogru karsilastirilir`() {
        val unicodeAuthenticator = SharedKeyAuthenticator("çilekli-anahtar")

        assertEquals(ClientIdentity("shared-key"), unicodeAuthenticator.authenticate(AuthCredentials(apiKey = "çilekli-anahtar")))
        val error = runCatching { unicodeAuthenticator.authenticate(AuthCredentials(apiKey = "cilekli-anahtar")) }.exceptionOrNull()
        assertEquals(ApiErrorCode.INVALID_API_KEY.name, (error as ApiException).code)
    }
}
