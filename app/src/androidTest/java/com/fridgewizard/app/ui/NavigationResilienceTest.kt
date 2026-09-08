package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Navigasyon dayanıklılığının cihaz üzerindeki karşılığı (issue #16, ADR-0014).
 *
 * JVM tarafındaki süreç ölümü testleri ViewModel'in kayıtlı durumunu doğrular;
 * burada doğrulanan şey **gerçek Activity + gerçek geri yığını**: yeniden
 * oluşturmadan sonra ekranın kendisi ayakta mı, geri tuşu nereye götürüyor.
 *
 * `ActivityScenario` bilerek elle kuruluyor: `recreate()` çağrısı bu testlerin
 * konusu, dolayısıyla senaryonun kontrolü testte olmalı. Compose kuralı da bu
 * yüzden "boş" (`createEmptyComposeRule`) — Activity'yi o başlatmaz, yalnız
 * senkronizasyonu üstlenir.
 *
 * Not: `recreate()` yapılandırma değişikliği (ör. ekran döndürme) düzeyindedir;
 * ViewModel'ler bunu zaten sağ atlatır. Gerçek süreç ölümü — "Don't keep
 * activities" ya da arka planda öldürme — cihazda elle taranır (TEST_LOG).
 */
@RunWith(AndroidJUnit4::class)
class NavigationResilienceTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private fun isDisplayed(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /**
     * Tanıtım (issue #22) temiz kurulumda ana akışın önünde durur; "Atla"
     * bayrağı DataStore'a yazıldığı için bu, koşum sırasından bağımsız çalışır.
     */
    private fun skipOnboardingIfShown() {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            isDisplayed("onboarding_skip_button") || isDisplayed("continue_button")
        }
        if (!isDisplayed("onboarding_skip_button")) return

        composeRule.onNodeWithTag("onboarding_skip_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("continue_button") }
    }

    private fun awaitIngredientsScreen() {
        composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("continue_button") }
    }

    @Test
    fun ingredientListSurvivesActivityRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            skipOnboardingIfShown()
            composeRule.onNodeWithTag("ingredient_name_input").performTextInput("domates")
            composeRule.onNodeWithTag("add_ingredient_button").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText("domates").fetchSemanticsNodes().isNotEmpty()
            }

            scenario.recreate()

            awaitIngredientsScreen()
            composeRule.onAllNodesWithText("domates")[0].assertIsDisplayed()
        }
    }

    /**
     * Akış ekranları tam ekran açılır ve alt çubuk gizlenir (ADR-0003). Geri
     * tuşu bunları yığından düşürüp sekmeye dönmeli — uygulamadan çıkmamalı.
     */
    @Test
    fun backFromFlowScreenReturnsToIngredients() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            skipOnboardingIfShown()
            composeRule.onNodeWithTag("pantry_entry_card").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 10_000) { !isDisplayed("continue_button") }

            Espresso.pressBack()

            awaitIngredientsScreen()
            composeRule.onNodeWithTag("nav_home_button").assertIsDisplayed()
        }
    }

    /**
     * İçe aktarma ekranının **gezinme bağlantısı** cihazda koşuyor
     * (issue #150).
     *
     * Bu ekranın JVM testleri durumsuz gövdeyi (`ImportPreviewContent`) ve
     * ViewModel'i ayrı ayrı doğruluyor; ikisini birbirine bağlayan şey —
     * `SavedRecipesScreen`'in `onImportFromLink`'i, `NavHost`'taki
     * `composable<ImportPreviewRoute>` ve Hilt'in ViewModel'i kurması —
     * hiçbirinde koşmuyordu.
     *
     * Bunun gerçek bir kusur biçimi olduğu aynı gün ölçüldü: sunucu rotası
     * `main()` içinde hiç bağlanmamıştı ve dört katmanın testleri yeşilken
     * zincir uçtan uca 404 dönüyordu (#185). Aynı sessizlik istemci tarafında
     * da mümkün — bağlantı kopsa hiçbir birim testi kırılmazdı.
     *
     * Alt gezinme çubuğunun **gizlendiği** de burada doğrulanıyor:
     * `ImportPreviewRoute` `topLevelDestinations` listesinde olmadığı için
     * çubuk kendiliğinden kalkmalı. Bu, rota tanımının KDoc'unda yazılı bir
     * iddiaydı ve hiçbir yerde ölçülmüyordu.
     */
    @Test
    fun importScreenOpensFromSavedTabAndBackReturns() {
        ActivityScenario.launch(MainActivity::class.java).use {
            skipOnboardingIfShown()

            composeRule.onNodeWithTag("nav_saved_button").performClick()
            composeRule.waitUntil(timeoutMillis = 10_000) {
                isDisplayed("import_from_link_button")
            }

            // `performScrollTo()` **yok**: düğme başlık satırında, kaydırılabilir
            // bir ata sahip değil ve çağrı "no parent layout with a Scroll
            // SemanticsAction" ile düşüyor (ilk koşuda ölçüldü). Düğmenin her
            // zaman görünür olması zaten istenen davranış.
            composeRule.onNodeWithTag("import_from_link_button").performClick()

            // Ekran gerçekten açıldı: adres alanı ve "Getir" düğmesi burada.
            composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("import_url_field") }
            composeRule.onNodeWithTag("import_button").assertIsDisplayed()

            // Alt çubuk gizlenmeli: bu bir akış ekranı, sekme değil.
            composeRule.onAllNodesWithTag("nav_saved_button").assertCountEquals(0)

            Espresso.pressBack()

            // Geri tuşu Kayıtlı sekmesine dönmeli, uygulamadan çıkmamalı.
            composeRule.waitUntil(timeoutMillis = 10_000) {
                isDisplayed("import_from_link_button")
            }
            composeRule.onNodeWithTag("nav_saved_button").assertIsDisplayed()
        }
    }

    /**
     * Sekmeler arası geçişten sonra geri tuşu başlangıç hedefine döner; bu
     * `popUpTo(IngredientsRoute) { saveState = true }` kurgusunun beklenen
     * sonucu ve sekme yığınının uç durumu (issue #16 kapsam maddesi).
     */
    @Test
    fun backFromAnotherTabReturnsToStartDestination() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            skipOnboardingIfShown()
            composeRule.onNodeWithTag("nav_settings_button").performClick()
            composeRule.waitUntil(timeoutMillis = 10_000) { !isDisplayed("continue_button") }

            Espresso.pressBack()

            awaitIngredientsScreen()
        }
    }
}
