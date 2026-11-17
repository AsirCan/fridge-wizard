package com.fridgewizard.app.data.remote.auth

import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AccessTokenManager]'ın bütünlük belirtecini sunucu nonce'una bağlama
 * davranışı ve eski sunuculara geriye uyumlu geri düşüşü (denetim bulgusu K6).
 */
class AccessTokenManagerNonceTest {

    @Test
    fun `integrityNonceApi den alinan nonce integrityToken cagrisina iletilir`() = runTest {
        var capturedNonce: String? = "henuz-cagrilmadi"
        val manager = AccessTokenManager(
            integrityTokenProvider = IntegrityTokenProvider { nonce ->
                capturedNonce = nonce
                "butunluk-$nonce"
            },
            authApi = AuthApi { request ->
                AuthTokenResponseDto(accessToken = "erisim-${request.integrityToken}", expiresInSeconds = 900)
            },
            clock = { 1_000_000L },
            integrityNonceApi = IntegrityNonceApi {
                AuthNonceResponseDto(nonce = "sunucu-nonce-1", expiresInSeconds = 120)
            },
        )

        val token = manager.accessToken()

        assertEquals("sunucu-nonce-1", capturedNonce)
        assertEquals("erisim-butunluk-sunucu-nonce-1", token)
    }

    @Test
    fun `integrityNonceApi IOException firlatirsa null ile devam edilir ve belirtec alinir`() = runTest {
        var calls = 0
        var capturedNonce: String? = "baslangic"
        val manager = AccessTokenManager(
            integrityTokenProvider = IntegrityTokenProvider { nonce ->
                calls++
                capturedNonce = nonce
                "butunluk-fallback"
            },
            authApi = AuthApi { request ->
                AuthTokenResponseDto(accessToken = "erisim-${request.integrityToken}", expiresInSeconds = 900)
            },
            clock = { 1_000_000L },
            integrityNonceApi = IntegrityNonceApi { throw IOException("ag hatasi") },
        )

        val token = manager.accessToken()

        assertEquals(1, calls)
        assertNull(capturedNonce)
        assertEquals("erisim-butunluk-fallback", token)
    }

    @Test
    fun `integrityNonceApi baska hata firlatirsa null ile devam edilir ve belirtec alinir`() = runTest {
        var calls = 0
        var capturedNonce: String? = "baslangic"
        val manager = AccessTokenManager(
            integrityTokenProvider = IntegrityTokenProvider { nonce ->
                calls++
                capturedNonce = nonce
                "butunluk-404"
            },
            authApi = AuthApi { request ->
                AuthTokenResponseDto(accessToken = "erisim-${request.integrityToken}", expiresInSeconds = 900)
            },
            clock = { 1_000_000L },
            // Eski sunucularda uç nokta 404 döndüğünde gelen istisna gibi.
            integrityNonceApi = IntegrityNonceApi { throw IllegalStateException("HTTP 404") },
        )

        val token = manager.accessToken()

        assertEquals(1, calls)
        assertNull(capturedNonce)
        assertEquals("erisim-butunluk-404", token)
    }

    @Test
    fun `integrityNonceApi zaman asimina ugrarsa null ile devam edilir`() = runTest {
        var calls = 0
        var capturedNonce: String? = "baslangic"
        val manager = AccessTokenManager(
            integrityTokenProvider = IntegrityTokenProvider { nonce ->
                calls++
                capturedNonce = nonce
                "butunluk-timeout-sonrasi"
            },
            authApi = AuthApi { request ->
                AuthTokenResponseDto(accessToken = "erisim-${request.integrityToken}", expiresInSeconds = 900)
            },
            clock = { 1_000_000L },
            integrityTimeoutMillis = 100L,
            integrityNonceApi = IntegrityNonceApi {
                delay(5_000L)
                AuthNonceResponseDto(nonce = "gec-gelen", expiresInSeconds = 120)
            },
        )

        val token = manager.accessToken()

        assertEquals(1, calls)
        assertNull(capturedNonce)
        assertEquals("erisim-butunluk-timeout-sonrasi", token)
    }

    @Test
    fun `integrityNonceApi iptal edilirse CancellationException yukari tasinir`() = runTest {
        var integrityCalls = 0
        val manager = AccessTokenManager(
            integrityTokenProvider = IntegrityTokenProvider { _ ->
                integrityCalls++
                "butunluk"
            },
            authApi = AuthApi { AuthTokenResponseDto(accessToken = "erisim", expiresInSeconds = 900) },
            clock = { 1_000_000L },
            integrityNonceApi = IntegrityNonceApi { throw CancellationException("iptal") },
        )

        val error = runCatching { manager.accessToken() }.exceptionOrNull()

        assertTrue("CancellationException bekleniyordu, gelen: $error", error is CancellationException)
        assertEquals("İptalde Play Integrity çağrılmamalıydı", 0, integrityCalls)
    }

    @Test
    fun `integrityNonceApi yokken integrityToken null ile cagrilir`() = runTest {
        var calls = 0
        var capturedNonce: String? = "baslangic"
        val manager = AccessTokenManager(
            integrityTokenProvider = IntegrityTokenProvider { nonce ->
                calls++
                capturedNonce = nonce
                "butunluk"
            },
            authApi = AuthApi { AuthTokenResponseDto(accessToken = "erisim", expiresInSeconds = 900) },
            clock = { 1_000_000L },
            integrityNonceApi = null,
        )

        val token = manager.accessToken()

        assertEquals(1, calls)
        assertNull(capturedNonce)
        assertEquals("erisim", token)
    }

    @Test
    fun `signIn akisi da sunucu nonce unu integrityToken cagrisina iletir`() = runTest {
        var capturedIntegrityNonce: String? = null
        var sentExchangeRequest: AuthTokenRequestDto? = null
        val manager = AccessTokenManager(
            integrityTokenProvider = IntegrityTokenProvider { nonce ->
                capturedIntegrityNonce = nonce
                "butunluk-$nonce"
            },
            authApi = AuthApi { request ->
                sentExchangeRequest = request
                AuthTokenResponseDto(accessToken = "hesap-belirteci", expiresInSeconds = 900)
            },
            clock = { 1_000_000L },
            integrityNonceApi = IntegrityNonceApi {
                AuthNonceResponseDto(nonce = "butunluk-nonce-signIn", expiresInSeconds = 120)
            },
        )

        manager.signIn(idToken = "google-id-token", nonce = "google-giris-nonce")

        assertEquals("butunluk-nonce-signIn", capturedIntegrityNonce)
        assertEquals("butunluk-butunluk-nonce-signIn", sentExchangeRequest?.integrityToken)
        assertEquals("google-id-token", sentExchangeRequest?.googleIdToken)
        assertEquals("google-giris-nonce", sentExchangeRequest?.nonce)
    }

    @Test
    fun `refresh akisi da guncel sunucu nonce unu integrityToken cagrisina iletir`() = runTest {
        var nextServerNonce = "nonce-1"
        val seenNonces = mutableListOf<String?>()
        var counter = 0
        val manager = AccessTokenManager(
            integrityTokenProvider = IntegrityTokenProvider { nonce ->
                seenNonces += nonce
                "butunluk-$nonce"
            },
            authApi = AuthApi {
                AuthTokenResponseDto(accessToken = "erisim-${++counter}", expiresInSeconds = 900)
            },
            clock = { 1_000_000L },
            integrityNonceApi = IntegrityNonceApi {
                AuthNonceResponseDto(nonce = nextServerNonce, expiresInSeconds = 120)
            },
        )

        val first = manager.accessToken()
        nextServerNonce = "nonce-2"
        val refreshed = manager.refresh(first)

        assertEquals("erisim-1", first)
        assertEquals("erisim-2", refreshed)
        assertEquals(listOf("nonce-1", "nonce-2"), seenNonces)
    }
}
