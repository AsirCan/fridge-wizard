package com.fridgewizard.app.data.remote.auth

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.data.remote.toAppError
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers.Companion.headersOf
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException

/**
 * Belirteç takası **sunucu tarafında** başarısız olduğunda uygulamanın
 * çökmemesi (denetim bulgusu K1, 17 Kas 2026).
 *
 * ## Bu testler neden `enqueue` kullanıyor
 *
 * Kusur yalnız eşzamansız yolda görünür ve üretimdeki yol odur (Retrofit'in
 * `suspend` fonksiyonları `enqueue` çağırır). `execute()` ile yazılmış bir test
 * istisnayı çağıran iş parçacığına verir; orada bir `try/catch` ya da
 * `assertThrows` onu yutar ve test yeşil kalır. `enqueue`'da ise OkHttp
 * `IOException` olmayan istisnayı `onFailure`'dan **sonra yeniden fırlatır** ve
 * istisna dispatcher iş parçacığından kaçar — Android'de bu, sürecin ölmesidir.
 *
 * ## Yakalanmamış istisna nasıl ölçülüyor
 *
 * JVM'de kaçan bir iş parçacığı istisnası testi **düşürmez**; yalnız stderr'e
 * yazılır. Mevcut testlerin bu kusuru görmemesinin sebebi tam olarak buydu.
 * Bu sınıf varsayılan işleyiciyi geçici olarak değiştirip kaçanları topluyor
 * ve dispatcher iş parçacıkları bittikten **sonra** bakıyor: `onFailure`
 * yeniden fırlatmadan önce çağrıldığı için mandalın açılması yetmez.
 */
class AuthInterceptorsFailureTest {

    private lateinit var server: MockWebServer
    private val escaped = CopyOnWriteArrayList<Throwable>()
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> escaped += throwable }
    }

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        server.close()
    }

    private fun httpFailure(code: Int, retryAfter: String? = null): HttpException {
        val raw = Response.Builder()
            .request(Request.Builder().url("http://localhost/api/v1/auth/token").build())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(code)
            .message("hata")
            .headers(if (retryAfter == null) headersOf() else headersOf("Retry-After", retryAfter))
            .build()
        return HttpException(
            retrofit2.Response.error<Any>(
                """{"error":{"code":"X","message":"x"}}""".toResponseBody(),
                raw,
            ),
        )
    }

    private fun client(manager: AccessTokenManager): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(AuthHeaderInterceptor(manager))
        .authenticator(AccessTokenAuthenticator(manager))
        .build()

    private fun manager(exchange: suspend (AuthTokenRequestDto) -> AuthTokenResponseDto) =
        AccessTokenManager(
            integrityTokenProvider = { "butunluk" },
            authApi = { request -> exchange(request) },
            clock = { 0L },
        )

    /**
     * Üretimdeki yolun aynısı: `enqueue` + dispatcher iş parçacığı.
     *
     * Dönen değer `onFailure`'a verilen istisnadır; çağrı başarılı olursa test
     * düşer. Dönmeden önce dispatcher'ın iş parçacıkları bitirilir ki yeniden
     * fırlatılan bir istisna [escaped] listesine düşmüş olsun.
     */
    private fun enqueueExpectingFailure(client: OkHttpClient): IOException {
        val failure = AtomicReference<IOException>()
        val done = CountDownLatch(1)
        client.newCall(Request.Builder().url(server.url("/api/v1/recipes/generate")).build())
            .enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    failure.set(e)
                    done.countDown()
                }

                override fun onResponse(call: Call, response: Response) {
                    response.close()
                    done.countDown()
                }
            })
        assertTrue("çağrı 10 sn içinde bitmeliydi", done.await(10, TimeUnit.SECONDS))

        client.dispatcher.executorService.shutdown()
        assertTrue(
            "dispatcher iş parçacıkları bitmeliydi",
            client.dispatcher.executorService.awaitTermination(10, TimeUnit.SECONDS),
        )
        return failure.get() ?: run {
            fail("çağrı başarısız olmalıydı")
            error("ulaşılmaz")
        }
    }

    private fun assertNothingEscaped() {
        assertTrue(
            "dispatcher iş parçacığından istisna kaçtı (Android'de süreç ölürdü): $escaped",
            escaped.isEmpty(),
        )
    }

    /** Bütünlük reddi: root'lu cihaz, emülatör, Play'in tanımadığı sürüm. */
    @Test
    fun `takas 403 donerse cagri IOException ile biter ve istisna kacmaz`() {
        val client = client(manager { throw httpFailure(403) })

        val failure = enqueueExpectingFailure(client)

        assertNothingEscaped()
        assertTrue("TokenExchangeException bekleniyordu: $failure", failure is TokenExchangeException)
        assertEquals(403, (failure as TokenExchangeException).httpStatus)
        assertEquals(AppError.Unauthorized, failure.toAppError())
        // Takas reddedildiyse asıl isteği başlıksız göndermek boşa bir istektir.
        assertEquals(0, server.requestCount)
    }

    /**
     * 429 kullanıcıya "ağ hatası" diye değil, bekleme süresiyle gösterilmeli:
     * belirteç takası da kotadan düşüyor ve dolması olağan bir durum.
     */
    @Test
    fun `takas 429 donerse bekleme suresi tasinir`() {
        val client = client(manager { throw httpFailure(429, retryAfter = "7") })

        val failure = enqueueExpectingFailure(client)

        assertNothingEscaped()
        assertEquals(AppError.RateLimited(7), failure.toAppError())
    }

    @Test
    fun `takas 5xx donerse sunucu hatasi olarak eslenir`() {
        val client = client(manager { throw httpFailure(503) })

        val failure = enqueueExpectingFailure(client)

        assertNothingEscaped()
        assertEquals(503, (failure as TokenExchangeException).httpStatus)
        assertEquals(AppError.Unknown(), failure.toAppError())
    }

    /**
     * Gövde JSON değilse (ör. araya giren bir ağ geçidinin HTML sayfası)
     * `SerializationException` yükselir; o da `RuntimeException`'dır.
     */
    @Test
    fun `takas yaniti cozumlenemezse gecersiz yanit olarak eslenir`() {
        val client = client(manager { throw SerializationException("beklenmeyen gövde") })

        val failure = enqueueExpectingFailure(client)

        assertNothingEscaped()
        assertNull((failure as TokenExchangeException).httpStatus)
        assertEquals(AppError.InvalidResponse, failure.toAppError())
    }

    /**
     * Aynı sınır authenticator'da da var: ilk takas başarılı, sunucu 401 dedi,
     * **yenileme** takası reddedildi.
     */
    @Test
    fun `401 sonrasi yenileme reddedilirse istisna kacmaz`() {
        server.enqueue(
            MockResponse(code = 401, body = """{"error":{"code":"EXPIRED_AUTH_TOKEN","message":"x"}}"""),
        )
        val exchanges = AtomicInteger()
        val client = client(
            manager {
                if (exchanges.incrementAndGet() == 1) {
                    AuthTokenResponseDto("erisim-1", 900)
                } else {
                    throw httpFailure(429, retryAfter = "3")
                }
            },
        )

        val failure = enqueueExpectingFailure(client)

        assertNothingEscaped()
        assertEquals(AppError.RateLimited(3), failure.toAppError())
        assertEquals("yalnız ilk istek gitmeliydi", 1, server.requestCount)
    }

    /**
     * Ağ hatası davranışı **değişmedi**: takas ağ yüzünden başarısızsa istek
     * başlıksız gider ve sunucu 401 döner (bkz. `AuthInterceptorsTest`). Bu
     * test, yeni `catch` dalının o yolu yutmadığını sabitliyor.
     */
    @Test
    fun `takas ag hatasi verirse istek yine basliksiz gider`() {
        server.enqueue(
            MockResponse(code = 401, body = """{"error":{"code":"MISSING_AUTH_TOKEN","message":"x"}}"""),
        )
        val client = client(manager { throw IOException("bağlantı koptu") })

        client.newCall(Request.Builder().url(server.url("/api/v1/recipes/generate")).build())
            .execute()
            .use { assertEquals(401, it.code) }

        assertNull(server.takeRequest().headers["Authorization"])
        assertNothingEscaped()
    }

    /**
     * Play Hizmetleri yanıt vermezse çağrı süresiz askıda kalırdı ve
     * `AccessTokenManager` kilidini bırakmadığı için **sonraki bütün
     * istekler** de donardı. Süre dolunca kilit bırakılmalı ve bir sonraki
     * çağrı çalışabilmeli.
     */
    @Test
    fun `butunluk kaniti askida kalirsa sure dolar ve kilit birakilir`() = runTest {
        var hang = true
        val manager = AccessTokenManager(
            integrityTokenProvider = { if (hang) awaitCancellation() else "butunluk" },
            authApi = { AuthTokenResponseDto("erisim", 900) },
            clock = { 0L },
            integrityTimeoutMillis = 5_000L,
        )

        val first = runCatching { manager.accessToken() }.exceptionOrNull()
        assertTrue(
            "süre dolunca IntegrityUnavailableException bekleniyordu: $first",
            first is IntegrityUnavailableException,
        )

        hang = false
        assertEquals("kilit bırakılmış olmalıydı", "erisim", manager.accessToken())
    }
}
