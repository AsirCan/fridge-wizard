package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.BuildConfig
import com.fridgewizard.app.MainActivity
import com.fridgewizard.app.R
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    /**
     * Tarif backend'i cihazın kendi içinde ayağa kalkar (issue #48).
     *
     * Debug varyantı `API_BASE_URL = http://localhost:8090/` ile derlenir.
     * Instrumentation testleri uygulamayla **aynı süreçte** koştuğu için
     * buradan 8090'a bağlanan MockWebServer, uygulamanın isteklerini
     * doğrudan karşılar — host'ta çalışan bir sunucuya ve `adb reverse`'e
     * ihtiyaç kalmaz. Bu sayede test yerelde ve GMD emülatöründe aynı
     * şekilde koşar.
     *
     * `installDebug` hâlâ host'taki QA mock backend'i kullanır (elle
     * çalıştırma kolaylığı); `adb reverse` yalnız orada kurulur, aksi halde
     * cihaz tarafında 8090'ı tutup bu sunucuyu engellerdi.
     */
    private lateinit var backend: MockWebServer

    @Before
    fun startBackend() {
        val port = BuildConfig.API_BASE_URL.toHttpUrl().port
        backend = MockWebServer()
        backend.start(port)
    }

    @After
    fun stopBackend() {
        backend.close()
    }

    /**
     * Tanıtım (issue #22) temiz kurulumda ilk açılışta ana akışın önünde
     * durur. Bu sınıf malzeme akışını doğrular; tanıtım görünüyorsa atlanır.
     * "Atla" bayrağı DataStore'a yazdığı için sonraki testlerde ekran
     * yeniden çıkmaz — koşum sırasından bağımsız çalışır.
     */
    @Before
    fun skipOnboardingIfShown() {
        // Başlangıç hedefi DataStore'dan okunana kadar NavHost kurulmaz; iki
        // olasılıktan biri görünene kadar beklenir, aksi halde test tanıtım
        // ekranı belirmeden ana ekranı aramaya başlardı.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            isDisplayed("onboarding_skip_button") || isDisplayed("continue_button")
        }
        if (!isDisplayed("onboarding_skip_button")) return

        composeRule.onNodeWithTag("onboarding_skip_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("continue_button") }
    }

    private fun isDisplayed(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /**
     * `qa/mock-backend/server.mjs` şema v1 yanıtının sabitlenmiş karşılığı.
     * Kontrat değişirse bu gövde de güncellenmeli — DTO'lar
     * `ignoreUnknownKeys` ile okunduğundan fazla alanlar zararsızdır.
     */
    private fun enqueueRecipe() {
        backend.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "application/json")
                .body(
                    """
                    {
                      "id": "rcp-mock-e2e",
                      "title": "Pratik domates Tava",
                      "description": "Domates ve mevcut malzemelerinizle hazırlanan basit bir tarif.",
                      "language": "tr",
                      "servings": 2,
                      "prepTimeMinutes": 10,
                      "cookTimeMinutes": 15,
                      "totalTimeMinutes": 25,
                      "usedIngredients": [{"id":"ing-0","name":"domates","quantity":null,"unit":null}],
                      "missingIngredients": [{"id":"ing-olive-oil","name":"zeytinyağı","quantity":2,"unit":"tbsp"}],
                      "steps": [
                        {"order":1,"text":"Malzemeleri hazırlayın."},
                        {"order":2,"text":"Tavada pişirin."}
                      ],
                      "difficulty": "easy",
                      "cuisine": "Türk mutfağı",
                      "dietTags": [],
                      "allergenWarnings": [],
                      "safetyNotes": ["İyice pişirin."]
                    }
                    """.trimIndent(),
                )
                .build(),
        )
    }

    @Test
    fun localizedAppNameIsDisplayed() {
        val expectedAppName = composeRule.activity.getString(R.string.app_name)

        composeRule.onNodeWithText(expectedAppName).assertIsDisplayed()
    }

    /**
     * Devam düğmesi liste ya da kiler doluyken etkindir; her ikisi de boşken
     * devre dışı kalır (issue #21, #199).
     *
     * Tanıtım "Atla" sonrası artık kiler başlangıç kalemleriyle tohumlandığı
     * için kiler temizlenmeden malzeme listesi boş olsa bile devam etkindir.
     */
    @Test
    fun continueIsDisabledWithoutIngredients() {
        // Kiler ekranına geçip yüklemenin bitmesini bekleyerek veritabanının
        // dolu olup olmadığını deterministik olarak saptarız.
        composeRule.onNodeWithTag("pantry_entry_card").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            isDisplayed("pantry_empty") || isDisplayed("pantry_delete_button")
        }

        if (!isDisplayed("pantry_empty")) {
            composeRule.onNodeWithTag("back_button").performClick()
            composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("pantry_suggestions_row") }
            composeRule.onNodeWithTag("continue_button").performScrollTo().assertIsEnabled()

            composeRule.onNodeWithTag("pantry_entry_card").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("pantry_delete_button") }

            var guard = 0
            while (!isDisplayed("pantry_empty") && guard < 20) {
                composeRule.waitUntil(timeoutMillis = 5_000) {
                    isDisplayed("pantry_empty") || isDisplayed("pantry_delete_button")
                }
                if (isDisplayed("pantry_empty")) break
                composeRule.onAllNodesWithTag("pantry_delete_button").onFirst().performClick()
                composeRule.waitForIdle()
                guard++
            }
            composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("pantry_empty") }
        }

        composeRule.onNodeWithTag("back_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("continue_button") }
        composeRule.onNodeWithTag("continue_button").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun addIngredientAndGenerateRecipeEndToEnd() {
        enqueueRecipe()

        composeRule.onNodeWithTag("ingredient_name_input").performTextInput("domates")
        composeRule.onNodeWithTag("add_ingredient_button").performClick()
        // Yeni tasarımda devam butonu kaydırılabilir içeriğin altında kalabilir.
        composeRule.onNodeWithTag("continue_button").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("recipe_content").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("recipe_content").assertIsDisplayed()
        // #241 Faz 4b: tarif ekranının üstündeki tabak görseli kaydet düğmesini ilk ekranın altına itebilir.
        composeRule.onNodeWithTag("save_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun invalidIngredientNameShowsLocalizedError() {
        val expectedError = composeRule.activity.getString(R.string.input_error_name_required)

        composeRule.onNodeWithTag("add_ingredient_button").performClick()

        composeRule.onNodeWithTag("input_error_text").assertIsDisplayed()
        composeRule.onNodeWithText(expectedError).assertIsDisplayed()
    }
    /**
     * Uçtan uca zincir: **malzeme → tarif → paylaş → kaydet → geçmiş** (issue #28).
     *
     * Halkaların her biri ayrı ayrı testliydi; bu test **aralarındaki dikişi**
     * koşar. Tek tek yeşil olan iki uç, arada bir devir bozulduğunda da yeşil
     * kalır — kullanıcının gördüğü kopukluk tam orada oluşur.
     *
     * Paylaşımda yalnız uygulamanın kendi sayfası açılır ve doğrulanır; seçenek
     * düğmesine dokunmak sistem paylaşım penceresini açar, yani uygulamadan
     * çıkar ve koşuyu asardı. Test edilebilir sınır uygulamanın bittiği yerdir.
     */
    @Test
    fun ingredientToRecipeSaveShareAndHistoryEndToEnd() {
        enqueueRecipe()

        composeRule.onNodeWithTag("ingredient_name_input").performTextInput("domates")
        composeRule.onNodeWithTag("add_ingredient_button").performClick()
        composeRule.onNodeWithTag("continue_button").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("recipe_content") }
        composeRule.onNodeWithTag("recipe_content").assertIsDisplayed()

        // ── Paylaş: uygulamanın kendi sayfası açılıyor mu ──
        composeRule.onNodeWithTag("share_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { isDisplayed("recipe_share_bottom_sheet") }
        composeRule.onNodeWithTag("share_as_text_option").assertIsDisplayed()
        Espresso.pressBack()
        composeRule.waitUntil(timeoutMillis = 5_000) { !isDisplayed("recipe_share_bottom_sheet") }

        // ── Kaydet: sahiplenme alt sayfası → kişisel adla kayıt (issue #202) ──
        // "Kaydet" artık doğrudan yazmıyor, önce ad/not alt sayfasını açıyor.
        // Uçtan uca kanıt yalnız rozet değil: kullanıcının verdiği adın kayıtlı
        // listede görünmesidir, çünkü kart başlığı `SavedRecipe.displayTitle`.
        composeRule.onNodeWithTag("save_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { isDisplayed("save_sheet") }
        composeRule.onNodeWithTag("save_sheet_title_field").performTextInput(USER_TITLE)
        // Klavye açık kalırsa alt sayfanın düğmesi örtülebilir (cihaz notu).
        Espresso.closeSoftKeyboard()
        composeRule.onNodeWithTag("save_sheet_confirm").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { !isDisplayed("save_sheet") }
        // Kaydedilince etiket değişir ve düğme pasifleşir; çift dokunuş çift
        // kayıt üretirdi. Etiket beklenir çünkü kullanıcının gördüğü kanıt odur.
        val savedLabel = composeRule.activity.getString(R.string.recipe_saved_label)
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText(savedLabel).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("save_button").assertIsNotEnabled()

        // ── Kayıtlılar: kullanıcı adı (displayTitle) listede mi ──
        composeRule.onNodeWithTag("back_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("nav_saved_button") }
        composeRule.onNodeWithTag("nav_saved_button").performClick()

        // Kayıtlı kart artık AI başlığını değil kullanıcı adını gösterir.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText(USER_TITLE).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(USER_TITLE).assertIsDisplayed()

        // ── Geçmiş: üretim anında kaydedilen giriş görünüyor mu ──
        composeRule.onNodeWithTag("saved_section_history").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("history_clear_button") }
        // `onFirst()`, `onNodeWithText` değil: aynı sınıftaki
        // `addIngredientAndGenerateRecipeEndToEnd` aynı fikstür tarifini daha önce
        // üretiyor ve veritabanı testler arasında temizlenmiyor. Eskiden iki üretim
        // sunucunun sabit kimliği (`rcp-mock-e2e`) yüzünden geçmişte **tek satıra
        // eziliyordu** — denetim bulgusu K2'nin kusuru tam olarak buydu. Artık her
        // üretim kendi yerel kimliğini alıyor; aynı başlıklı iki satır doğru davranış.
        composeRule.onAllNodesWithText(RECIPE_TITLE).onFirst().assertIsDisplayed()
    }

    private companion object {
        /** [enqueueRecipe] gövdesindeki başlık; iki yerde ayrışmasın diye sabit. */
        const val RECIPE_TITLE = "Pratik domates Tava"

        /**
         * Kaydetme alt sayfasında yazılan kişisel ad (issue #202).
         * Kayıtlı listede AI başlığı yerine bu görünür; benzersiz tutulur ki
         * önceki koşulardan kalan kayıtlarla karışmasın.
         */
        const val USER_TITLE = "Annemin usulü test"
    }
}
