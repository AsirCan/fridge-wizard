package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeRequest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * İstemci zaman aşımı eşiği bilinçli olarak **cömert** (issue #94); duvar
 * saatine bağlı kısa eşik, yüklü makinede kodla ilgisi olmayan kırmızı üretir.
 *
 * Kısa tutmanın kazancı da yok: buradaki tek hata yolu testi
 * (`connection failure maps to Network error`) sunucuyu **kapatıyor** ve
 * bağlantı reddi anında döner — zaman aşımını hiç beklemez.
 */
private const val TEST_TIMEOUT_SECONDS = 30L

/**
 * Fake server ile hata eşleme davranışı (ROADMAP 13.7.1 "Repository test").
 * Yanıt gövdeleri, TestSprite koşusu №1 ile doğrulanan kontrattan alınmıştır.
 */
class RemoteRecipeRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: RemoteRecipeRepository
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = OkHttpClient.Builder()
            .connectTimeout(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(RecipeApiService::class.java)
        repository = RemoteRecipeRepository(api, ApiErrorMapper(json), IdGenerator { "local-1" })
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun request() = RecipeRequest(
        ingredients = listOf(Ingredient(id = "ing-1", name = "yumurta", quantity = 3.0)),
        language = RecipeLanguage.TURKISH,
        servings = 2,
    )

    private fun enqueue(code: Int, body: String, headers: Map<String, String> = emptyMap()) {
        val builder = MockResponse.Builder()
            .code(code)
            .addHeader("Content-Type", "application/json")
            .body(body)
        headers.forEach { (name, value) -> builder.addHeader(name, value) }
        server.enqueue(builder.build())
    }

    @Test
    fun `successful response is mapped to domain recipe`() = runTest {
        enqueue(
            200,
            """
            {"id":"rcp-1","title":"Pratik yumurta Tava","description":"d","language":"tr","servings":2,
             "prepTimeMinutes":10,"cookTimeMinutes":15,"totalTimeMinutes":25,
             "usedIngredients":[{"id":"ing-1","name":"yumurta","quantity":3,"unit":"adet"}],
             "missingIngredients":[],"steps":[{"order":1,"text":"Pişirin."}],
             "difficulty":"easy","cuisine":"Türk mutfağı","dietTags":[],"allergenWarnings":[],
             "safetyNotes":["Tavuk ve yumurtanın iyice piştiğinden emin olun."],
             "disclaimer":"x","ai":{"provider":"mock"}}
            """.trimIndent(),
        )
        val result = repository.generateRecipe(request())
        assertTrue("Expected Success but was $result", result is AppResult.Success)
        val recipe = (result as AppResult.Success).value
        assertEquals("local-1", recipe.id)
        assertEquals(RecipeLanguage.TURKISH, recipe.language)
        assertEquals(25, recipe.totalTimeMinutes)
    }

    @Test
    fun `400 with known code maps to Validation error`() = runTest {
        enqueue(400, """{"error":{"code":"UNSUPPORTED_LANGUAGE","message":"language must be tr or en"}}""")
        val result = repository.generateRecipe(request())
        assertEquals(
            AppError.Validation(ValidationCode.UNSUPPORTED_LANGUAGE),
            (result as AppResult.Failure).error,
        )
    }

    @Test
    fun `401 and 403 map to Unauthorized`() = runTest {
        enqueue(401, """{"error":{"code":"MISSING_API_KEY","message":"m"}}""")
        assertEquals(AppError.Unauthorized, (repository.generateRecipe(request()) as AppResult.Failure).error)

        enqueue(403, """{"error":{"code":"INVALID_API_KEY","message":"m"}}""")
        assertEquals(AppError.Unauthorized, (repository.generateRecipe(request()) as AppResult.Failure).error)
    }

    @Test
    fun `429 maps to RateLimited with Retry-After`() = runTest {
        enqueue(429, """{"error":{"code":"RATE_LIMITED","message":"m"}}""", headers = mapOf("Retry-After" to "30"))
        assertEquals(
            AppError.RateLimited(retryAfterSeconds = 30),
            (repository.generateRecipe(request()) as AppResult.Failure).error,
        )
    }

    @Test
    fun `429 SERVICE_CAPACITY_EXHAUSTED maps to ServiceCapacityExhausted`() = runTest {
        enqueue(
            429,
            """{"error":{"code":"SERVICE_CAPACITY_EXHAUSTED","message":"Daily service capacity exhausted."}}""",
            headers = mapOf("Retry-After" to "3600"),
        )
        assertEquals(
            AppError.ServiceCapacityExhausted,
            (repository.generateRecipe(request()) as AppResult.Failure).error,
        )
    }

    @Test
    fun `429 with unknown code still falls back to RateLimited`() = runTest {
        enqueue(429, """{"error":{"code":"FUTURE_LIMIT_CODE","message":"m"}}""", headers = mapOf("Retry-After" to "15"))
        assertEquals(
            AppError.RateLimited(retryAfterSeconds = 15),
            (repository.generateRecipe(request()) as AppResult.Failure).error,
        )
    }

    @Test
    fun `500 maps to Unknown`() = runTest {
        enqueue(500, """{"error":{"code":"INTERNAL","message":"m"}}""")
        assertTrue((repository.generateRecipe(request()) as AppResult.Failure).error is AppError.Unknown)
    }

    @Test
    fun `426 UPGRADE_REQUIRED UpdateRequired hatasina eslenir`() = runTest {
        enqueue(426, """{"error":{"code":"UPGRADE_REQUIRED","message":"Please update"}}""")
        assertEquals(
            AppError.UpdateRequired,
            (repository.generateRecipe(request()) as AppResult.Failure).error,
        )
    }

    @Test
    fun `503 FEATURE_DISABLED FeatureTemporarilyUnavailable hatasina eslenir`() = runTest {
        enqueue(503, """{"error":{"code":"FEATURE_DISABLED","message":"Feature disabled"}}""")
        assertEquals(
            AppError.FeatureTemporarilyUnavailable,
            (repository.generateRecipe(request()) as AppResult.Failure).error,
        )
    }

    @Test
    fun `malformed success body maps to InvalidResponse`() = runTest {
        enqueue(200, """{"this is": "not a recipe"""")
        assertEquals(AppError.InvalidResponse, (repository.generateRecipe(request()) as AppResult.Failure).error)
    }

    @Test
    fun `unknown recipe language in response maps to InvalidResponse`() = runTest {
        enqueue(
            200,
            """{"id":"r","title":"t","description":"d","language":"xx","servings":2,
                "prepTimeMinutes":1,"cookTimeMinutes":1}""",
        )
        assertEquals(AppError.InvalidResponse, (repository.generateRecipe(request()) as AppResult.Failure).error)
    }

    @Test
    fun `regional recipe language tags like en-US and tr-TR map to supported RecipeLanguage`() = runTest {
        enqueue(
            200,
            """
            {"id":"rcp-en","title":"Quick Omelette","description":"d","language":"en-US","servings":2,
             "prepTimeMinutes":5,"cookTimeMinutes":5,"totalTimeMinutes":10,
             "usedIngredients":[{"id":"ing-1","name":"egg","quantity":2,"unit":"piece"}],
             "missingIngredients":[],"steps":[{"order":1,"text":"Cook."}],
             "difficulty":"easy","cuisine":"International","dietTags":[],"allergenWarnings":[],
             "safetyNotes":["Ensure eggs are cooked through."],
             "disclaimer":"x","ai":{"provider":"mock"}}
            """.trimIndent(),
        )
        val enResult = repository.generateRecipe(request())
        assertTrue("Expected Success for en-US but was $enResult", enResult is AppResult.Success)
        assertEquals(RecipeLanguage.ENGLISH, (enResult as AppResult.Success).value.language)

        enqueue(
            200,
            """
            {"id":"rcp-tr","title":"Pratik Omlet","description":"d","language":"tr_TR","servings":2,
             "prepTimeMinutes":5,"cookTimeMinutes":5,"totalTimeMinutes":10,
             "usedIngredients":[{"id":"ing-1","name":"yumurta","quantity":2,"unit":"adet"}],
             "missingIngredients":[],"steps":[{"order":1,"text":"Pişirin."}],
             "difficulty":"easy","cuisine":"Türk mutfağı","dietTags":[],"allergenWarnings":[],
             "safetyNotes":["Yumurtanın iyice piştiğinden emin olun."],
             "disclaimer":"x","ai":{"provider":"mock"}}
            """.trimIndent(),
        )
        val trResult = repository.generateRecipe(request())
        assertTrue("Expected Success for tr_TR but was $trResult", trResult is AppResult.Success)
        assertEquals(RecipeLanguage.TURKISH, (trResult as AppResult.Success).value.language)
    }

    @Test
    fun `422 CONTENT_BLOCKED maps to ContentBlocked`() = runTest {
        // Issue #10: içerik güvenliği reddi kontrollü hataya çevrilir; sunucu
        // mesajı UI'a taşınmaz (sadece kod eşlenir).
        enqueue(422, """{"error":{"code":"CONTENT_BLOCKED","message":"raw server text must not leak"}}""")
        assertEquals(AppError.ContentBlocked, (repository.generateRecipe(request()) as AppResult.Failure).error)
    }

    @Test
    fun `422 with unknown code maps to InvalidResponse`() = runTest {
        enqueue(422, """{"error":{"code":"SOMETHING_ELSE","message":"m"}}""")
        assertEquals(AppError.InvalidResponse, (repository.generateRecipe(request()) as AppResult.Failure).error)
    }

    @Test
    fun `400 SUSPICIOUS_INGREDIENT_NAME maps to Validation`() = runTest {
        enqueue(400, """{"error":{"code":"SUSPICIOUS_INGREDIENT_NAME","message":"m"}}""")
        assertEquals(
            AppError.Validation(ValidationCode.SUSPICIOUS_INGREDIENT_NAME),
            (repository.generateRecipe(request()) as AppResult.Failure).error,
        )
    }

    @Test
    fun `success body with empty safetyNotes maps to InvalidResponse`() = runTest {
        // Issue #10: gıda güvenliği notları zorunludur; düşüren yanıt şema ihlalidir.
        enqueue(
            200,
            """{"id":"r","title":"t","description":"d","language":"tr","servings":2,
                "prepTimeMinutes":1,"cookTimeMinutes":1,"steps":[{"order":1,"text":"s"}],
                "safetyNotes":[]}""",
        )
        assertEquals(AppError.InvalidResponse, (repository.generateRecipe(request()) as AppResult.Failure).error)
    }

    @Test
    fun `success body missing safetyNotes maps to InvalidResponse`() = runTest {
        enqueue(
            200,
            """{"id":"r","title":"t","description":"d","language":"tr","servings":2,
                "prepTimeMinutes":1,"cookTimeMinutes":1,"steps":[{"order":1,"text":"s"}]}""",
        )
        assertEquals(AppError.InvalidResponse, (repository.generateRecipe(request()) as AppResult.Failure).error)
    }

    @Test
    fun `connection failure maps to Network error`() = runTest {
        server.close()
        val result = repository.generateRecipe(request())
        val error = (result as AppResult.Failure).error
        assertTrue("Expected Network/Timeout but was $error", error == AppError.Network || error == AppError.Timeout)
    }
}
