package com.fridgewizard.backend.llm

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
