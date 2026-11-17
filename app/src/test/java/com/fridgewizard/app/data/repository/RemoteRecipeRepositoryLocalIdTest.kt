package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeRequest
import com.fridgewizard.app.data.remote.RecipeApiService
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

private const val TEST_TIMEOUT_SECONDS = 30L

/**
 * [RemoteRecipeRepository] yanıt eşlemesinde yerel kimlik üretimi doğrulaması.
 *
 * Sunucudan dönen kimlik (veya eski bir sunucu sürümünün üretebileceği
 * çakışan kimlikler) yerel Room birincil anahtarı olarak kullanılmaz; her
 * başarılı çağrı yerel [IdGenerator] üzerinden bağımsız bir kimlik alır.
 */
class RemoteRecipeRepositoryLocalIdTest {

    private lateinit var server: MockWebServer
    private lateinit var api: RecipeApiService
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = OkHttpClient.Builder()
            .connectTimeout(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(RecipeApiService::class.java)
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
    fun `sunucu kimligi yerine enjekte edilen yerel kimlik kullanilir`() = runTest {
        enqueue(200, VALID_RECIPE_BODY)
        val repository = RemoteRecipeRepository(api, json, IdGenerator { "local-1" })

        val result = repository.generateRecipe(request())

        assertTrue("Expected Success but was $result", result is AppResult.Success)
        val recipe = (result as AppResult.Success).value
        assertNotEquals("rcp-1", recipe.id)
        assertEquals("local-1", recipe.id)
    }

    @Test
    fun `ayni sunucu kimligini donen ardisik basarili cagrilar farkli yerel kimlik alir`() = runTest {
        enqueue(200, VALID_RECIPE_BODY)
        enqueue(200, VALID_RECIPE_BODY)
        var n = 0
        val repository = RemoteRecipeRepository(api, json, IdGenerator { "local-${++n}" })

        val first = repository.generateRecipe(request())
        val second = repository.generateRecipe(request())

        assertTrue("Expected Success for first call but was $first", first is AppResult.Success)
        assertTrue("Expected Success for second call but was $second", second is AppResult.Success)
        val firstId = (first as AppResult.Success).value.id
        val secondId = (second as AppResult.Success).value.id
        assertNotEquals(firstId, secondId)
        assertEquals("local-1", firstId)
        assertEquals("local-2", secondId)
        assertEquals(2, n)
    }

    @Test
    fun `basarisiz sunucu yanitinda kimlik ureticisi cagrilmaz`() = runTest {
        enqueue(500, """{"error":{"code":"INTERNAL","message":"m"}}""")
        var n = 0
        val repository = RemoteRecipeRepository(api, json, IdGenerator { "local-${++n}" })

        val result = repository.generateRecipe(request())

        assertTrue("Expected Failure but was $result", result is AppResult.Failure)
        assertEquals(0, n)
    }

    private companion object {
        val VALID_RECIPE_BODY = """
            {"id":"rcp-1","title":"Pratik yumurta Tava","description":"d","language":"tr","servings":2,
             "prepTimeMinutes":10,"cookTimeMinutes":15,"totalTimeMinutes":25,
             "usedIngredients":[{"id":"ing-1","name":"yumurta","quantity":3,"unit":"adet"}],
             "missingIngredients":[],"steps":[{"order":1,"text":"Pişirin."}],
             "difficulty":"easy","cuisine":"Türk mutfağı","dietTags":[],"allergenWarnings":[],
             "safetyNotes":["Tavuk ve yumurtanın iyice piştiğinden emin olun."],
             "disclaimer":"x","ai":{"provider":"mock"}}
        """.trimIndent()
    }
}
