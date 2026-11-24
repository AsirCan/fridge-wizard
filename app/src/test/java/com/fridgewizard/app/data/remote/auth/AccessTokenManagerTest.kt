package com.fridgewizard.app.data.remote.auth

import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

/**
 * Kısa ömürlü erişim belirtecinin edinilmesi ve yenilenmesi (issue #7).
 *
 * Bu sınıf hem Play Integrity hem BFF kotasını harcayan çağrıları yönetiyor;
 * gereksiz yenileme doğrudan para ve kota kaybı demek.
 */
class AccessTokenManagerTest {

    private var now = 1_000_000L
    private val integrityCalls = AtomicInteger()
    private val exchangeCalls = AtomicInteger()

    private fun manager(
        expiresInSeconds: Long = 900,
        integrityToken: suspend () -> String = { "butunluk-${integrityCalls.incrementAndGet()}" },
        exchange: suspend (AuthTokenRequestDto) -> AuthTokenResponseDto = { request ->
            AuthTokenResponseDto(
                accessToken = "erisim-${exchangeCalls.incrementAndGet()}-${request.integrityToken}",
                expiresInSeconds = expiresInSeconds,
            )
        },
    ) = AccessTokenManager(
        integrityTokenProvider = { integrityToken() },
        authApi = { request -> exchange(request) },
        clock = { now },
    )

    @Test
    fun `ilk cagri butunluk belirtecini erisim belirteciyle takas eder`() = runTest {
        val manager = manager()

        val token = manager.accessToken()

        assertEquals("erisim-1-butunluk-1", token)
        assertEquals(1, integrityCalls.get())
    }

    /** Geçerli belirteç varken yeniden takas yapmak kota israfıdır. */
    @Test
    fun `gecerli belirtec onbellekten doner`() = runTest {
        val manager = manager()

        val first = manager.accessToken()
        val second = manager.accessToken()

        assertEquals(first, second)
        assertEquals(1, exchangeCalls.get())
    }

    @Test
    fun `suresi dolan belirtec yenilenir`() = runTest {
        val manager = manager(expiresInSeconds = 900)
        val first = manager.accessToken()

        now += 901 * 1_000L

        val second = manager.accessToken()

        assertTrue("yeni belirteç alınmalıydı", first != second)
        assertEquals(2, exchangeCalls.get())
    }

    /**
     * Tam sınırda gönderilen istek sunucuya vardığında süresi dolmuş olabilir;
     * belirteç son 30 saniyede yenilenmiş sayılır.
     */
    @Test
    fun `sure dolmadan once guvenlik payiyla yenilenir`() = runTest {
        val manager = manager(expiresInSeconds = 900)
        manager.accessToken()

        // 880. saniye: teknik olarak geçerli ama pay içinde.
        now += 880 * 1_000L
        manager.accessToken()

        assertEquals("pay içinde yenilenmeliydi", 2, exchangeCalls.get())
    }

    /** Eşzamanlı istekler tek yenileme yapmalı; aksi halde kota boşa gider. */
    @Test
    fun `escamanli cagrilar tek takas yapar`() = runTest {
        val manager = manager()

        val results = (1..8).map { async { manager.accessToken() } }.map { it.await() }

        assertEquals("tüm çağrılar aynı belirteci almalı", 1, results.distinct().size)
        assertEquals(1, exchangeCalls.get())
    }

    /** 401 sonrası: elindeki belirteç bayatsa yenile. */
    @Test
    fun `refresh bayat belirteci yeniler`() = runTest {
        val manager = manager()
        val stale = manager.accessToken()

        val fresh = manager.refresh(stale)

        assertTrue("yeni belirteç farklı olmalı", fresh != stale)
        assertEquals(2, exchangeCalls.get())
    }

    /**
     * İki istek aynı anda 401 alırsa ikisi de yenilemeye kalkar. İkincisi
     * birincinin sonucunu kullanmalı, yeni bir takas yapmamalı.
     */
    @Test
    fun `baskasi zaten yenilediyse tekrar takas yapilmaz`() = runTest {
        val manager = manager()
        val stale = manager.accessToken()
        val fresh = manager.refresh(stale)

        // İkinci istek hâlâ eski belirteci taşıyor ama önbellek güncel.
        val second = manager.refresh(stale)

        assertEquals(fresh, second)
        assertEquals("ikinci yenileme takas yapmamalıydı", 2, exchangeCalls.get())
    }

    @Test
    fun `clear onbellegi bosaltir`() = runTest {
        val manager = manager()
        manager.accessToken()

        manager.clear()
        manager.accessToken()

        assertEquals(2, exchangeCalls.get())
    }

    /**
     * Bütünlük kanıtı alınamaması kimlik doğrulama hatası değildir; istisna
     * yutulmadan yükselir ve çağıran (interceptor) kendi kararını verir.
     */
    @Test
    fun `butunluk alinamazsa istisna yukselir`() = runTest {
        val manager = manager(integrityToken = { throw IntegrityUnavailableException("Play Services yok") })

        val error = runCatching { manager.accessToken() }.exceptionOrNull()

        assertTrue("IntegrityUnavailableException bekleniyordu, gelen: $error", error is IntegrityUnavailableException)
    }

    @Test
    fun `bos erisim belirteci reddedilir`() = runTest {
        val manager = manager(
            exchange = { AuthTokenResponseDto(accessToken = "", expiresInSeconds = 900) },
        )

        val error = runCatching { manager.accessToken() }.exceptionOrNull()

        assertTrue("IOException bekleniyordu, gelen: $error", error is IOException)
    }

    /** Takas başarısız olduysa önbellek kirlenmemeli. */
    @Test
    fun `basarisiz takas onbellegi bozmaz`() = runTest {
        var shouldFail = true
        val manager = manager(
            exchange = { request ->
                if (shouldFail) throw IOException("ağ hatası")
                AuthTokenResponseDto("erisim-ok", 900)
            },
        )

        runCatching { manager.accessToken() }
        shouldFail = false

        assertEquals("erisim-ok", manager.accessToken())
    }

    // --- Google ile giriş (issue #103) ---

    @Test
    fun `giris onbellegi hemen degistirir`() = runTest {
        // Kimlik değiştiği an eski belirteç düşmeli: 15 dakika daha cihaz bağlı
        // belirteçle konuşulsaydı kota yanlış kovaya yazılır ve sunucu
        // loglarında kimlik kesintili görünürdü.
        var googleToken: String? = null
        val manager = manager(
            exchange = { request ->
                googleToken = request.googleIdToken
                AuthTokenResponseDto(
                    accessToken = if (request.googleIdToken == null) "cihaz-belirteci" else "hesap-belirteci",
                    expiresInSeconds = 900,
                )
            },
        )
        assertEquals("cihaz-belirteci", manager.accessToken())

        manager.signIn("id-token", "nonce-1")

        assertEquals("hesap-belirteci", manager.accessToken())
        assertEquals("id-token", googleToken)
    }

    @Test
    fun `giris nonce'u takasa gecirir`() = runTest {
        var sentNonce: String? = null
        val manager = manager(
            exchange = { request ->
                sentNonce = request.nonce
                AuthTokenResponseDto("hesap-belirteci", 900)
            },
        )

        manager.signIn("id-token", "nonce-1")

        assertEquals("nonce-1", sentNonce)
    }

    @Test
    fun `giris bos belirtec dondurulurse reddedilir`() = runTest {
        val manager = manager(exchange = { AuthTokenResponseDto("", 900) })

        assertTrue(runCatching { manager.signIn("id-token", "nonce-1") }.isFailure)
    }

    @Test
    fun `cikistan sonra takas hesapsiz yapilir`() = runTest {
        var lastGoogleToken: String? = "baslangic"
        val manager = manager(
            exchange = { request ->
                lastGoogleToken = request.googleIdToken
                AuthTokenResponseDto("belirtec", 900)
            },
        )
        manager.signIn("id-token", "nonce-1")
        assertEquals("id-token", lastGoogleToken)

        manager.clear()
        manager.accessToken()

        assertNull("çıkıştan sonra hesap bilgisi taşınmamalı", lastGoogleToken)
    }

    // --- Zorunlu güncelleme kapısı (issue #237) ---

    @Test
    fun `integrity-nonce 426 yutulmaz ve Play Integrity saglayicisi cagrilmaz`() = runTest {
        val manager = AccessTokenManager(
            integrityTokenProvider = {
                integrityCalls.incrementAndGet()
                "butunluk"
            },
            authApi = {
                exchangeCalls.incrementAndGet()
                AuthTokenResponseDto("erisim", 900)
            },
            clock = { now },
            integrityNonceApi = IntegrityNonceApi {
                throw HttpException(
                    Response.error<AuthNonceResponseDto>(
                        426,
                        """{"error":{"code":"UPGRADE_REQUIRED","message":"Update app"}}"""
                            .toResponseBody("application/json".toMediaType()),
                    ),
                )
            },
        )

        val failure = runCatching { manager.accessToken() }.exceptionOrNull()

        assertTrue("HttpException(426) bekleniyordu, gelen: $failure", failure is HttpException)
        assertEquals(426, (failure as HttpException).code())
        assertEquals("426'da Play Integrity kotası yakılmamalı", 0, integrityCalls.get())
        assertEquals("426'da /auth/token çağrılmamalı", 0, exchangeCalls.get())
    }

    @Test
    fun `integrity-nonce 404 eski sunucu uyumu icin yutulmaya devam eder`() = runTest {
        var receivedNonce: String? = "dolu"
        val manager = AccessTokenManager(
            integrityTokenProvider = { nonce ->
                receivedNonce = nonce
                "butunluk-${integrityCalls.incrementAndGet()}"
            },
            authApi = {
                AuthTokenResponseDto("erisim-${exchangeCalls.incrementAndGet()}", 900)
            },
            clock = { now },
            integrityNonceApi = IntegrityNonceApi {
                throw HttpException(
                    Response.error<AuthNonceResponseDto>(
                        404,
                        """{"error":{"code":"NOT_FOUND","message":"not found"}}"""
                            .toResponseBody("application/json".toMediaType()),
                    ),
                )
            },
        )

        val token = manager.accessToken()

        assertEquals("erisim-1", token)
        assertNull("404'te nonce'suz devam edilmeli", receivedNonce)
        assertEquals(1, integrityCalls.get())
    }
}
