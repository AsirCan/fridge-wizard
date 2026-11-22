package com.fridgewizard.backend.recognition

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import com.fridgewizard.backend.contract.RecognizeResponse
import com.fridgewizard.backend.llm.LlmCostReporter
import com.fridgewizard.backend.llm.LlmJson
import com.fridgewizard.backend.llm.LlmThinkingConfig
import com.fridgewizard.backend.llm.LlmTimeoutBudget
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.plugin
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.content.TextContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Gemini multimodal tanıma akışı (issue #3).
 *
 * **Gerçek API'ye karşı koşmuyor.** LLM anahtarı olmadığı için canlı çağrı
 * yapılamıyor; `LlmRecipeGenerator` da aynı şekilde MockEngine ile yazıldı
 * (issue #2). Burada doğrulanan şey: isteğin **tel üzerindeki biçimi**, yanıtın
 * yorumlanması ve hata yollarının akışı çökertmemesi. Gerçek modelin ne
 * döndüğü ancak anahtarla ölçülebilir — TEST_LOG'a "koşulmadı" olarak
 * nedeniyle kaydedildi.
 */
class LlmIngredientRecognizerTest {

    private val now: Instant = Instant.parse("2026-08-15T12:00:00Z")
    private val request = RecognitionRequest(imageBase64 = "aGVsbG8td29ybGQ=", language = "tr")

    private val capturedBodies = mutableListOf<String>()

    private fun client(handler: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): HttpClient {
        val engine = MockEngine { requestData ->
            capturedBodies += (requestData.body as? TextContent)?.text.orEmpty()
            handler(requestData)
        }
        return HttpClient(engine) {
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }
    }

    /** Model yanıtını sarmalar; [text] kaçışlı bir JSON dizesine çevrilir. */
    private fun modelResponse(text: String): String =
        """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(text)}}]}}]}"""

    private fun recognizer(client: HttpClient) =
        LlmIngredientRecognizer(apiKey = "test-key", client = client, clock = { now })

    // --- mutlu yol ---

    @Test
    fun `model yaniti kanonik adaylara cevrilir`() = runBlocking {
        val client = client {
            respond(
                modelResponse("""{"outcome":"ok","candidates":[{"name":"domatesler","confidence":0.92}]}"""),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val response = recognizer(client).recognize(request)

        assertEquals("ing-tomato", response.candidates.single().ingredientId)
        assertEquals("domates", response.candidates.single().displayName)
        assertEquals("ok", response.outcome)
        assertEquals("not-stored", response.imageRetention)
    }

    /**
     * Görselin gerçekten `inlineData` olarak gittiğini doğrular. Bu satır
     * olmadan servis, fotoğrafı hiç göndermeden "tanıma" yapmış gibi görünür —
     * issue #3'ün düzelttiği hatanın tam olarak bu biçimi.
     */
    @Test
    fun `istek gorseli inlineData olarak tasir`() = runBlocking {
        val client = client {
            respond(
                modelResponse("""{"outcome":"ok","candidates":[{"name":"domates","confidence":0.9}]}"""),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        recognizer(client).recognize(request)

        val body = capturedBodies.single()
        assertTrue("inlineData eksik: $body", body.contains("\"inlineData\""))
        assertTrue("gorsel govdede olmali", body.contains("aGVsbG8td29ybGQ="))
        assertTrue("mime turu bildirilmeli", body.contains("image/jpeg"))
    }

    @Test
    fun `sistem talimati ve sema istekle birlikte gonderilir`() = runBlocking {
        val client = client {
            respond(
                modelResponse("""{"outcome":"ok","candidates":[{"name":"domates","confidence":0.9}]}"""),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        recognizer(client).recognize(request)

        val body = capturedBodies.single()
        assertTrue(body.contains("systemInstruction"))
        assertTrue("yapisal cikti istenmeli", body.contains("application/json"))
        assertTrue("sema alanlari gonderilmeli", body.contains("confidence"))
    }

    /**
     * `explicitNulls = false` olmazsa her metin parçası `"inlineData": null`
     * taşır ve sağlayıcı bunu geçersiz parça sayabilir.
     */
    @Test
    fun `null alanlar tel uzerine yazilmaz`() = runBlocking {
        val client = client {
            respond(
                modelResponse("""{"outcome":"ok","candidates":[{"name":"domates","confidence":0.9}]}"""),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        recognizer(client).recognize(request)

        assertFalse("null alan gonderilmemeli: ${capturedBodies.single()}", capturedBodies.single().contains(":null"))
    }

    @Test
    fun `dil tercihi isteme yansir`() = runBlocking {
        val client = client {
            respond(
                modelResponse("""{"outcome":"ok","candidates":[{"name":"tomato","confidence":0.9}]}"""),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val response = recognizer(client).recognize(request.copy(language = "en"))

        assertTrue(capturedBodies.single().contains("English"))
        assertEquals("tomato", response.candidates.single().displayName)
    }

    // --- onarım ---

    @Test
    fun `bozuk yanit bir kez onarilir`() = runBlocking {
        var calls = 0
        val client = client {
            calls++
            val text = if (calls == 1) "{ bozuk json" else """{"outcome":"ok","candidates":[{"name":"yumurta","confidence":0.8}]}"""
            respond(modelResponse(text), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }

        val response = recognizer(client).recognize(request)

        assertEquals(2, calls)
        assertEquals("ing-egg", response.candidates.single().ingredientId)
    }

    /**
     * Onarım isteğinde görsel **tekrar gönderilmez**: onarım yalnız şema
     * düzeltmesidir ve en pahalı girdi olan görseli ikinci kez göndermek
     * maliyeti ikiye katlardı (issue #232).
     */
    @Test
    fun `onarim isteginde gorsel tekrar gonderilmez`() = runBlocking {
        val brokenResponse = "{ bozuk json"
        var calls = 0
        val client = client {
            calls++
            val text = if (calls == 1) {
                brokenResponse
            } else {
                """{"outcome":"ok","candidates":[{"name":"yumurta","confidence":0.8}]}"""
            }
            respond(modelResponse(text), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }

        recognizer(client).recognize(request)

        assertEquals("ilk istek ve tek onarım isteği gitmeli", 2, capturedBodies.size)

        // 1. İlk istekte görsel parçası (inlineData) hâlâ yer almalı.
        val firstJson = LlmJson.parseToJsonElement(capturedBodies[0]).jsonObject
        val firstContents = firstJson.getValue("contents").jsonArray
        assertEquals("ilk istek tek kullanıcı mesajı taşımalı", 1, firstContents.size)
        val firstParts = firstContents.single().jsonObject.getValue("parts").jsonArray.map { it.jsonObject }
        val firstImageParts = firstParts.filter { it.containsKey("inlineData") }
        assertEquals("ilk istekte tek görsel parçası olmalı", 1, firstImageParts.size)
        val firstInlineData = firstImageParts.single().getValue("inlineData").jsonObject
        assertEquals("image/jpeg", firstInlineData.getValue("mimeType").jsonPrimitive.content)
        assertEquals(request.imageBase64, firstInlineData.getValue("data").jsonPrimitive.content)

        // 2. İkinci (onarım) istekte görsel parçası ve base64 verisi hiç olmamalı.
        val repairBody = capturedBodies[1]
        val repairJson = LlmJson.parseToJsonElement(repairBody).jsonObject
        val repairContents = repairJson.getValue("contents").jsonArray.map { it.jsonObject }
        val allRepairParts = repairContents.flatMap { content ->
            content.getValue("parts").jsonArray.map { it.jsonObject }
        }
        val systemParts = repairJson["systemInstruction"]
            ?.jsonObject
            ?.get("parts")
            ?.jsonArray
            ?.map { it.jsonObject }
            .orEmpty()

        assertTrue("onarım isteğinde içerik parçaları bulunmalı", allRepairParts.isNotEmpty())
        assertTrue(
            "onarım isteğinde inlineData/inline_data parçası olmamalı",
            (allRepairParts + systemParts).none { part ->
                part.containsKey("inlineData") || part.containsKey("inline_data")
            },
        )
        assertTrue(
            "onarım isteğindeki tüm içerik parçaları yalnız metin olmalı",
            allRepairParts.all { it.containsKey("text") },
        )
        assertFalse(
            "base64 görsel verisi onarım isteğinde yer almamalı",
            repairBody.contains(request.imageBase64),
        )

        // 3. Onarım bağlamı: metin kullanıcı talimatı + modelin önceki ham yanıtı + onarım talimatı.
        assertEquals(
            "onarım isteği user -> model -> user sırasıyla kurulmalı",
            listOf("user", "model", "user"),
            repairContents.map { it["role"]?.jsonPrimitive?.content },
        )
        val userText = repairContents[0].getValue("parts").jsonArray
            .joinToString("\n") { it.jsonObject.getValue("text").jsonPrimitive.content }
        assertTrue("kullanıcı dil talimatı korunmalı: $userText", userText.contains("Türkçe"))

        val modelParts = repairContents[1].getValue("parts").jsonArray.map { it.jsonObject }
        assertEquals(
            "model rolünde önceki ham yanıt taşınmalı",
            brokenResponse,
            modelParts.single().getValue("text").jsonPrimitive.content,
        )

        val repairInstruction = repairContents[2].getValue("parts").jsonArray
            .single().jsonObject.getValue("text").jsonPrimitive.content
        assertTrue(
            "onarım talimatı şema hatası nedenini taşımalı: $repairInstruction",
            repairInstruction.contains("şemaya uymadı") &&
                repairInstruction.contains("Yanıt JSON olarak çözümlenemedi"),
        )
    }

    @Test
    fun `onarim da basarisizsa uretim hatasi doner`() = runBlocking {
        val client = client {
            respond(modelResponse("{ bozuk json"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }

        try {
            recognizer(client).recognize(request)
            fail("ApiException bekleniyordu")
        } catch (error: ApiException) {
            assertEquals(ApiErrorCode.AI_GENERATION_FAILED.name, error.code)
        }
    }

    // --- güvenlik ve hata yolları ---

    /**
     * Görsel, metinden çok daha kolay safety filtresine takılır (ör. içinde
     * insan olan bir mutfak fotoğrafı). Bu bir üretim hatası değildir;
     * kullanıcıya anlaşılır bir mesaj dönmeli.
     */
    @Test
    fun `promptFeedback safety reddi CONTENT_BLOCKED doner`() = runBlocking {
        val client = client {
            respond(
                """{"promptFeedback":{"blockReason":"SAFETY"}}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        try {
            recognizer(client).recognize(request)
            fail("ApiException bekleniyordu")
        } catch (error: ApiException) {
            assertEquals(ApiErrorCode.CONTENT_BLOCKED.name, error.code)
        }
    }

    @Test
    fun `finishReason SAFETY de CONTENT_BLOCKED doner`() = runBlocking {
        val client = client {
            respond(
                """{"candidates":[{"finishReason":"SAFETY"}]}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        try {
            recognizer(client).recognize(request)
            fail("ApiException bekleniyordu")
        } catch (error: ApiException) {
            assertEquals(ApiErrorCode.CONTENT_BLOCKED.name, error.code)
        }
    }

    @Test
    fun `bos yanit uretim hatasi doner`() = runBlocking {
        val client = client {
            respond("""{"candidates":[]}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }

        try {
            recognizer(client).recognize(request)
            fail("ApiException bekleniyordu")
        } catch (error: ApiException) {
            assertEquals(ApiErrorCode.AI_GENERATION_FAILED.name, error.code)
        }
    }

    @Test
    fun `sunucu hatasi akisi cokertmez`() = runBlocking {
        val client = client { respondError(HttpStatusCode.InternalServerError) }

        try {
            recognizer(client).recognize(request)
            fail("ApiException bekleniyordu")
        } catch (error: ApiException) {
            assertEquals(ApiErrorCode.AI_GENERATION_FAILED.name, error.code)
            // Ham sağlayıcı metni kullanıcıya sızmamalı (issue #10).
            assertFalse(error.message.contains("500"))
        }
    }

    // --- boş sonuç hata değildir ---

    @Test
    fun `yiyecek yoksa hata degil no-food doner`() = runBlocking {
        val client = client {
            respond(
                modelResponse("""{"outcome":"no-food","candidates":[]}"""),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val response = recognizer(client).recognize(request)

        assertTrue(response.candidates.isEmpty())
        assertEquals("no-food", response.outcome)
        assertNotNull(response.generatedAt)
    }

    @Test
    fun `thinkingConfig verildiginde istek govdesine yazilir verilmediginde hic bulunmaz`() = runBlocking {
        val client = client {
            respond(
                modelResponse("""{"outcome":"ok","candidates":[{"name":"domates","confidence":0.9}]}"""),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        LlmIngredientRecognizer(
            apiKey = "test-key",
            client = client,
            clock = { now },
            thinkingConfig = LlmThinkingConfig(0),
        ).recognize(request)

        LlmIngredientRecognizer(
            apiKey = "test-key",
            client = client,
            clock = { now },
            thinkingConfig = null,
        ).recognize(request)

        assertTrue(
            "thinkingConfig verildiğinde gövdede bulunmalı: ${capturedBodies[0]}",
            capturedBodies[0].contains("\"thinkingConfig\":{\"thinkingBudget\":0}"),
        )
        assertFalse(
            "thinkingConfig verilmediğinde anahtar hiç bulunmamalı: ${capturedBodies[1]}",
            capturedBodies[1].contains("thinkingConfig"),
        )
    }

    // --- zaman bütçesi ve iptal yayılımı (issue #232) ---

    @Test
    fun `yavas tanima yaniti sirasinda dis iptal yeniden deneme ve onarim baslatmaz`() = runTest {
        val requestStarted = CompletableDeferred<Unit>()
        val requestCount = AtomicInteger(0)
        val engine = MockEngine { _ ->
            requestCount.incrementAndGet()
            requestStarted.complete(Unit)
            awaitCancellation()
        }
        val httpClient = HttpClient(engine) {
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }
        val recognizer = LlmIngredientRecognizer(apiKey = "test-key", client = httpClient, clock = { now })
        val outcome = CompletableDeferred<Result<RecognizeResponse>>()

        val job = launch {
            outcome.complete(runCatching { recognizer.recognize(request) })
        }
        requestStarted.await()
        job.cancelAndJoin()

        val failure = outcome.await().exceptionOrNull()
        assertTrue("Dış iptal CancellationException olarak yayılmalıydı: $failure", failure is CancellationException)
        assertFalse("Dış iptal ApiException'a çevrilmemeli", failure is ApiException)
        assertEquals("İptal sonrası yeniden deneme veya onarım başlamamalı", 1, requestCount.get())
    }

    @Test
    fun `her denemede 503 donen ve sureyi tuketen sunucuda kalan sure yetmeyince UPSTREAM_TIMEOUT doner`() = runTest {
        val simulatedServerMillis = AtomicLong(0L)
        val requestCount = AtomicInteger(0)
        val httpClient = client {
            requestCount.incrementAndGet()
            simulatedServerMillis.addAndGet(24_000L)
            respondError(HttpStatusCode.ServiceUnavailable, "sunucu yoğun")
        }
        val recognizer = LlmIngredientRecognizer(
            apiKey = "test-key",
            client = httpClient,
            clock = { now },
            monotonicClockMillis = { currentTime + simulatedServerMillis.get() },
        )

        try {
            recognizer.recognize(request)
            fail("ApiException bekleniyordu")
        } catch (error: ApiException) {
            assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, error.code)
        }

        assertEquals("Kalan süre yetersizken 3. deneme başlamamalı", 2, requestCount.get())
    }

    @Test
    fun `ilk yanit bozuk ama kalan sure asgarinin altindaysa onarim baslamaz ve UPSTREAM_TIMEOUT doner`() = runTest {
        val simulatedServerMillis = AtomicLong(0L)
        val requestCount = AtomicInteger(0)
        val httpClient = client {
            requestCount.incrementAndGet()
            // İlk yanıt 46 sn sürdü -> kalan 4 sn < 5 sn -> onarım turu hiç başlamamalı.
            simulatedServerMillis.addAndGet(46_000L)
            respond(
                modelResponse("{ bozuk json"),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val recognizer = LlmIngredientRecognizer(
            apiKey = "test-key",
            client = httpClient,
            clock = { now },
            monotonicClockMillis = { currentTime + simulatedServerMillis.get() },
        )

        try {
            recognizer.recognize(request)
            fail("ApiException bekleniyordu")
        } catch (error: ApiException) {
            assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, error.code)
        }

        assertEquals("Kalan bütçe yetersizken onarım isteği atılmamalı", 1, requestCount.get())
    }

    @Test(timeout = 10_000)
    fun `dis iptal edilmisken IOException gelirse CancellationException yayilir ve basarisiz maliyet yazilmaz`() =
        runBlocking {
            val requestCount = AtomicInteger(0)
            val costReporter = LlmCostReporter("test-model")
            val engine = MockEngine { _ ->
                requestCount.incrementAndGet()
                throw IOException("soket iptal sırasında kapandı")
            }
            val outcome = CompletableDeferred<Result<RecognizeResponse>>()
            lateinit var job: Job

            HttpClient(engine) {
                install(HttpTimeout)
                install(ContentNegotiation) {
                    json(LlmJson)
                }
            }.use { httpClient ->
                httpClient.plugin(HttpSend).intercept { requestBuilder ->
                    try {
                        execute(requestBuilder)
                    } catch (io: IOException) {
                        // Üretimde dış iptal soket/kanal kapanması olarak IOException ürettiğinde
                        // genel catch bloğu iptal edilmiş bağlamda çalışır.
                        job.cancel()
                        throw io
                    }
                }
                val recognizer = LlmIngredientRecognizer(
                    apiKey = "test-key",
                    client = httpClient,
                    clock = { now },
                    costReporter = costReporter,
                )
                job = launch(Dispatchers.Default, start = CoroutineStart.LAZY) {
                    outcome.complete(runCatching { recognizer.recognize(request) })
                }
                job.start()
                job.join()
            }

            val failure = outcome.await().exceptionOrNull()
            assertTrue("Dış iptal CancellationException olarak yayılmalıydı: $failure", failure is CancellationException)
            assertFalse("Dış iptal ApiException'a çevrilmemeli", failure is ApiException)
            assertEquals("İptal edilen çağrı başarısız maliyet olarak raporlanmamalı", 0L, costReporter.snapshot().calls)
            assertEquals("İptal sonrası yeniden deneme veya onarım başlamamalı", 1, requestCount.get())
        }

    @Test
    fun `onarim istegi paylasilan son tarihi kullanir ve kalan sureyi asan zaman asimi kurmaz`() = runTest {
        val simulatedServerMillis = AtomicLong(0L)
        val requestCount = AtomicInteger(0)
        val capturedRequestTimeouts = CopyOnWriteArrayList<Long?>()
        val engine = MockEngine { requestData ->
            val attempt = requestCount.incrementAndGet()
            capturedRequestTimeouts += requestData.getCapabilityOrNull(HttpTimeoutCapability)?.requestTimeoutMillis
            if (attempt == 1) {
                // İlk çağrı toplam 50 sn bütçeden 30 sn tüketir -> onarım için kalan süre 20 sn.
                simulatedServerMillis.addAndGet(30_000L)
                respond(
                    modelResponse("{ bozuk json"),
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            } else {
                respond(
                    modelResponse("""{"outcome":"ok","candidates":[{"name":"yumurta","confidence":0.85}]}"""),
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        }

        val response = HttpClient(engine) {
            install(HttpTimeout)
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }.use { httpClient ->
            LlmIngredientRecognizer(
                apiKey = "test-key",
                client = httpClient,
                clock = { now },
                monotonicClockMillis = { currentTime + simulatedServerMillis.get() },
            ).recognize(request)
        }

        assertEquals("ing-egg", response.candidates.single().ingredientId)
        assertEquals(2, capturedRequestTimeouts.size)
        val firstTimeoutMillis = capturedRequestTimeouts[0]
        val repairTimeoutMillis = capturedRequestTimeouts[1]
        assertNotNull("İlk istekte HttpTimeout yapılandırması bulunmalı", firstTimeoutMillis)
        assertNotNull("Onarım isteğinde HttpTimeout yapılandırması bulunmalı", repairTimeoutMillis)
        assertEquals(LlmTimeoutBudget.SINGLE_ATTEMPT_MAX_TIMEOUT_MILLIS, firstTimeoutMillis!!)
        // Onarıma yeni 50 sn son tarih geçilseydi requestTimeoutMillis 30 000 ms olur ve bu doğrulama düşerdi.
        assertTrue(
            "Onarım isteğinin zaman aşımı kalan bütçeyi (20 000 ms) aşmamalı: $repairTimeoutMillis ms",
            repairTimeoutMillis!! <= 20_000L,
        )
        assertEquals(20_000L, repairTimeoutMillis)
    }
}
