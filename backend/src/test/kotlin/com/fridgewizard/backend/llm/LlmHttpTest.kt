package com.fridgewizard.backend.llm

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.preparePost
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteChannel
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [LlmHttp.postJson]'un yeniden deneme davranışı (issue #11).
 *
 * ## Bu test neden var
 *
 * Ölçüldü, uydurulmadı: 3 Eylül 2026'da gerçek bir buzdolabı fotoğrafıyla
 * yapılan canlı tanıma koşusunda **beş denemenin dördü HTTP 503** aldı. O gün
 * kodda hiçbir yeniden deneme yoktu — kullanıcı "tara"ya bastığında, fotoğrafı
 * ve isteği kusursuzken, sağlayıcı o an yoğunsa doğrudan hata ekranı görüyordu.
 *
 * ## Neyi tutuyor
 *
 * Testlerin çoğu **istek sayısını** sayıyor, yalnız sonucu değil. Sebebi şu:
 * yeniden denemenin iki yönlü bozulma biçimi var ve ikisi de sonuca bakan bir
 * testten kaçar.
 *
 * - *Az deneme:* yeniden deneme hiç olmazsa geçici arıza yine kullanıcıya
 *   düşer — ama "503 sonunda hata verir" testi bundan memnun kalır.
 * - *Çok deneme:* sınır kaçarsa 503 veren bir sağlayıcıya sonsuz istek gider ve
 *   429'a dönüşür — bu da "503 sonunda hata verir" testini geçer.
 *
 * Sınırı yalnız sayı tutar.
 */
class LlmHttpTest {

    @Serializable
    private data class Body(val alan: String = "değer")

    private val requests = mutableListOf<HttpRequestData>()

    /** [statuses] sırayla yanıtlanır; liste tükenirse son değer tekrarlanır. */
    private fun client(vararg statuses: HttpStatusCode): HttpClient {
        val engine = MockEngine { data ->
            requests += data
            val status = statuses.getOrElse(requests.size - 1) { statuses.last() }
            if (status == HttpStatusCode.OK) {
                respond("""{"ok":true}""", status, headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                respondError(status, "sağlayıcı ayrıntısı: model kotası doldu")
            }
        }
        return HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
    }

    private suspend fun post(client: HttpClient) = LlmHttp.postJson(
        client = client,
        url = "https://ornek.gecersiz/v1beta/models/m:generateContent",
        apiKey = "gizli-anahtar",
        body = Body(),
        context = "Tanıma isteği",
    )

    // --- yeniden deneme ---

    @Test
    fun `basarili yanit tek istekte doner`() = runTest {
        val response = post(client(HttpStatusCode.OK))

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(1, requests.size)
    }

    @Test
    fun `gecici 503 yeniden denenir ve ikinci istek basarili olur`() = runTest {
        // Canlı koşuda tam olarak bu oldu: birkaç 503, sonra 200.
        val response = post(client(HttpStatusCode.ServiceUnavailable, HttpStatusCode.OK))

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(2, requests.size)
    }

    @Test
    fun `surekli 503 ucuncu denemeden sonra pes eder`() = runTest {
        try {
            post(client(HttpStatusCode.ServiceUnavailable))
            fail("ApiException bekleniyordu")
        } catch (error: ApiException) {
            assertEquals(ApiErrorCode.AI_GENERATION_FAILED.name, error.code)
        }

        // Sınır burada. Kaçarsa 503 veren sağlayıcıya sonsuz istek gider.
        assertEquals(3, requests.size)
    }

    @Test
    fun `500 502 ve 504 de gecici sayilir`() = runTest {
        listOf(
            HttpStatusCode.InternalServerError,
            HttpStatusCode.BadGateway,
            HttpStatusCode.GatewayTimeout,
        ).forEach { status ->
            requests.clear()
            post(client(status, HttpStatusCode.OK))
            assertEquals("$status yeniden denenmeliydi", 2, requests.size)
        }
    }

    /**
     * 429 kasten yeniden denenmiyor. Bu depoda görülen 429 **günlük kota**
     * aşımıydı; kota saniyeler içinde açılmaz. Yeniden denemek kullanıcıyı aynı
     * hataya doğru bekletmekten başka bir şey yapmaz.
     */
    @Test
    fun `429 yeniden denenmez cunku gunluk kota saniyede acilmaz`() = runTest {
        try {
            post(client(HttpStatusCode.TooManyRequests))
            fail("ApiException bekleniyordu")
        } catch (_: ApiException) {
            // beklenen
        }

        assertEquals(1, requests.size)
    }

    @Test
    fun `istemci hatasi yeniden denenmez`() = runTest {
        // 404 "model kaldırıldı" demek olabilir; tekrar sormak cevabı değiştirmez.
        try {
            post(client(HttpStatusCode.NotFound))
            fail("ApiException bekleniyordu")
        } catch (_: ApiException) {
            // beklenen
        }

        assertEquals(1, requests.size)
    }

    // --- geri çekilme ---

    @Test
    fun `bekleme dogrusal buyur ve toplam 1500 ms eder`() = runTest {
        val start = currentTime

        try {
            post(client(HttpStatusCode.ServiceUnavailable))
        } catch (_: ApiException) {
            // beklenen
        }

        // 500 + 1000. Sanal zaman, yani test gerçekte beklemiyor — ama üretimde
        // bekleme gerçek. Sabit bir sayı: geri çekilme sessizce sıfırlanırsa
        // (ör. `BACKOFF_MILLIS * attempt` yerine `* 0`) bu satır düşer.
        assertEquals(1_500, currentTime - start)
    }

    // --- issue #11'in diğer iki kusuru ---

    @Test
    fun `anahtar baslikta tasinir url'de gorunmez`() = runTest {
        post(client(HttpStatusCode.OK))

        val request = requests.single()
        assertEquals("gizli-anahtar", request.headers[LlmHttp.API_KEY_HEADER])
        // Sorgu dizesindeki bir sır Ktor istisna mesajlarına ve yığın izlerine
        // düşer; başlık düşmez.
        assertFalse(request.url.toString().contains("gizli-anahtar"))
        assertNull(request.url.parameters["key"])
    }

    @Test
    fun `saglayici hata metni kullaniciya sizmaz`() = runTest {
        try {
            post(client(HttpStatusCode.NotFound))
            fail("ApiException bekleniyordu")
        } catch (error: ApiException) {
            // Ham sağlayıcı metni kullanıcıya sızmamalı (issue #10). Ayrıntı
            // yalnız loga gider.
            assertFalse(error.message.contains("sağlayıcı ayrıntısı"))
            assertFalse(error.message.contains("404"))
            assertTrue(error.message.contains("Tanıma isteği"))
        }
    }

    // --- zaman bütçesi ve iptal yayılımı (issue #232) ---

    @Test
    fun `her denemede 503 donen ve sureyi tuketen sunucu kalan sure yetmeyince durur ve UPSTREAM_TIMEOUT doner`() =
        runTest {
            val simulatedServerMillis = AtomicLong(0L)
            val requestCount = AtomicInteger(0)
            val engine = MockEngine { _ ->
                requestCount.incrementAndGet()
                // Her 503 yanıtı 24 sn tüketir: 1. deneme (24 sn) + 0,5 sn bekleme +
                // 2. deneme (24 sn) = 48,5 sn -> kalan 1,5 sn < 5 sn -> 3. deneme başlamaz.
                simulatedServerMillis.addAndGet(24_000L)
                respondError(HttpStatusCode.ServiceUnavailable, "sunucu yoğun")
            }
            val client = HttpClient(engine) {
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            }
            val deadline = LlmTimeoutBudget.startDeadline { currentTime + simulatedServerMillis.get() }

            try {
                LlmHttp.postJson(
                    client = client,
                    url = "https://ornek.gecersiz/v1beta/models/m:generateContent",
                    apiKey = "gizli-anahtar",
                    body = Body(),
                    context = "Tanıma isteği",
                    deadline = deadline,
                )
                fail("ApiException bekleniyordu")
            } catch (error: ApiException) {
                assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, error.code)
            }

            assertEquals("Kalan süre yetersizken 3. deneme başlamamalı", 2, requestCount.get())
            assertEquals("Boşa 2. geri çekilme beklemesi yapılmamalı", 500L, currentTime)
        }

    @Test
    fun `kalan sure asgari degerin altindaysa ilk istek hic baslamaz ve UPSTREAM_TIMEOUT doner`() = runTest {
        var now = 0L
        val deadline = LlmTimeoutBudget.startDeadline { now }
        now = LlmTimeoutBudget.TOTAL_REQUEST_DEADLINE_MILLIS -
            LlmTimeoutBudget.MIN_REMAINING_FOR_NEW_ATTEMPT_MILLIS + 1L

        try {
            LlmHttp.postJson(
                client = client(HttpStatusCode.OK),
                url = "https://ornek.gecersiz/v1beta/models/m:generateContent",
                apiKey = "gizli-anahtar",
                body = Body(),
                context = "Tanıma isteği",
                deadline = deadline,
            )
            fail("ApiException bekleniyordu")
        } catch (error: ApiException) {
            assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, error.code)
        }

        assertEquals(0, requests.size)
    }

    @Test(timeout = 10_000)
    fun `kendi deneme zaman asimi dolunca UPSTREAM_TIMEOUT doner ve yeniden denenmez`() = runBlocking {
        val requestCount = AtomicInteger(0)
        val engine = MockEngine { _ ->
            requestCount.incrementAndGet()
            awaitCancellation()
        }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        val tightBudget = LlmTimeoutBudget(
            cloudRunRequestTimeoutMillis = 500L,
            totalRequestDeadlineMillis = 200L,
            singleAttemptMaxTimeoutMillis = 50L,
            minRemainingForNewAttemptMillis = 20L,
            connectTimeoutMillis = 50L,
        )

        try {
            LlmHttp.postJson(
                client = client,
                url = "https://ornek.gecersiz/v1beta/models/m:generateContent",
                apiKey = "gizli-anahtar",
                body = Body(),
                context = "Tanıma isteği",
                deadline = tightBudget.startDeadline(),
            )
            fail("ApiException bekleniyordu")
        } catch (error: ApiException) {
            assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, error.code)
        }

        assertEquals(1, requestCount.get())
    }

    @Test(timeout = 10_000)
    fun `ust baglamin kendi TimeoutCancellationException istisnasi UPSTREAM_TIMEOUT olmaz yukari yayilir`() =
        runBlocking {
            val requestCount = AtomicInteger(0)
            val engine = MockEngine { _ ->
                requestCount.incrementAndGet()
                awaitCancellation()
            }
            val client = HttpClient(engine) {
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            }

            val failure = try {
                withTimeout(50L) {
                    post(client)
                }
                null
            } catch (t: Throwable) {
                t
            }

            assertTrue(
                "Dış withTimeout TimeoutCancellationException olarak yayılmalıydı: $failure",
                failure is TimeoutCancellationException,
            )
            assertFalse("Dış zaman aşımı ApiException'a çevrilmemeli", failure is ApiException)
            assertEquals(1, requestCount.get())
        }

    @Test
    fun `yavas yanit sirasinda dis iptal CancellationException yayar ve yeniden deneme baslatmaz`() = runTest {
        val requestStarted = CompletableDeferred<Unit>()
        val requestCount = AtomicInteger(0)
        val engine = MockEngine { _ ->
            requestCount.incrementAndGet()
            requestStarted.complete(Unit)
            awaitCancellation()
        }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        val outcome = CompletableDeferred<Result<Unit>>()

        val job = launch {
            outcome.complete(
                runCatching {
                    post(client)
                    Unit
                },
            )
        }
        requestStarted.await()
        job.cancelAndJoin()

        val failure = outcome.await().exceptionOrNull()
        assertTrue("Dış iptal CancellationException olarak yayılmalıydı: $failure", failure is CancellationException)
        assertFalse("Dış iptal ApiException'a çevrilmemeli", failure is ApiException)
        assertEquals(1, requestCount.get())
    }

    @Test(timeout = 10_000)
    fun `geri cekilme beklemesi sirasinda dis iptal ikinci denemeyi baslatmadan iptal olur`() = runBlocking {
        val firstResponseSent = CompletableDeferred<Unit>()
        val requestCount = AtomicInteger(0)
        val engine = MockEngine { _ ->
            requestCount.incrementAndGet()
            firstResponseSent.complete(Unit)
            respondError(HttpStatusCode.ServiceUnavailable, "geçici arıza")
        }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        val outcome = CompletableDeferred<Result<Unit>>()

        val job = launch(Dispatchers.Default) {
            outcome.complete(
                runCatching {
                    post(client)
                    Unit
                },
            )
        }
        firstResponseSent.await()
        // İlk geri çekilme 500 ms; 50 ms sonra iptal edildiğinde 2. deneme başlamamalı.
        delay(50L)
        job.cancelAndJoin()

        val failure = outcome.await().exceptionOrNull()
        assertTrue("Geri çekilme sırasındaki iptal yayılmalıydı: $failure", failure is CancellationException)
        assertEquals(1, requestCount.get())
    }

    @Test(timeout = 10_000)
    fun `HttpTimeout kurulu istemcide yavas yanit gercek zaman asimiyla UPSTREAM_TIMEOUT doner`() = runBlocking {
        val requestCount = AtomicInteger(0)
        val capturedRequestTimeouts = CopyOnWriteArrayList<Long?>()
        val capturedSocketTimeouts = CopyOnWriteArrayList<Long?>()
        val capturedConnectTimeouts = CopyOnWriteArrayList<Long?>()
        val engine = MockEngine { requestData ->
            requestCount.incrementAndGet()
            val timeoutConfig = requestData.getCapabilityOrNull(HttpTimeoutCapability)
            capturedRequestTimeouts += timeoutConfig?.requestTimeoutMillis
            capturedSocketTimeouts += timeoutConfig?.socketTimeoutMillis
            capturedConnectTimeouts += timeoutConfig?.connectTimeoutMillis
            // Tek deneme sınırından (200 ms) uzun sürer; gerçek zaman aşımı bu isteği kesmelidir.
            delay(1_000L)
            respond("""{"ok":true}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val tightBudget = LlmTimeoutBudget(
            cloudRunRequestTimeoutMillis = 1_000L,
            totalRequestDeadlineMillis = 600L,
            singleAttemptMaxTimeoutMillis = 200L,
            minRemainingForNewAttemptMillis = 50L,
            connectTimeoutMillis = 150L,
        )

        HttpClient(engine) {
            install(HttpTimeout)
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }.use { httpClient ->
            try {
                LlmHttp.postJson(
                    client = httpClient,
                    url = "https://ornek.gecersiz/v1beta/models/m:generateContent",
                    apiKey = "gizli-anahtar",
                    body = Body(),
                    context = "Tanıma isteği",
                    deadline = tightBudget.startDeadline(),
                )
                fail("ApiException bekleniyordu")
            } catch (error: ApiException) {
                assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, error.code)
            }
        }

        assertEquals("Zaman aşımı sonrası yeniden deneme yapılmamalı", 1, requestCount.get())
        val requestTimeoutMillis = capturedRequestTimeouts.single()
        val socketTimeoutMillis = capturedSocketTimeouts.single()
        val connectTimeoutMillis = capturedConnectTimeouts.single()
        assertNotNull("İstekte HttpTimeout requestTimeoutMillis ayarlı olmalı", requestTimeoutMillis)
        assertEquals(200L, requestTimeoutMillis!!)
        assertEquals(200L, socketTimeoutMillis!!)
        assertEquals(150L, connectTimeoutMillis!!)
    }

    @Test
    fun `HttpTimeout kurulu istemcide Ktor zaman asimi istisnalari yeniden denenmeden UPSTREAM_TIMEOUT doner`() =
        runTest {
            val url = "https://ornek.gecersiz/v1beta/models/m:generateContent"
            val timeoutExceptions: List<Throwable> = listOf(
                HttpRequestTimeoutException(url = url, timeoutMillis = 200L),
                ConnectTimeoutException("bağlantı zaman aşımı"),
                SocketTimeoutException("soket zaman aşımı"),
            )

            timeoutExceptions.forEach { timeoutException ->
                val requestCount = AtomicInteger(0)
                val engine = MockEngine { _ ->
                    requestCount.incrementAndGet()
                    throw timeoutException
                }
                HttpClient(engine) {
                    install(HttpTimeout)
                    install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
                }.use { httpClient ->
                    try {
                        LlmHttp.postJson(
                            client = httpClient,
                            url = url,
                            apiKey = "gizli-anahtar",
                            body = Body(),
                            context = "Tanıma isteği",
                        )
                        fail("ApiException bekleniyordu: ${timeoutException::class.simpleName}")
                    } catch (error: ApiException) {
                        assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, error.code)
                    }
                }
                assertEquals(
                    "${timeoutException::class.simpleName} yeniden denenmemeli",
                    1,
                    requestCount.get(),
                )
            }
        }

    @Test(timeout = 10_000)
    fun `dis iptal sirasinda hata govdesi okunurken IOException gelirse ensureSuccess CancellationException yayar`() =
        runBlocking {
            val failingChannel = ByteChannel()
            failingChannel.cancel(IOException("kanal iptal sırasında kapandı"))
            val engine = MockEngine { _ ->
                respond(
                    content = failingChannel,
                    status = HttpStatusCode.InternalServerError,
                    headers = headersOf(HttpHeaders.ContentType, "text/plain"),
                )
            }
            val outcome = CompletableDeferred<Result<Unit>>()

            HttpClient(engine) {
                install(HttpTimeout)
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            }.use { httpClient ->
                val job = launch(Dispatchers.Default) {
                    httpClient.preparePost("https://ornek.gecersiz/v1beta/models/m:generateContent").execute { response ->
                        // Hata gövdesi okunmadan hemen önce dış Job iptal edilmiş durumda.
                        this@launch.coroutineContext.job.cancel()
                        outcome.complete(
                            runCatching {
                                LlmHttp.ensureSuccess(response, "Tanıma isteği")
                            },
                        )
                    }
                }
                job.join()
            }

            val failure = outcome.await().exceptionOrNull()
            assertTrue("Dış iptal CancellationException olarak yayılmalıydı: $failure", failure is CancellationException)
            assertFalse("Dış iptal ApiException'a çevrilmemeli", failure is ApiException)
        }
}
