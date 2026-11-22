package com.fridgewizard.backend.recipe

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import com.fridgewizard.backend.contract.RecipeResponse
import com.fridgewizard.backend.llm.LlmCostReporter
import com.fridgewizard.backend.llm.LlmJson
import com.fridgewizard.backend.llm.LlmThinkingConfig
import com.fridgewizard.backend.llm.LlmTimeoutBudget
import com.fridgewizard.backend.validation.ValidatedIngredient
import com.fridgewizard.backend.validation.ValidatedRecipeRequest
import com.fridgewizard.shared.measurement.MeasurementUnit
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.plugin
import io.ktor.content.TextContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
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
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LlmRecipeGeneratorTest {

    private val sampleRequest = ValidatedRecipeRequest(
        ingredients = listOf(ValidatedIngredient("yumurta", 2.0, MeasurementUnit.PIECE)),
        language = "tr",
        servings = 2,
        maxTimeMinutes = 20,
        dietTags = emptyList(),
        allergens = emptyList(),
        cuisine = "Türk mutfağı",
    )

    @Test
    fun `successful LLM response returns RecipeResponse`() = runTest {
        val mockEngine = MockEngine { _ ->
            respond(
                content = """
                    {
                        "candidates": [
                            {
                                "content": {
                                    "parts": [
                                        {
                                            "text": "{\"title\":\"Omlet\",\"description\":\"Pratik\",\"servings\":2,\"prepTimeMinutes\":5,\"cookTimeMinutes\":10,\"usedIngredients\":[{\"id\":\"ing-1\",\"name\":\"yumurta\",\"quantity\":2.0,\"unit\":\"piece\"}],\"steps\":[{\"order\":1,\"text\":\"Çırpın ve pişirin.\"}]}"
                                        }
                                    ]
                                }
                            }
                        ]
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }

        val generator = LlmRecipeGenerator(apiKey = "test-api-key", client = client)
        val response = generator.generate(sampleRequest)

        assertEquals("Omlet", response.title)
        assertEquals(2, response.usedIngredients.first().quantity?.toInt())
    }

    @Test
    fun `repair flow triggers when first response fails schema validation`() = runTest {
        var callCount = 0
        val mockEngine = MockEngine { _ ->
            callCount++
            if (callCount == 1) {
                // First response is broken JSON
                respond(
                    content = """{ "candidates": [{ "content": { "parts": [{ "text": "{ broken json" }] } }] }""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            } else {
                // Second response (repair) is valid JSON
                respond(
                    content = """
                        {
                            "candidates": [
                                {
                                    "content": {
                                        "parts": [
                                            {
                                                "text": "{\"title\":\"Tamir Edilmiş Omlet\",\"servings\":2,\"prepTimeMinutes\":5,\"cookTimeMinutes\":10,\"usedIngredients\":[{\"name\":\"yumurta\"}],\"steps\":[{\"order\":1,\"text\":\"Pişirin.\"}]}"
                                            }
                                        ]
                                    }
                                }
                            ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }

        val generator = LlmRecipeGenerator(apiKey = "test-api-key", client = client)
        val response = generator.generate(sampleRequest)

        assertEquals(2, callCount)
        assertEquals("Tamir Edilmiş Omlet", response.title)
    }

    @Test
    fun `throws ApiException when both initial and repair calls fail`() = runTest {
        val mockEngine = MockEngine { _ ->
            respond(
                content = """{ "candidates": [{ "content": { "parts": [{ "text": "{ broken json" }] } }] }""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }

        val generator = LlmRecipeGenerator(apiKey = "test-api-key", client = client)
        try {
            generator.generate(sampleRequest)
            fail("ApiException bekleniyordu")
        } catch (e: ApiException) {
            assertEquals(ApiErrorCode.AI_GENERATION_FAILED.name, e.code)
        }
    }

    @Test
    fun `thinkingConfig verildiginde istek govdesine yazilir verilmediginde hic bulunmaz`() = runTest {
        val capturedBodies = mutableListOf<String>()
        val mockEngine = MockEngine { requestData ->
            capturedBodies += (requestData.body as? TextContent)?.text.orEmpty()
            respond(
                content = """{"candidates":[{"content":{"parts":[{"text":"{\"title\":\"Omlet\",\"description\":\"Pratik\",\"servings\":2,\"prepTimeMinutes\":5,\"cookTimeMinutes\":10,\"usedIngredients\":[{\"id\":\"ing-1\",\"name\":\"yumurta\",\"quantity\":2.0,\"unit\":\"piece\"}],\"steps\":[{\"order\":1,\"text\":\"Çırpın ve pişirin.\"}]}"}]}}]}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }

        LlmRecipeGenerator(
            apiKey = "test-api-key",
            client = client,
            thinkingConfig = LlmThinkingConfig(0),
        ).generate(sampleRequest)

        LlmRecipeGenerator(
            apiKey = "test-api-key",
            client = client,
            thinkingConfig = null,
        ).generate(sampleRequest)

        assertTrue(
            "thinkingConfig verildiğinde gövdede bulunmalı: ${capturedBodies[0]}",
            capturedBodies[0].contains("\"thinkingConfig\":{\"thinkingBudget\":0}"),
        )
        assertFalse(
            "thinkingConfig verilmediğinde anahtar hiç bulunmamalı: ${capturedBodies[1]}",
            capturedBodies[1].contains("thinkingConfig"),
        )
    }

    @Test
    fun `EN istekte LLM uyari ve yedek alanlari atlasa da deterministik uyari ve EN yedekler uygulanir`() = runTest {
        val mockEngine = MockEngine { _ ->
            respond(
                content = """
                    {
                        "candidates": [
                            {
                                "content": {
                                    "parts": [
                                        {
                                            "text": "{\"title\":\"Creamy Butter Pasta\",\"description\":\"Rich pasta\",\"servings\":2,\"prepTimeMinutes\":5,\"cookTimeMinutes\":15,\"usedIngredients\":[{\"id\":\"ing-1\",\"name\":\"butter\",\"quantity\":30.0,\"unit\":\"g\"}],\"steps\":[{\"order\":1,\"text\":\"Melt the butter and toss with pasta.\"}],\"allergenWarnings\":[]}"
                                        }
                                    ]
                                }
                            }
                        ]
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }

        val enRequest = ValidatedRecipeRequest(
            ingredients = listOf(ValidatedIngredient("butter", 30.0, MeasurementUnit.GRAM)),
            language = "en",
            servings = 2,
            maxTimeMinutes = 30,
            dietTags = emptyList(),
            allergens = listOf("milk"),
            cuisine = null,
        )

        val generator = LlmRecipeGenerator(apiKey = "test-api-key", client = client)
        val response = generator.generate(enRequest)

        assertEquals("International", response.cuisine)
        assertEquals("This app does not provide medical or dietary advice.", response.disclaimer)
        assertEquals(1, response.allergenWarnings.size)
        assertTrue(response.allergenWarnings.single().startsWith("Automatic check:"))
        assertTrue(response.allergenWarnings.single().contains("milk"))
    }

    @Test
    fun `yavas LLM yaniti sirasinda dis iptal yeniden deneme ve onarim baslatmaz`() = runTest {
        val requestStarted = CompletableDeferred<Unit>()
        val requestCount = AtomicInteger(0)
        val mockEngine = MockEngine { _ ->
            requestCount.incrementAndGet()
            requestStarted.complete(Unit)
            awaitCancellation()
        }
        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }
        val generator = LlmRecipeGenerator(apiKey = "test-api-key", client = client)
        val outcome = CompletableDeferred<Result<RecipeResponse>>()

        val job = launch {
            outcome.complete(runCatching { generator.generate(sampleRequest) })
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
        val mockEngine = MockEngine { _ ->
            requestCount.incrementAndGet()
            simulatedServerMillis.addAndGet(24_000L)
            respondError(HttpStatusCode.ServiceUnavailable, "geçici arıza")
        }
        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }
        val generator = LlmRecipeGenerator(
            apiKey = "test-api-key",
            client = client,
            monotonicClockMillis = { currentTime + simulatedServerMillis.get() },
        )

        try {
            generator.generate(sampleRequest)
            fail("ApiException bekleniyordu")
        } catch (e: ApiException) {
            assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, e.code)
        }

        assertEquals("Kalan süre yetersizken 3. deneme başlamamalı", 2, requestCount.get())
    }

    @Test
    fun `ilk yanit bozuk ama kalan sure asgarinin altindaysa onarim baslamaz ve UPSTREAM_TIMEOUT doner`() = runTest {
        val simulatedServerMillis = AtomicLong(0L)
        val requestCount = AtomicInteger(0)
        val mockEngine = MockEngine { _ ->
            requestCount.incrementAndGet()
            // İlk yanıt 46 sn sürdü -> kalan 4 sn < 5 sn -> onarım turu hiç başlamamalı.
            simulatedServerMillis.addAndGet(46_000L)
            respond(
                content = """{ "candidates": [{ "content": { "parts": [{ "text": "{ broken json" }] } }] }""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }
        val generator = LlmRecipeGenerator(
            apiKey = "test-api-key",
            client = client,
            monotonicClockMillis = { currentTime + simulatedServerMillis.get() },
        )

        try {
            generator.generate(sampleRequest)
            fail("ApiException bekleniyordu")
        } catch (e: ApiException) {
            assertEquals(ApiErrorCode.UPSTREAM_TIMEOUT.name, e.code)
        }

        assertEquals("Kalan bütçe yetersizken onarım isteği atılmamalı", 1, requestCount.get())
    }

    @Test(timeout = 10_000)
    fun `dis iptal edilmisken IOException gelirse CancellationException yayilir ve basarisiz maliyet yazilmaz`() =
        runBlocking {
            val requestCount = AtomicInteger(0)
            val costReporter = LlmCostReporter("test-model")
            val mockEngine = MockEngine { _ ->
                requestCount.incrementAndGet()
                throw IOException("soket iptal sırasında kapandı")
            }
            val outcome = CompletableDeferred<Result<RecipeResponse>>()
            lateinit var job: Job

            HttpClient(mockEngine) {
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
                val generator = LlmRecipeGenerator(
                    apiKey = "test-api-key",
                    client = httpClient,
                    costReporter = costReporter,
                )
                job = launch(Dispatchers.Default, start = CoroutineStart.LAZY) {
                    outcome.complete(runCatching { generator.generate(sampleRequest) })
                }
                job.start()
                job.join()
            }

            val failure = outcome.await().exceptionOrNull()
            assertTrue("Dış iptal CancellationException olarak yayılmalıydı: $failure", failure is CancellationException)
            assertFalse("Dış iptal ApiException'a çevrilmemeli", failure is ApiException)
            assertEquals("İptal edilen çağrıda maliyet raporu yazılmamalı", 0L, costReporter.snapshot().calls)
            assertEquals("İptal sonrası yeniden deneme veya onarım başlamamalı", 1, requestCount.get())
        }

    @Test(timeout = 10_000)
    fun `onarim istegi sirasinda dis iptal edilmisken IOException gelirse CancellationException yayilir`() =
        runBlocking {
            val requestCount = AtomicInteger(0)
            val costReporter = LlmCostReporter("test-model")
            val mockEngine = MockEngine { _ ->
                if (requestCount.incrementAndGet() == 1) {
                    respond(
                        content = """{ "candidates": [{ "content": { "parts": [{ "text": "{ broken json" }] } }] }""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                } else {
                    throw IOException("onarım soketi iptal sırasında kapandı")
                }
            }
            val outcome = CompletableDeferred<Result<RecipeResponse>>()
            lateinit var job: Job

            HttpClient(mockEngine) {
                install(HttpTimeout)
                install(ContentNegotiation) {
                    json(LlmJson)
                }
            }.use { httpClient ->
                httpClient.plugin(HttpSend).intercept { requestBuilder ->
                    try {
                        execute(requestBuilder)
                    } catch (io: IOException) {
                        job.cancel()
                        throw io
                    }
                }
                val generator = LlmRecipeGenerator(
                    apiKey = "test-api-key",
                    client = httpClient,
                    costReporter = costReporter,
                )
                job = launch(Dispatchers.Default, start = CoroutineStart.LAZY) {
                    outcome.complete(runCatching { generator.generate(sampleRequest) })
                }
                job.start()
                job.join()
            }

            val failure = outcome.await().exceptionOrNull()
            assertTrue("Onarım sırasındaki dış iptal yayılmalıydı: $failure", failure is CancellationException)
            assertFalse("Onarım sırasındaki dış iptal ApiException'a çevrilmemeli", failure is ApiException)
            // Yalnız ilk deneme tamamlandığı için maliyet raporu tek çağrı taşımalı.
            assertEquals(1L, costReporter.snapshot().calls)
            assertEquals(2, requestCount.get())
        }

    @Test
    fun `onarim istegi paylasilan son tarihi kullanir ve kalan sureyi asan zaman asimi kurmaz`() = runTest {
        val simulatedServerMillis = AtomicLong(0L)
        val requestCount = AtomicInteger(0)
        val capturedRequestTimeouts = CopyOnWriteArrayList<Long?>()
        val mockEngine = MockEngine { requestData ->
            val attempt = requestCount.incrementAndGet()
            capturedRequestTimeouts += requestData.getCapabilityOrNull(HttpTimeoutCapability)?.requestTimeoutMillis
            if (attempt == 1) {
                // İlk çağrı toplam 50 sn bütçeden 30 sn tüketir -> onarım için kalan süre 20 sn.
                simulatedServerMillis.addAndGet(30_000L)
                respond(
                    content = """{ "candidates": [{ "content": { "parts": [{ "text": "{ broken json" }] } }] }""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            } else {
                respond(
                    content = """
                        {
                            "candidates": [
                                {
                                    "content": {
                                        "parts": [
                                            {
                                                "text": "{\"title\":\"Tamir Edilmiş Omlet\",\"servings\":2,\"prepTimeMinutes\":5,\"cookTimeMinutes\":10,\"usedIngredients\":[{\"name\":\"yumurta\"}],\"steps\":[{\"order\":1,\"text\":\"Pişirin.\"}]}"
                                            }
                                        ]
                                    }
                                }
                            ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        }

        val response = HttpClient(mockEngine) {
            install(HttpTimeout)
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }.use { httpClient ->
            LlmRecipeGenerator(
                apiKey = "test-api-key",
                client = httpClient,
                monotonicClockMillis = { currentTime + simulatedServerMillis.get() },
            ).generate(sampleRequest)
        }

        assertEquals("Tamir Edilmiş Omlet", response.title)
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
