package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeStep
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.shared.contract.ReportReason
import com.fridgewizard.shared.contract.ReportRequestLimits
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.shared.measurement.MeasurementUnit
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

private const val REPORT_TEST_TIMEOUT_SECONDS = 30L

/**
 * AI içerik bildirimi uzak istemcisinin (`POST /api/v1/reports`) sözleşme ve
 * gizlilik testleri (issue #235, ADR-0025).
 */
class RemoteRecipeReportRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: RemoteRecipeReportRepository
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = OkHttpClient.Builder()
            .connectTimeout(REPORT_TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(REPORT_TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(RecipeApiService::class.java)
        repository = RemoteRecipeReportRepository(api, ApiErrorMapper(json))
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun enqueue(code: Int, body: String, retryAfter: String? = null) {
        val builder = MockResponse.Builder()
            .code(code)
            .addHeader("Content-Type", "application/json")
            .body(body)
        if (retryAfter != null) {
            builder.addHeader("Retry-After", retryAfter)
        }
        server.enqueue(builder.build())
    }

    private fun sampleAiRecipe(
        promptVersion: String? = "prompt-v2",
        schemaVersion: String? = "1.0",
    ): Recipe = Recipe(
        id = "rcp-ai-42",
        title = "Fıstıklı Noodle",
        description = "Hızlı sebzeli noodle",
        language = RecipeLanguage.TURKISH,
        servings = 2,
        prepTimeMinutes = 10,
        cookTimeMinutes = 15,
        usedIngredients = listOf(
            RecipeIngredient("i1", "Erişte", 200.0, MeasurementUnit.GRAM),
        ),
        missingIngredients = listOf(
            RecipeIngredient("i2", "Yer fıstığı", 30.0, MeasurementUnit.GRAM),
        ),
        steps = listOf(
            RecipeStep(2, "Sos ile harmanlayın."),
            RecipeStep(1, "Erişteyi haşlayın."),
        ),
        difficulty = "easy",
        cuisine = "Asya",
        dietTags = listOf("vegan"),
        allergenWarnings = listOf("Susam içerebilir"),
        safetyNotes = listOf("Sıcak servis edin."),
        promptVersion = promptVersion,
        schemaVersion = schemaVersion,
    )

    @Test
    fun `202 kabul yaniti reportId doner ve yalniz ADR-0025 alanlari gonderilir`() = runTest {
        enqueue(202, """{"reportId":"rpt-123","status":"accepted"}""")

        val result = repository.report(
            recipe = sampleAiRecipe(),
            reason = ReportReason.WRONG_ALLERGEN,
            comment = "  Yer fıstığı uyarısı eksik.  ",
        )

        assertEquals(AppResult.success("rpt-123"), result)

        val recorded = server.takeRequest()
        assertEquals("/api/v1/reports", recorded.url.encodedPath)
        assertEquals("POST", recorded.method)

        val payload = json.parseToJsonElement(recorded.body!!.utf8()).jsonObject
        assertEquals(
            setOf("reason", "comment", "promptVersion", "schemaVersion", "language", "recipe"),
            payload.keys,
        )
        assertEquals("WRONG_ALLERGEN", payload["reason"]?.jsonPrimitive?.content)
        assertEquals("Yer fıstığı uyarısı eksik.", payload["comment"]?.jsonPrimitive?.content)
        assertEquals("prompt-v2", payload["promptVersion"]?.jsonPrimitive?.content)
        assertEquals("1.0", payload["schemaVersion"]?.jsonPrimitive?.content)
        assertEquals("tr", payload["language"]?.jsonPrimitive?.content)

        val recipeJson = payload["recipe"]!!.jsonObject
        assertEquals(
            setOf("title", "description", "ingredients", "steps", "allergenWarnings"),
            recipeJson.keys,
        )
        assertEquals("Fıstıklı Noodle", recipeJson["title"]?.jsonPrimitive?.content)
        assertEquals(
            listOf("Erişte", "Yer fıstığı"),
            recipeJson["ingredients"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content },
        )
        assertEquals(
            listOf("Erişteyi haşlayın.", "Sos ile harmanlayın."),
            recipeJson["steps"]!!.jsonArray.map { it.jsonPrimitive.content },
        )

        // Gizlilik: kullanıcı kimliği, diyet/mutfak tercihleri, güvenlik notları veya yerel id yok.
        val rawBody = recorded.body!!.utf8()
        assertFalse(rawBody.contains("dietTags"))
        assertFalse(rawBody.contains("cuisine"))
        assertFalse(rawBody.contains("allergens\""))
        assertFalse(rawBody.contains("userId"))
        assertFalse(rawBody.contains("accountId"))
        assertFalse(rawBody.contains("subject"))
        assertFalse(rawBody.contains("rcp-ai-42"))
    }

    @Test
    fun `promptVersion ve schemaVersion yoksa sozlesmenin kabul ettigi unknown gonderilir`() = runTest {
        enqueue(202, """{"reportId":"rpt-fallback","status":"accepted"}""")

        val result = repository.report(
            recipe = sampleAiRecipe(promptVersion = null, schemaVersion = null),
            reason = ReportReason.INCORRECT,
            comment = "   ",
        )

        assertTrue(result is AppResult.Success)
        val payload = json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        assertEquals(
            RemoteRecipeReportRepository.UNKNOWN_VERSION,
            payload["promptVersion"]?.jsonPrimitive?.content,
        )
        assertEquals(
            RemoteRecipeReportRepository.UNKNOWN_VERSION,
            payload["schemaVersion"]?.jsonPrimitive?.content,
        )
        assertNull("boş yorum null gönderilmeli", payload["comment"])
    }

    @Test
    fun `500 karakteri asan yorum sinira kirpilarak gonderilir`() = runTest {
        enqueue(202, """{"reportId":"rpt-trim","status":"accepted"}""")
        val longComment = "a".repeat(ReportRequestLimits.MAX_COMMENT_LENGTH + 120)

        repository.report(sampleAiRecipe(), ReportReason.OTHER, longComment)

        val payload = json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        assertEquals(
            ReportRequestLimits.MAX_COMMENT_LENGTH,
            payload["comment"]?.jsonPrimitive?.content?.length,
        )
    }

    @Test
    fun `429 yaniti RateLimited hatasina eslenir`() = runTest {
        enqueue(
            429,
            """{"error":{"code":"RATE_LIMITED","message":"Too many reports"}}""",
            retryAfter = "3600",
        )

        val result = repository.report(sampleAiRecipe(), ReportReason.HARMFUL, null)

        assertEquals(AppError.RateLimited(3600), (result as AppResult.Failure).error)
    }

    @Test
    fun `400 dogrulama hatasi Validation olarak doner`() = runTest {
        enqueue(
            400,
            """{"error":{"code":"INVALID_REPORT_REASON","message":"invalid"}}""",
        )

        val result = repository.report(sampleAiRecipe(), ReportReason.OTHER, null)

        assertEquals(
            AppError.Validation(ValidationCode.INVALID_REPORT_REASON),
            (result as AppResult.Failure).error,
        )
    }

    @Test
    fun `500 sunucu hatasi Unknown olarak doner`() = runTest {
        enqueue(500, """{"error":{"code":"INTERNAL_ERROR","message":"boom"}}""")

        val result = repository.report(sampleAiRecipe(), ReportReason.INAPPROPRIATE, null)

        assertTrue((result as AppResult.Failure).error is AppError.Unknown)
    }

    @Test
    fun `bos baslikli tarif sunucuya hic gitmeden reddedilir`() = runTest {
        val result = repository.report(
            recipe = sampleAiRecipe().copy(title = "   "),
            reason = ReportReason.INCORRECT,
            comment = null,
        )

        assertEquals(
            AppError.Validation(ValidationCode.INVALID_REPORT_PAYLOAD),
            (result as AppResult.Failure).error,
        )
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `413 yaniti Unknown yerine PayloadTooLarge hatasina eslenir`() = runTest {
        enqueue(
            413,
            """{"error":{"code":"PAYLOAD_TOO_LARGE","message":"Request body exceeds the allowed size."}}""",
        )

        val result = repository.report(sampleAiRecipe(), ReportReason.INCORRECT, null)

        assertEquals(AppError.PayloadTooLarge, (result as AppResult.Failure).error)
    }

    @Test
    fun `yalniz kontrol karakterlerinden olusan satirlar temizlenir ve bos alan sunucuya gitmez`() = runTest {
        enqueue(202, """{"reportId":"rpt-sanitized","status":"accepted"}""")
        val dirtyRecipe = sampleAiRecipe(promptVersion = "\u0000\u0007\u001F", schemaVersion = "1.0\u0000").copy(
            title = "Fıstıklı\u0000 Noodle\u0007",
            description = "Açıklama\u0008 metni",
            usedIngredients = listOf(
                RecipeIngredient("i1", "\u0000\u0001\u001F", 10.0, MeasurementUnit.GRAM),
                RecipeIngredient("i2", "Tuz\u0007", 5.0, MeasurementUnit.GRAM),
            ),
            missingIngredients = emptyList(),
            steps = listOf(
                RecipeStep(1, "\u0000\u0007\u007F"),
                RecipeStep(2, "Karıştırın\u0000."),
            ),
            allergenWarnings = listOf("\u0001\u0002", "Susam\u0007"),
        )

        val result = repository.report(
            recipe = dirtyRecipe,
            reason = ReportReason.INCORRECT,
            comment = "\u0000\u0007\u001F",
        )

        assertEquals(AppResult.success("rpt-sanitized"), result)
        val payload = json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        assertEquals(RemoteRecipeReportRepository.UNKNOWN_VERSION, payload["promptVersion"]?.jsonPrimitive?.content)
        assertEquals("1.0", payload["schemaVersion"]?.jsonPrimitive?.content)
        assertNull("yalnız kontrol karakterinden oluşan yorum null gönderilmeli", payload["comment"])

        val recipeJson = payload["recipe"]!!.jsonObject
        assertEquals("Fıstıklı Noodle", recipeJson["title"]?.jsonPrimitive?.content)
        assertEquals("Açıklama metni", recipeJson["description"]?.jsonPrimitive?.content)
        assertEquals(
            listOf("Tuz"),
            recipeJson["ingredients"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content },
        )
        assertEquals(
            listOf("Karıştırın."),
            recipeJson["steps"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
        assertEquals(
            listOf("Susam"),
            recipeJson["allergenWarnings"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
    }

    @Test
    fun `yalniz kontrol karakterlerinden olusan baslik sunucuya gitmeden reddedilir`() = runTest {
        val result = repository.report(
            recipe = sampleAiRecipe().copy(title = "\u0000\u0007\u001F"),
            reason = ReportReason.INCORRECT,
            comment = null,
        )

        assertEquals(
            AppError.Validation(ValidationCode.INVALID_REPORT_PAYLOAD),
            (result as AppResult.Failure).error,
        )
        assertEquals(0, server.requestCount)
    }
}
