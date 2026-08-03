package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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

    @Test
    fun continueIsDisabledWithoutIngredients() {
        composeRule.onNodeWithTag("continue_button").assertIsNotEnabled()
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
        composeRule.onNodeWithTag("save_button").assertIsDisplayed()
    }

    @Test
    fun invalidIngredientNameShowsLocalizedError() {
        val expectedError = composeRule.activity.getString(R.string.input_error_name_required)

        composeRule.onNodeWithTag("add_ingredient_button").performClick()

        composeRule.onNodeWithTag("input_error_text").assertIsDisplayed()
        composeRule.onNodeWithText(expectedError).assertIsDisplayed()
    }
}
