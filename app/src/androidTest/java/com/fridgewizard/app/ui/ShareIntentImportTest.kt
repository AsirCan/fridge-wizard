package com.fridgewizard.app.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.BuildConfig
import com.fridgewizard.app.MainActivity
import java.util.concurrent.TimeUnit
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Sistem Paylaş menüsünden (`ACTION_SEND`, `text/plain`) tarif bağlantısı içe
 * aktarma akışının cihaz üzerindeki doğrulaması (issue #195, ADR-0014 Karar 7).
 *
 * JVM tarafındaki testler adres ayıklayıcıyı (`IncomingShareParser`), rota
 * argümanlarını ve `ImportPreviewViewModel`'i ayrı ayrı doğrular; burada
 * doğrulanan şey **gerçek `MainActivity` (`launchMode="singleTask"`) + gerçek
 * `Intent` (`onCreate` / `onNewIntent`) + sentezlenen geri yığınıdır**
 * (`IngredientsRoute` → `SavedRecipesRoute` → `ImportPreviewRoute`).
 *
 * Sunucu cihaz içinde `8090` portunda (`MockWebServer`) ayağa kaldırılır:
 * paylaşım niyetiyle önizleme ekranı açıldığında ve ekran yeniden
 * yaratıldığında sunucuya **hiçbir otomatik istek gitmediği**
 * (`takeRequest` penceresi + `backend.requestCount == 0`), kullanıcı "Getir"e
 * bastığında ise isteğin `/api/v1/recipes/import` uç noktasına gerçekten
 * ulaştığı (olumlu kontrol) doğrudan ölçülür (ADR-0014 Karar 7, ADR-0018,
 * ADR-0023 Karar 4).
 *
 * Bilinen sınırlar:
 * - Tanıtım yolu cihazda yalnız temiz kurulumdaki ilk testte koşar ("Atla"
 *   bayrağı DataStore'da kalıcıdır); tanıtım sırasında gelen paylaşım
 *   `IncomingShareNavigationTest` (JVM) ile sabitlenir.
 * - `Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` (Son Uygulamalar / Recents
 *   ekranından dönüş) cihaz testinde güvenilir biçimde üretilemez; bu bayrak
 *   altında niyetin yeniden tüketilmemesi koşulu birim testiyle
 *   (`IncomingShareParser`) ve cihaz üzerinde elle doğrulanır.
 */
@RunWith(AndroidJUnit4::class)
class ShareIntentImportTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var backend: MockWebServer

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun startBackend() {
        val port = BuildConfig.API_BASE_URL.toHttpUrl().port
        backend = MockWebServer()
        backend.start(port)
        // Kuyrukta hazır yanıt bulunur: beklenmeyen bir otomatik istek gelirse
        // QueueDispatcher boş kuyrukta bloklanmadan yanıt döner ve takeRequest
        // isteği hemen yakalar; olumlu kontrol testi de aynı yanıtı tüketir.
        enqueueImportResponse()
    }

    @After
    fun stopBackend() {
        backend.close()
    }

    private fun enqueueImportResponse() {
        backend.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "application/json")
                .body(
                    """
                    {
                      "title": "Fırında Tavuk",
                      "sourceUrl": "$FIRST_URL",
                      "ingredients": ["2 adet tavuk but"],
                      "steps": ["Fırını ısıtın."]
                    }
                    """.trimIndent(),
                )
                .build(),
        )
    }

    /**
     * Compose boşta kaldıktan sonra kısa bir pencere boyunca (`takeRequest`)
     * sunucuya gecikmeli bir otomatik istek düşmediğini ve toplam istek
     * sayısının sıfır kaldığını doğrular.
     */
    private fun assertNoAutomaticRequest(message: String) {
        composeRule.waitForIdle()
        val unexpected = backend.takeRequest(NO_REQUEST_WINDOW_MILLIS, TimeUnit.MILLISECONDS)
        assertNull(
            "$message (beklenmeyen istek: ${unexpected?.method} ${unexpected?.url?.encodedPath})",
            unexpected,
        )
        assertEquals(message, 0, backend.requestCount)
    }

    private fun shareTextIntent(sharedText: String): Intent =
        Intent(Intent.ACTION_SEND)
            .setClass(context, MainActivity::class.java)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, sharedText)

    private fun isDisplayed(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /**
     * Ekranda tek bir `import_url_field` düğümü varken düzenlenen metni okur.
     *
     * Gezinme geçiş animasyonu sırasında çıkan ve giren iki önizleme ekranı kısa
     * süre aynı anda semantik ağaçta bulunabilir; `nodes.size == 1` koşulu
     * geçiş tamamlanana kadar `null` döndürerek `waitUntil` içinde çoklu düğüm
     * hatasını önler.
     */
    private fun currentUrlFieldValue(): String? {
        val nodes = composeRule.onAllNodesWithTag("import_url_field").fetchSemanticsNodes()
        if (nodes.size != 1) return null
        return nodes.single().config.getOrNull(SemanticsProperties.EditableText)?.text
    }

    /**
     * Tanıtım (issue #22) temiz kurulumda ana akışın önünde durur; "Atla"
     * bayrağı DataStore'a yazıldığı için koşum sırasından bağımsız çalışır.
     *
     * `NavigationResilienceTest`'ten farkı: `MainActivity` bir `ACTION_SEND`
     * niyetiyle başlatıldığında, tanıtım açıkken gelen paylaşım bekleyen
     * paylaşım olarak tutulur ve "Atla" ile `MAIN` akışına geçildiğinde
     * tüketilerek doğrudan önizleme ekranını (`import_url_field`) açar; tanıtım
     * daha önce tamamlanmışsa önizleme doğrudan açılır (ADR-0014 Karar 7).
     */
    private fun skipOnboardingIfShown() {
        composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
            isDisplayed("onboarding_skip_button") || isDisplayed("import_url_field")
        }
        if (isDisplayed("onboarding_skip_button")) {
            composeRule.onNodeWithTag("onboarding_skip_button").performClick()
        }
        composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
            isDisplayed("import_url_field") && currentUrlFieldValue() != null
        }
    }

    private fun awaitSavedRecipesScreen() {
        composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
            isDisplayed("import_from_link_button") && !isDisplayed("import_url_field")
        }
    }

    private fun awaitIngredientsScreen() {
        composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
            isDisplayed("continue_button") && !isDisplayed("import_from_link_button")
        }
    }

    /**
     * Sistem Paylaş menüsü (`ACTION_SEND`, `text/plain`) sorgusunda
     * `MainActivity` yer almalı.
     *
     * Manifest'te `android.intent.category.DEFAULT` eksik olsaydı `setClass`
     * kullanan açık niyetli testler yeşil kalır ama sistem Paylaş menüsü
     * uygulamayı hiç listelemezdi; paket sorgusu ve `MATCH_DEFAULT_ONLY`
     * bu ayrımı yakalar.
     */
    @Test
    fun paylasMenusuKaydiMainActivityyiCozumler() {
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .setPackage(context.packageName)

        val resolved = context.packageManager
            .queryIntentActivities(intent, 0)
            .map { it.activityInfo.name }
        assertTrue(
            "MainActivity ACTION_SEND text/plain sorgusunda bulunmalı; bulunanlar: $resolved",
            MainActivity::class.java.name in resolved,
        )

        val resolvedWithDefaultCategory = context.packageManager
            .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.name }
        assertTrue(
            "MainActivity CATEGORY_DEFAULT (MATCH_DEFAULT_ONLY) ile de çözümlenmeli; " +
                "bulunanlar: $resolvedWithDefaultCategory",
            MainActivity::class.java.name in resolvedWithDefaultCategory,
        )
    }

    /**
     * Gürültülü paylaşım metninden yalnız bağlantı ayıklanır, önizleme ekranı
     * adres alanı dolu olarak açılır ve kullanıcı "Getir"e basmadan sunucuya
     * hiçbir istek gönderilmez (ADR-0014 Karar 7, ADR-0023 Karar 4).
     */
    @Test
    fun paylasilanMetindenAdresAyiklanirVeOtomatikIstekAtilmaz() {
        ActivityScenario.launch<MainActivity>(shareTextIntent(SHARED_TEXT_WITH_FIRST_URL)).use {
            skipOnboardingIfShown()

            composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
                currentUrlFieldValue() == FIRST_URL
            }
            composeRule.onNodeWithTag("import_url_field").assertIsDisplayed()
            composeRule.onNodeWithTag("import_button").assertIsDisplayed()
            composeRule.onAllNodesWithTag("import_shared_without_url_notice").assertCountEquals(0)
            assertEquals(FIRST_URL, currentUrlFieldValue())
            assertNoAutomaticRequest("Paylaşım açılışında otomatik getirme isteği atılmamalı")
        }
    }

    /**
     * Olumlu kontrol: paylaşımla açılan önizlemede başlangıçta sunucuya istek
     * gitmez (`requestCount == 0`); kullanıcı "Getir" (`import_button`)
     * düğmesine tıkladığında ise `MockWebServer` `/api/v1/recipes/import`
     * uç noktasına gönderilen `POST` isteğini alır.
     *
     * Bu test olmadan `requestCount == 0` iddiaları yanlış-yeşil üretebilir:
     * uygulama `MockWebServer`'a hiç ulaşamıyor olsaydı da sayaç sıfır kalırdı.
     */
    @Test
    fun getirTiklandigindaSunucuyaIceAktarmaIstegiGider() {
        ActivityScenario.launch<MainActivity>(shareTextIntent(SHARED_TEXT_WITH_FIRST_URL)).use {
            skipOnboardingIfShown()

            composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
                currentUrlFieldValue() == FIRST_URL
            }
            assertNoAutomaticRequest("Kullanıcı Getir'e basmadan önce otomatik istek atılmamalı")

            composeRule.onNodeWithTag("import_button").performClick()

            val recordedRequest = backend.takeRequest(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
            assertNotNull(
                "Getir düğmesine tıklandığında MockWebServer isteği almalı",
                recordedRequest,
            )
            assertEquals("POST", recordedRequest!!.method)
            assertEquals(IMPORT_ENDPOINT_PATH, recordedRequest.url.encodedPath)
            assertEquals(1, backend.requestCount)

            composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
                isDisplayed("import_title")
            }
            composeRule.onNodeWithTag("import_title").assertIsDisplayed()
        }
    }

    /**
     * Paylaşım ile açılan önizlemede geri yığını `Ingredients` → `Saved` →
     * `ImportPreview` olarak sentezlenir: ilk Geri Kayıtlı sekmesine, ikinci
     * Geri Malzemeler kök ekranına döner ve Activity kapanmaz.
     */
    @Test
    fun onizlemedenGeriKayitliyaVeMalzemelereDoner() {
        ActivityScenario.launch<MainActivity>(shareTextIntent(SHARED_TEXT_WITH_FIRST_URL)).use { scenario ->
            skipOnboardingIfShown()

            Espresso.pressBack()

            awaitSavedRecipesScreen()
            composeRule.onNodeWithTag("import_from_link_button").assertIsDisplayed()
            composeRule.onNodeWithTag("nav_saved_button").assertIsSelected()

            Espresso.pressBack()

            awaitIngredientsScreen()
            composeRule.onAllNodesWithTag("import_from_link_button").assertCountEquals(0)
            composeRule.onNodeWithTag("nav_home_button").assertIsSelected()
            composeRule.onNodeWithTag("ingredient_name_input").assertIsDisplayed()
            composeRule.onNodeWithTag("continue_button").performScrollTo().assertIsDisplayed()
            assertNotEquals(
                "Malzemeler kök ekranına dönüldüğünde Activity sonlanmış olmamalı",
                Lifecycle.State.DESTROYED,
                scenario.state,
            )
        }
    }

    /**
     * Ekran döndürme / yeniden yaratma (`recreate`) sırasında aynı paylaşım
     * niyeti ikinci kez tüketilmez: adres alanı korunur, yığına ikinci bir
     * önizleme itilmez (tek Geri ile Kayıtlı'ya dönülür) ve ağ isteği atılmaz.
     */
    @Test
    fun ekranYenidenYaratildigindaAdresKorunurVeCiftItilmez() {
        ActivityScenario.launch<MainActivity>(shareTextIntent(SHARED_TEXT_WITH_FIRST_URL)).use { scenario ->
            skipOnboardingIfShown()
            composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
                currentUrlFieldValue() == FIRST_URL
            }

            scenario.recreate()

            composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
                isDisplayed("import_url_field") && currentUrlFieldValue() == FIRST_URL
            }
            assertEquals(FIRST_URL, currentUrlFieldValue())
            assertNoAutomaticRequest("Yeniden yaratma sonrasında otomatik getirme isteği atılmamalı")

            Espresso.pressBack()

            awaitSavedRecipesScreen()
            composeRule.onNodeWithTag("import_from_link_button").assertIsDisplayed()
            assertNoAutomaticRequest("Önizlemeden geri dönüldüğünde getirme isteği atılmamalı")
        }
    }

    /**
     * Geçerli bir `http`/`https` bağlantısı içermeyen paylaşım metninde
     * önizleme ekranı boş adres alanı ve kalıcı bilgilendirme metniyle açılır.
     */
    @Test
    fun adressizPaylasimOnizlemeyiUyariVeBosAlanlaAcar() {
        ActivityScenario.launch<MainActivity>(shareTextIntent(SHARED_TEXT_WITHOUT_URL)).use {
            skipOnboardingIfShown()

            composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
                isDisplayed("import_shared_without_url_notice")
            }
            composeRule.onNodeWithTag("import_shared_without_url_notice").assertIsDisplayed()
            assertEquals("", currentUrlFieldValue())
            assertNoAutomaticRequest("Adressiz paylaşımda sunucuya istek atılmamalı")
        }
    }

    /**
     * Uygulama açıkken gelen ikinci paylaşım (`launchMode="singleTask"` →
     * `onNewIntent`) yeni önizlemeyi mevcut yığının üstüne iter; Geri ile
     * önce ilk önizlemeye, ardından Kayıtlı ekranına dönülür.
     */
    @Test
    fun uygulamaAcikkenIkinciPaylasimYigininUstuneEklenir() {
        ActivityScenario.launch<MainActivity>(shareTextIntent(SHARED_TEXT_WITH_FIRST_URL)).use { scenario ->
            skipOnboardingIfShown()
            composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
                currentUrlFieldValue() == FIRST_URL
            }

            scenario.onActivity { activity ->
                activity.startActivity(
                    shareTextIntent(SHARED_TEXT_WITH_SECOND_URL)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }

            composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
                currentUrlFieldValue() == SECOND_URL
            }
            assertEquals(SECOND_URL, currentUrlFieldValue())
            assertNoAutomaticRequest("İkinci paylaşım açılışında otomatik getirme isteği atılmamalı")

            Espresso.pressBack()

            composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
                currentUrlFieldValue() == FIRST_URL
            }
            assertEquals(FIRST_URL, currentUrlFieldValue())

            Espresso.pressBack()

            awaitSavedRecipesScreen()
            composeRule.onNodeWithTag("import_from_link_button").assertIsDisplayed()
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
        const val NO_REQUEST_WINDOW_MILLIS = 1_500L
        const val IMPORT_ENDPOINT_PATH = "/api/v1/recipes/import"
        const val FIRST_URL = "https://ornek.test/tarif/1"
        const val SECOND_URL = "https://ornek.test/tarif/2"
        const val SHARED_TEXT_WITH_FIRST_URL =
            "Şu tarife bak $FIRST_URL — Uygulama ile paylaşıldı"
        const val SHARED_TEXT_WITH_SECOND_URL =
            "İkinci tarif bağlantısı: $SECOND_URL"
        const val SHARED_TEXT_WITHOUT_URL = "Bu harika bir tarif"
    }
}
