package com.fridgewizard.app.data.remote.auth

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.data.remote.toAppError
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

/**
 * `Authorization` başlığının eklenmesi ve 401'de yenileme davranışı
 * (issue #7). Gerçek HTTP üzerinden koşulur: interceptor ve authenticator
 * zincirinin OkHttp ile etkileşimi taklit edilerek doğrulanamaz.
 */
class AuthInterceptorsTest {

    private lateinit var server: MockWebServer
    private val exchangeCalls = AtomicInteger()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun tokenManager(
        integrityToken: suspend () -> String = { "butunluk" },
    ) = AccessTokenManager(
        integrityTokenProvider = { integrityToken() },
        authApi = { AuthTokenResponseDto("erisim-${exchangeCalls.incrementAndGet()}", 900) },
        clock = { 0L },
    )

    private fun client(manager: AccessTokenManager): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(AuthHeaderInterceptor(manager))
        .authenticator(AccessTokenAuthenticator(manager))
        .build()

    private fun get(client: OkHttpClient, path: String = "/api/v1/recipes/generate") =
        client.newCall(Request.Builder().url(server.url(path)).build()).execute()

    @Test
    fun `korumali isteğe bearer basligi eklenir`() {
        server.enqueue(MockResponse(code = 200, body = "{}"))
        val client = client(tokenManager())

        get(client).use { assertEquals(200, it.code) }

        assertEquals("Bearer erisim-1", server.takeRequest().headers["Authorization"])
    }

    /**
     * Belirteç takas çağrısının kendisine başlık eklenmemeli; eklenirse
     * belirteç almak için belirteç gerekir ve akış kendini kilitler.
     */
    @Test
    fun `belirtec takas uc noktasina baslik eklenmez`() {
        server.enqueue(MockResponse(code = 200, body = "{}"))
        val client = client(tokenManager())

        get(client, "/api/v1/auth/token").use { assertEquals(200, it.code) }

        assertNull(server.takeRequest().headers["Authorization"])
    }

    /** 401 → belirteci yenile → isteği tekrarla. */
    @Test
    fun `401 sonrasi belirtec yenilenir ve istek tekrarlanir`() {
        server.enqueue(MockResponse(code = 401, body = """{"error":{"code":"EXPIRED_AUTH_TOKEN","message":"x"}}"""))
        server.enqueue(MockResponse(code = 200, body = "{}"))
        val client = client(tokenManager())

        get(client).use { assertEquals(200, it.code) }

        assertEquals("Bearer erisim-1", server.takeRequest().headers["Authorization"])
        assertEquals("Bearer erisim-2", server.takeRequest().headers["Authorization"])
        assertEquals("iki takas yapılmalıydı", 2, exchangeCalls.get())
    }

    /**
     * Yenilenmiş belirteç de reddediliyorsa sorun belirteçte değildir
     * (yanlış imza, bütünlük reddi, saat kayması). Tekrar denemek yalnız
     * kota harcar; tek yenilemeyle sınırlı.
     */
    @Test
    fun `israrli 401 sonsuz donguye girmez`() {
        repeat(5) {
            server.enqueue(MockResponse(code = 401, body = """{"error":{"code":"INVALID_AUTH_TOKEN","message":"x"}}"""))
        }
        val client = client(tokenManager())

        get(client).use { assertEquals(401, it.code) }

        assertTrue("en fazla iki istek gitmeliydi", server.requestCount <= 2)
    }

    /**
     * Bütünlük kanıtı alınamazsa istek **başlıksız** gider ve sunucu 401
     * döner. İsteği hiç göndermemek kullanıcıya "ağ hatası" gibi görünür ve
     * gerçek sebebi gizlerdi.
     */
    @Test
    fun `butunluk alinamazsa istek basliksiz gider`() {
        server.enqueue(MockResponse(code = 401, body = """{"error":{"code":"MISSING_AUTH_TOKEN","message":"x"}}"""))
        val client = client(
            tokenManager(integrityToken = { throw IntegrityUnavailableException("Play Services yok") }),
        )

        get(client).use { assertEquals(401, it.code) }

        assertNull(server.takeRequest().headers["Authorization"])
    }

    /** Başarılı istekte yenileme tetiklenmemeli. */
    @Test
    fun `200 yanitinda yenileme yapilmaz`() {
        server.enqueue(MockResponse(code = 200, body = "{}"))
        val client = client(tokenManager())

        get(client).use { assertEquals(200, it.code) }

        assertEquals(1, exchangeCalls.get())
        assertEquals(1, server.requestCount)
    }

    /** 403 kimlik doğrulama hatası değil yetki hatasıdır; yenileme çözmez. */
    @Test
    fun `403 yenileme tetiklemez`() {
        server.enqueue(MockResponse(code = 403, body = """{"error":{"code":"INTEGRITY_VERIFICATION_FAILED","message":"x"}}"""))
        val client = client(tokenManager())

        get(client).use { assertEquals(403, it.code) }

        assertEquals(1, exchangeCalls.get())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `auth token 426 yaniti Unknown degil UpdateRequired olur`() {
        val manager = AccessTokenManager(
            integrityTokenProvider = { "butunluk" },
            authApi = {
                throw HttpException(
                    Response.error<AuthTokenResponseDto>(
                        426,
                        """{"error":{"code":"UPGRADE_REQUIRED","message":"Update required"}}"""
                            .toResponseBody("application/json".toMediaType()),
                    ),
                )
            },
            clock = { 0L },
        )
        val client = client(manager)

        val failure = runCatching { get(client) }.exceptionOrNull()

        assertTrue("TokenExchangeException bekleniyordu, gelen: $failure", failure is TokenExchangeException)
        val exchange = failure as TokenExchangeException
        assertEquals(426, exchange.httpStatus)
        assertEquals("UPGRADE_REQUIRED", exchange.errorCode)
        assertEquals(AppError.UpdateRequired, (exchange as IOException).toAppError())
        assertEquals("asıl istek sunucuya hiç gitmemeli", 0, server.requestCount)
    }

    @Test
    fun `integrity-nonce 426 yaniti UpdateRequired olur ve Play Integrity cagrilmaz`() {
        val integrityCalls = AtomicInteger()
        val manager = AccessTokenManager(
            integrityTokenProvider = {
                integrityCalls.incrementAndGet()
                "butunluk"
            },
            authApi = { AuthTokenResponseDto("erisim", 900) },
            clock = { 0L },
            integrityNonceApi = IntegrityNonceApi {
                throw HttpException(
                    Response.error<AuthNonceResponseDto>(
                        426,
                        """{"error":{"code":"UPGRADE_REQUIRED","message":"Update required"}}"""
                            .toResponseBody("application/json".toMediaType()),
                    ),
                )
            },
        )
        val client = client(manager)

        val failure = runCatching { get(client) }.exceptionOrNull()

        assertTrue("TokenExchangeException bekleniyordu, gelen: $failure", failure is TokenExchangeException)
        assertEquals(AppError.UpdateRequired, (failure as IOException).toAppError())
        assertEquals("Play Integrity çağrılmamalıydı", 0, integrityCalls.get())
        assertEquals("asıl istek sunucuya hiç gitmemeli", 0, server.requestCount)
    }
}
