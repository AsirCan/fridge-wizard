package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.shared.contract.ValidationCode
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Gerekçesi `RemoteIngredientRecognitionRepositoryTest` ile aynı (issue #94). */
private const val TEST_TIMEOUT_SECONDS = 30L

/**
 * Bağlantıdan içe aktarma istemcisinin sözleşme davranışı (issue #150,
 * ADR-0023).
 */
class RemoteRecipeImportRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: RemoteRecipeImportRepository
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
        repository = RemoteRecipeImportRepository(api, ApiErrorMapper(json))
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
    fun `ayristirilan tarif alanlariyla birlikte donuyor`() = runTest {
        enqueue(
            200,
            """
            {"title":"Fırında Tavuk","sourceUrl":"https://ornek.com/tarif",
             "description":"Kolay akşam yemeği","imageUrl":"https://ornek.com/a.jpg",
             "servings":4,"prepTimeMinutes":15,"cookTimeMinutes":45,"totalTimeMinutes":60,
             "ingredients":["2 adet tavuk but","1 su bardağı yoğurt"],
             "steps":["Fırını ısıtın.","Tavukları dizin."]}
            """.trimIndent(),
        )

        val result = repository.import("https://ornek.com/tarif")

        assertTrue(result is AppResult.Success)
        val recipe = (result as AppResult.Success).value
        assertEquals("Fırında Tavuk", recipe.title)
        assertEquals("https://ornek.com/tarif", recipe.sourceUrl)
        assertEquals(4, recipe.servings)
        assertEquals(60, recipe.totalTimeMinutes)
        assertEquals(listOf("2 adet tavuk but", "1 su bardağı yoğurt"), recipe.ingredients)
        assertEquals(2, recipe.steps.size)
    }

    /**
     * Malzemeler **dize** kalıyor; kanonik birime çevirme önizleme adımında,
     * kullanıcının düzeltebileceği yerde (ADR-0023). Bu test o kararı
     * sabitliyor: bir gün burada ayrıştırma yapılırsa kırılır.
     */
    @Test
    fun `malzemeler ham dize olarak tasiniyor`() = runTest {
        enqueue(
            200,
            """
            {"title":"Kek","sourceUrl":"https://ornek.com/kek",
             "ingredients":["2 su bardağı un"],"steps":[]}
            """.trimIndent(),
        )

        val result = repository.import("https://ornek.com/kek")

        assertEquals(
            listOf("2 su bardağı un"),
            (result as AppResult.Success).value.ingredients,
        )
    }

    /**
     * Sayfa ayrıştırmasının sık artığı: yalnız boşluk taşıyan `<li>`.
     * Önizlemede boş satır göstermek, kullanıcıya silmesi gereken bir şey
     * vermek olurdu.
     */
    @Test
    fun `bos malzeme ve adim satirlari eleniyor`() = runTest {
        enqueue(
            200,
            """
            {"title":"Kek","sourceUrl":"https://ornek.com/kek",
             "ingredients":["  ","2 yumurta",""],"steps":["","  Karıştırın.  "]}
            """.trimIndent(),
        )

        val recipe = (repository.import("https://ornek.com/kek") as AppResult.Success).value

        assertEquals(listOf("2 yumurta"), recipe.ingredients)
        assertEquals(listOf("Karıştırın."), recipe.steps)
    }

    /**
     * Sayfada yazmayan alan **uydurulmuyor**: porsiyon yoksa `null` kalıyor ki
     * önizleme kullanıcıdan istesin. `0` ya da `4` yazmak, olmayan bir bilgiyi
     * varmış gibi göstermek olurdu.
     */
    @Test
    fun `eksik ve anlamsiz alanlar null kaliyor`() = runTest {
        enqueue(
            200,
            """
            {"title":"Çorba","sourceUrl":"https://ornek.com/corba",
             "description":"   ","servings":0,"ingredients":[],"steps":[]}
            """.trimIndent(),
        )

        val recipe = (repository.import("https://ornek.com/corba") as AppResult.Success).value

        assertNull("boş açıklama null'a çevrilmeli", recipe.description)
        assertNull("porsiyon 0 anlamlı değil", recipe.servings)
        assertNull(recipe.prepTimeMinutes)
        assertNull(recipe.imageUrl)
    }

    /**
     * 422 `NO_RECIPE_FOUND` bu ayrım yapılmadan önce `InvalidResponse`'a
     * düşüyordu: sunucu "bu sayfada tarif yok" derken kullanıcı "sunucudan
     * geçersiz yanıt geldi" görürdü. İkisi farklı eylem öneriyor.
     */
    @Test
    fun `tarif verisi olmayan sayfa NoRecipeAtLink donuyor`() = runTest {
        enqueue(
            422,
            """{"error":{"code":"NO_RECIPE_FOUND","message":"No structured recipe data found."}}""",
        )

        val result = repository.import("https://ornek.com/blog")

        assertEquals(AppError.NoRecipeAtLink, (result as AppResult.Failure).error)
    }

    /**
     * Sayfanın **hiç okunamadığı** üç hâl ayrı hatalara eşlenmeli.
     *
     * Ölçüldü (8 Eyl 2026, canlı sunucu): 403, 404, 500, 429 ve gerçekten ölü
     * bir bağlantı, beşi de kullanıcıya *"bu sayfa tarifini okunabilir biçimde
     * yayımlamıyor"* diyordu — beşinde de sayfa okunmamıştı. Kullanıcının
     * yapabileceği şey üçünde farklı: başka site denemek / bağlantıyı kontrol
     * etmek / sonra tekrar denemek.
     */
    @Test
    fun `ulasilamayan sayfa uc ayri hataya eslenir`() = runTest {
        mapOf(
            "IMPORT_REFUSED_BY_SITE" to AppError.ImportRefusedBySite,
            "IMPORT_PAGE_NOT_FOUND" to AppError.ImportPageNotFound,
            "IMPORT_SITE_ERROR" to AppError.ImportSiteError,
        ).forEach { (code, expected) ->
            enqueue(422, """{"error":{"code":"$code","message":"x"}}""")

            val result = repository.import("https://ornek.com/tarif")

            assertEquals("kod: $code", expected, (result as AppResult.Failure).error)
        }
    }

    /** 422'nin diğer anlamı bozulmamalı (issue #10). */
    @Test
    fun `icerik reddi ContentBlocked kalmaya devam ediyor`() = runTest {
        enqueue(
            422,
            """{"error":{"code":"CONTENT_BLOCKED","message":"blocked"}}""",
        )

        val result = repository.import("https://ornek.com/x")

        assertEquals(AppError.ContentBlocked, (result as AppResult.Failure).error)
    }

    @Test
    fun `sunucunun reddettigi adres dogrulama hatasina esleniyor`() = runTest {
        enqueue(
            400,
            """{"error":{"code":"INVALID_IMPORT_URL","message":"This link is not supported."}}""",
        )

        val result = repository.import("https://ornek.com/x")

        assertEquals(
            AppError.Validation(ValidationCode.INVALID_IMPORT_URL),
            (result as AppResult.Failure).error,
        )
    }

    /**
     * İstemci elemesi **kotayı** koruyor, sunucunun SSRF korumasını tekrar
     * etmiyor: paylaşım menüsü (`ACTION_SEND`) bağlandığında herhangi bir
     * uygulama bize metin gönderebilir ve her metnin bir sunucu çağrısına
     * dönmesi, üçüncü bir uygulamanın kullanıcının kotasını harcatması demekti.
     *
     * Ölçülen: reddedilen girdiler için sunucuya **hiç istek gitmiyor**.
     */
    @Test
    fun `adres olmayan girdi sunucuya hic gitmiyor`() = runTest {
        listOf("", "   ", "merhaba", "ftp://ornek.com/a", "about:blank", "https://")
            .forEach { input ->
                val result = repository.import(input)

                assertEquals(
                    "reddedilmesi beklenen girdi: '$input'",
                    AppError.Validation(ValidationCode.INVALID_IMPORT_URL),
                    (result as AppResult.Failure).error,
                )
            }

        assertEquals("sunucuya istek gitmemeliydi", 0, server.requestCount)
    }

    /**
     * Eleme bilerek **dar**: hangi sitenin tarif yayımladığına karar vermek
     * istemcinin işi değil. Çalışan bir bağlantıyı yanlışlıkla reddetmek,
     * sunucuya boşuna gitmekten kötü bir deneyim olurdu.
     */
    @Test
    fun `sira disi ama gecerli adresler elenmeden gonderiliyor`() = runTest {
        enqueue(200, """{"title":"T","sourceUrl":"http://a.b/c","ingredients":[],"steps":[]}""")

        val result = repository.import("  http://a.b/c?utm=1#bolum  ")

        assertTrue("kırpılmış geçerli adres kabul edilmeliydi", result is AppResult.Success)
        assertEquals(1, server.requestCount)
    }

    /**
     * Şema başlığı zorunlu kılıyor ama `""` şemayı geçer. Başlıksız bir tarif
     * önizlemede gösterilemez ve kaydedilirse listede adsız bir satır bırakır.
     */
    @Test
    fun `bos baslikli yanit NoRecipeAtLink sayiliyor`() = runTest {
        enqueue(200, """{"title":"   ","sourceUrl":"https://a.b/c","ingredients":[],"steps":[]}""")

        val result = repository.import("https://a.b/c")

        assertEquals(AppError.NoRecipeAtLink, (result as AppResult.Failure).error)
    }

    /**
     * Uç nokta sunucuda **varsayılan olarak kapalı** ve kapalıyken 404 dönüyor.
     * İstemci bunu özel olarak ele almıyor: kapalı bir uç nokta, olmayan bir
     * uç noktadan ayırt edilemez.
     */
    @Test
    fun `uc nokta kapaliyken bilinmeyen hata donuyor`() = runTest {
        enqueue(404, """{"error":{"code":"NOT_FOUND","message":"not found"}}""")

        val result = repository.import("https://a.b/c")

        assertTrue((result as AppResult.Failure).error is AppError.Unknown)
    }
}
