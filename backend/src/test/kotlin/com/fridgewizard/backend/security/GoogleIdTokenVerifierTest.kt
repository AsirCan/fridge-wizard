package com.fridgewizard.backend.security

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Instant

/**
 * Google ID token doğrulaması (issue #103, ADR-0021).
 *
 * Her senaryo gerçek bir RS256 imzası üzerinden koşar; "geçersiz" durumlar
 * gerçekten geçersiz token'larla üretilir, taklit edilmiş bir red değildir.
 */
class GoogleIdTokenVerifierTest {

    private val now: Instant = Instant.parse("2026-09-04T12:00:00Z")
    private val nonce = "test-nonce"

    private val keyPair = GoogleIdTokenFixtures.generateKeyPair()
    private val publicKey = keyPair.public as RSAPublicKey
    private val privateKey = keyPair.private as RSAPrivateKey

    private fun verifier(
        jwksBody: String = GoogleIdTokenFixtures.jwksJson(publicKey),
        audience: String = GoogleIdTokenFixtures.WEB_CLIENT_ID,
    ): GoogleIdTokenVerifier {
        val engine = MockEngine {
            respond(
                content = jwksBody,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        return GoogleIdTokenVerifier(
            expectedAudience = audience,
            jwks = GoogleJwksProvider(client = HttpClient(engine), clock = { now }),
            clock = { now },
        )
    }

    private fun token(
        subject: String? = GoogleIdTokenFixtures.DEFAULT_SUBJECT,
        audience: String? = GoogleIdTokenFixtures.WEB_CLIENT_ID,
        issuer: String? = "https://accounts.google.com",
        tokenNonce: String? = nonce,
        algorithm: String = "RS256",
        kid: String = GoogleIdTokenFixtures.DEFAULT_KID,
        issuedAt: Instant = now.minusSeconds(60),
        expiresAt: Instant = now.plusSeconds(3600),
        signWith: RSAPrivateKey = privateKey,
    ): String = GoogleIdTokenFixtures.idToken(
        privateKey = privateKey,
        kid = kid,
        algorithm = algorithm,
        subject = subject,
        audience = audience,
        issuer = issuer,
        nonce = tokenNonce,
        issuedAt = issuedAt,
        expiresAt = expiresAt,
        signWith = signWith,
    )

    private fun assertRejected(expected: ApiErrorCode, block: suspend () -> Unit) = runTest {
        val error = try {
            block()
            null
        } catch (cause: ApiException) {
            cause
        }
        assertEquals("Beklenen hata kodu alınmadı", expected.name, error?.code)
    }

    @Test
    fun `gecerli token ve dogru nonce hesabi doner`() = runTest {
        val account = verifier().verify(token(), nonce)
        assertEquals(GoogleIdTokenFixtures.DEFAULT_SUBJECT, account.subject)
    }

    @Test
    fun `baska anahtarla imzalanmis token reddedilir`() {
        val other = GoogleIdTokenFixtures.generateKeyPair().private as RSAPrivateKey
        assertRejected(ApiErrorCode.GOOGLE_ID_TOKEN_INVALID) {
            verifier().verify(token(signWith = other), nonce)
        }
    }

    @Test
    fun `suresi gecmis token reddedilir`() {
        assertRejected(ApiErrorCode.GOOGLE_ID_TOKEN_INVALID) {
            verifier().verify(
                token(issuedAt = now.minusSeconds(7200), expiresAt = now.minusSeconds(3600)),
                nonce,
            )
        }
    }

    @Test
    fun `sapma payi icindeki suresi dolmus token kabul edilir`() = runTest {
        // 2 dakikalık skew: sunucu saati birkaç saniye ileriyse gerçek
        // kullanıcılar reddedilmemeli.
        val account = verifier().verify(
            token(expiresAt = now.minusSeconds(30)),
            nonce,
        )
        assertEquals(GoogleIdTokenFixtures.DEFAULT_SUBJECT, account.subject)
    }

    @Test
    fun `gelecekte uretilmis token reddedilir`() {
        assertRejected(ApiErrorCode.GOOGLE_ID_TOKEN_INVALID) {
            verifier().verify(
                token(issuedAt = now.plusSeconds(600), expiresAt = now.plusSeconds(4200)),
                nonce,
            )
        }
    }

    @Test
    fun `baska bir uygulamaya verilmis token reddedilir`() {
        // Bu doğrulamanın en kritik adımı: `aud` kontrol edilmezse herhangi bir
        // Google uygulamasının token'ı bu serviste geçerli olurdu.
        assertRejected(ApiErrorCode.GOOGLE_ID_TOKEN_INVALID) {
            verifier().verify(token(audience = "baska-uygulama.apps.googleusercontent.com"), nonce)
        }
    }

    @Test
    fun `yanlis issuer reddedilir`() {
        assertRejected(ApiErrorCode.GOOGLE_ID_TOKEN_INVALID) {
            verifier().verify(token(issuer = "https://accounts.example.com"), nonce)
        }
    }

    @Test
    fun `iki gecerli issuer bicimi de kabul edilir`() = runTest {
        val withScheme = verifier().verify(token(issuer = "https://accounts.google.com"), nonce)
        val withoutScheme = verifier().verify(token(issuer = "accounts.google.com"), nonce)
        assertEquals(GoogleIdTokenFixtures.DEFAULT_SUBJECT, withScheme.subject)
        assertEquals(GoogleIdTokenFixtures.DEFAULT_SUBJECT, withoutScheme.subject)
    }

    @Test
    fun `nonce uyusmazligi ayri kodla reddedilir`() {
        assertRejected(ApiErrorCode.GOOGLE_NONCE_INVALID) {
            verifier().verify(token(tokenNonce = "baska-nonce"), nonce)
        }
    }

    @Test
    fun `nonce icermeyen token reddedilir`() {
        assertRejected(ApiErrorCode.GOOGLE_NONCE_INVALID) {
            verifier().verify(token(tokenNonce = null), nonce)
        }
    }

    @Test
    fun `alg none reddedilir`() {
        // İmzasız token; beyaz liste olmasaydı yük olduğu gibi kabul edilirdi.
        assertRejected(ApiErrorCode.GOOGLE_ID_TOKEN_INVALID) {
            verifier().verify(
                GoogleIdTokenFixtures.unsignedToken(now.minusSeconds(60), now.plusSeconds(3600)),
                nonce,
            )
        }
    }

    @Test
    fun `alg HS256 reddedilir`() {
        // Algoritma karıştırma: açık anahtarı HMAC sırrı sanma saldırısı.
        assertRejected(ApiErrorCode.GOOGLE_ID_TOKEN_INVALID) {
            verifier().verify(token(algorithm = "HS256"), nonce)
        }
    }

    @Test
    fun `sub icermeyen token reddedilir`() {
        assertRejected(ApiErrorCode.GOOGLE_ID_TOKEN_INVALID) {
            verifier().verify(token(subject = null), nonce)
        }
    }

    @Test
    fun `bicimsiz token reddedilir`() {
        assertRejected(ApiErrorCode.GOOGLE_ID_TOKEN_INVALID) {
            verifier().verify("bu.bir.jwt.degil.5.parca", nonce)
        }
    }

    @Test
    fun `bilinmeyen kid reddedilir`() {
        assertRejected(ApiErrorCode.GOOGLE_ID_TOKEN_INVALID) {
            verifier().verify(token(kid = "bilinmeyen-kid"), nonce)
        }
    }

    @Test
    fun `bos audience ile kurulamaz`() {
        // Yanlış yapılandırılmış bir servis sessizce her token'ı kabul etmemeli.
        assertThrows(IllegalArgumentException::class.java) {
            GoogleIdTokenVerifier(
                expectedAudience = "",
                jwks = GoogleJwksProvider(client = HttpClient(MockEngine { respond("{}") })),
            )
        }
    }
}
