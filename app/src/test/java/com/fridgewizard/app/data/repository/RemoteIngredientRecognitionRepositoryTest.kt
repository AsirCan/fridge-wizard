package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.core.model.IngredientSource
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.RecipeLanguage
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
    fun `429 SERVICE_CAPACITY_EXHAUSTED maps to ServiceCapacityExhausted`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(429)
                .addHeader("Content-Type", "application/json")
                .addHeader("Retry-After", "1")
                .body("""{"error":{"code":"SERVICE_CAPACITY_EXHAUSTED","message":"Daily capacity exhausted"}}""")
                .build(),
        )

        val result = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)

        assertEquals(AppResult.failure(AppError.ServiceCapacityExhausted), result)
    }

    @Test
    fun `429 RATE_LIMITED continues to map to RateLimited`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(429)
                .addHeader("Content-Type", "application/json")
                .addHeader("Retry-After", "12")
                .body("""{"error":{"code":"RATE_LIMITED","message":"Too many requests"}}""")
                .build(),
        )

        val result = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)

        assertEquals(AppResult.failure(AppError.RateLimited(12)), result)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `malformed body maps to invalid response`() = runTest {
        enqueue(200, """{"candidates": [ {"displayName": """)

        val result = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)

        assertEquals(AppResult.failure(AppError.InvalidResponse), result)
    }

    // --- boş sonucun nedeni (issue #3) ---

    /**
     * Boş listeyi başarı olarak sunmak, kullanıcıya "buzdolabın boş" demek
     * olurdu; oysa sorun fotoğrafta. Sunucunun bildirdiği neden, kullanıcının
     * ne yapması gerektiğini söyleyen bir hataya çevrilir.
     */
    @Test
    fun `no-food outcome maps to a dedicated error`() = runTest {
        enqueue(200, """{"candidates":[],"imageRetention":"not-stored","schemaVersion":"recognition-v1","outcome":"no-food"}""")

        val result = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)

        assertEquals(AppResult.failure(AppError.NoFoodInImage), result)
    }

    @Test
    fun `unclear outcome maps to a dedicated error`() = runTest {
        enqueue(200, """{"candidates":[],"imageRetention":"not-stored","schemaVersion":"recognition-v1","outcome":"unclear"}""")

        val result = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)

        assertEquals(AppResult.failure(AppError.RecognitionUnclear), result)
    }

    /** Alanı tanımayan eski bir sunucu yanıtı çözümlenemez hale getirmemeli. */
    @Test
    fun `missing outcome field falls back to unclear`() = runTest {
        enqueue(200, """{"candidates":[],"imageRetention":"not-stored","schemaVersion":"recognition-v1"}""")

        val result = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)

        assertEquals(AppResult.failure(AppError.RecognitionUnclear), result)
    }

    // --- oturum içi görsel önbelleği (issue #3) ---

    /**
     * Her tanıma isteği ücretli bir AI çağrısıdır. Aynı fotoğraf ikinci kez
     * gönderildiğinde yeni bilgi üretilmez ama aynı para harcanır.
     */
    @Test
    fun `same image is not sent twice`() = runTest {
        enqueue(200, singleCandidateBody())

        val first = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)
        val second = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)

        assertEquals(first, second)
        assertEquals("ikinci istek sunucuya gitmemeli", 1, server.requestCount)
    }

    @Test
    fun `different image is sent again`() = runTest {
        enqueue(200, singleCandidateBody())
        enqueue(200, singleCandidateBody())

        repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)
        repository.recognize("d29ybGQ=", RecipeLanguage.TURKISH)

        assertEquals(2, server.requestCount)
    }

    /** Aynı fotoğraf farklı dilde farklı görünen adlar döndürür. */
    @Test
    fun `same image in another language is sent again`() = runTest {
        enqueue(200, singleCandidateBody())
        enqueue(200, singleCandidateBody())

        repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)
        repository.recognize("aGVsbG8=", RecipeLanguage.ENGLISH)

        assertEquals(2, server.requestCount)
    }

    /**
     * Geçici bir kesinti kalıcı bir hataya dönüşmemeli: ağ hatası önbelleğe
     * girmez, kullanıcı tekrar denediğinde istek gerçekten gider.
     */
    @Test
    fun `transport failure is not cached`() = runTest {
        enqueue(500, """{"error":{"code":"INTERNAL_ERROR","message":"boom"}}""")
        enqueue(200, singleCandidateBody())

        val failed = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)
        val retried = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)

        assertTrue(failed is AppResult.Failure)
        assertTrue(retried is AppResult.Success)
        assertEquals(2, server.requestCount)
    }

    /**
     * 429 `SERVICE_CAPACITY_EXHAUSTED` sonucu oturum içi önbelleğe yazılmaz:
     * aynı görselle sonraki çağrı sunucuya yeniden gider (issue #232).
     */
    @Test
    fun `429 SERVICE_CAPACITY_EXHAUSTED is not cached`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(429)
                .addHeader("Content-Type", "application/json")
                .addHeader("Retry-After", "60")
                .body("""{"error":{"code":"SERVICE_CAPACITY_EXHAUSTED","message":"Daily capacity exhausted"}}""")
                .build(),
        )
        enqueue(200, singleCandidateBody())

        val failed = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)
        val retried = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)

        assertEquals(AppResult.failure(AppError.ServiceCapacityExhausted), failed)
        assertTrue(retried is AppResult.Success)
        assertEquals("429 SERVICE_CAPACITY_EXHAUSTED önbelleğe yazılmamalı", 2, server.requestCount)
    }

    /** Boş sonuç da önbelleğe girer: aynı duvar fotoğrafı ikinci kez para harcamamalı. */
    @Test
    fun `empty result is cached too`() = runTest {
        enqueue(200, """{"candidates":[],"imageRetention":"not-stored","schemaVersion":"recognition-v1","outcome":"no-food"}""")

        repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)
        val second = repository.recognize("aGVsbG8=", RecipeLanguage.TURKISH)

        assertEquals(AppResult.failure(AppError.NoFoodInImage), second)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `cache evicts the oldest image`() = runTest {
        val small = RemoteIngredientRecognitionRepository(api, ApiErrorMapper(json), maxCachedImages = 1)
        enqueue(200, singleCandidateBody())
        enqueue(200, singleCandidateBody())
        enqueue(200, singleCandidateBody())

        small.recognize("aW1hZ2Ux", RecipeLanguage.TURKISH)
        small.recognize("aW1hZ2Uy", RecipeLanguage.TURKISH)
        small.recognize("aW1hZ2Ux", RecipeLanguage.TURKISH)

        assertEquals("ilk gorsel dusmus olmali", 3, server.requestCount)
    }

    private fun singleCandidateBody(): String =
        """{"candidates":[{"ingredientId":"ing-tomato","displayName":"domates","rawName":"tomato",
           "category":"vegetable","confidence":0.9,"lowConfidence":false,
           "source":"image","userVerified":false}],
           "imageRetention":"not-stored","schemaVersion":"recognition-v1","outcome":"ok"}"""
}
