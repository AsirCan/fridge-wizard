package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.domain.model.IngredientSource
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.domain.model.RecipeLanguage
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * İstemci zaman aşımı eşiği bilinçli olarak **cömert** (issue #94).
 *
 * Bu dosyadaki testlerin hiçbiri zaman aşımı senaryosu koşmuyor; hepsi bir
 * yanıt kuyruğa alıyor. Eşiğin tek işi "yanıt hiç gelmezse test sonsuza kadar
 * asılmasın" güvenliği — dolayısıyla kısa tutmanın hiçbir kazancı yok.
 *
 * Eskiden 500 ms'ti. Hiçbir testi hızlandırmıyordu ama makine yüklüyken
 * (`assembleRelease` ve cihaz testleriyle eşzamanlı koşu) rastgele kırılma
 * üretiyordu: 11 Ağu 2026'da düşen bu test, bir toolchain yükseltmesinin
 * regresyonu sanıldı. Titrek testin asıl maliyeti kendi kırmızısı değil,
 * gerçek bir kanıtı okunamaz hâle getirmesi.
 *
 * Gerçek bir zaman aşımı davranışı test edilecekse kendi kısa eşikli
 * istemcisiyle, ayrı bir testte kurulmalı — paylaşılan istemciye dönmemeli.
 */
private const val TEST_TIMEOUT_SECONDS = 30L

/** Tanıma kontratının hata eşleme ve alan dönüşüm davranışı. */
class RemoteIngredientRecognitionRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: RemoteIngredientRecognitionRepository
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
        repository = RemoteIngredientRecognitionRepository(api, ApiErrorMapper(json))
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun enqueue(code: Int, body: String) {
        server.enqueue(
            MockResponse.Builder()
                .code(code)
                .addHeader("Content-Type", "application/json")
                .body(body)
                .build(),
        )
    }

    @Test
    fun `candidates are mapped to unverified image-sourced ingredients`() = runTest {
        enqueue(
            200,
            """
            {"candidates":[
              {"ingredientId":"ing-tomato","displayName":"domates","rawName":"tomato",
               "category":"vegetable","confidence":0.94,"lowConfidence":false,
               "estimatedQuantity":2,"estimatedUnit":"adet","source":"image","userVerified":false},
              {"ingredientId":"ing-parsley","displayName":"maydanoz","rawName":"parsley",
               "category":"herb","confidence":0.42,"lowConfidence":true,
               "estimatedQuantity":null,"estimatedUnit":null,"source":"image","userVerified":false}
            ],"imageRetention":"not-stored","schemaVersion":"recognition-v1"}
            """.trimIndent(),
        )

        val result = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)

        assertTrue(result is AppResult.Success)
        val candidates = (result as AppResult.Success).value
        assertEquals(2, candidates.size)

        val tomato = candidates.first()
        assertEquals("ing-tomato", tomato.id)
        assertEquals("domates", tomato.name)
        assertEquals(2.0, tomato.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.PIECE, tomato.unit)
        assertEquals(IngredientSource.IMAGE, tomato.source)
        assertFalse(tomato.userVerified)
        assertFalse(tomato.isLowConfidence)

        val parsley = candidates.last()
        assertTrue(parsley.isLowConfidence)
    }

    @Test
    fun `missing image code maps to validation error`() = runTest {
        enqueue(400, """{"error":{"code":"MISSING_IMAGE","message":"imageBase64 is required."}}""")

        val result = repository.recognize("", RecipeLanguage.TURKISH)

        assertEquals(
            AppResult.failure(AppError.Validation(ValidationCode.MISSING_IMAGE)),
            result,
        )
    }

    @Test
    fun `invalid base64 code maps to validation error`() = runTest {
        enqueue(400, """{"error":{"code":"INVALID_BASE64","message":"bad data"}}""")

        val result = repository.recognize("!!!", RecipeLanguage.TURKISH)

        assertEquals(
            AppResult.failure(AppError.Validation(ValidationCode.INVALID_BASE64)),
            result,
        )
    }

    @Test
    fun `auth errors map to unauthorized`() = runTest {
        enqueue(401, """{"error":{"code":"MISSING_API_KEY","message":"key required"}}""")

        val result = repository.recognize("aGVsbG8=", RecipeLanguage.ENGLISH)

        assertEquals(AppResult.failure(AppError.Unauthorized), result)
    }

    @Test
    fun `malformed body maps to invalid response`() = runTest {
        enqueue(200, """{"candidates": [ {"displayName": """)

        val result = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)

        assertEquals(AppResult.failure(AppError.InvalidResponse), result)
    }
}
