package com.fridgewizard.app.presentation.cooking

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Pişirme modunun **etkileşim** ve **durum** testleri (issue #149).
 *
 * Üç kapı bu ekranı yalnız çiziyor: düğmelerin yerinde, etiketli ve her
 * pencerede erişilebilir olduğunu görürler. Görmedikleri şeyler burada:
 *
 * - İlk adımda "Önceki adım"a **dokunulamadığı** (kapı düğmeyi görür, kilidini
 *   görmez),
 * - Son adımda düğmenin "Sonraki adım" değil "Tamamla" olduğu,
 * - Yükleniyor / bulunamadı / adımsız tarif hâlleri. Bunlar altın görüntülere
 *   girmiyor: üçü de tek bir metin ya da halkadan ibaret ve sekiz varyantlık
 *   ikili dosya bedeline değmez — ama **ele alındıklarının** kanıtı gerekli
 *   (CONTRIBUTING § loading/empty).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
class CookingModeContentTest {

    private fun content(
        state: CookingModeUiState,
        onAction: (CookingModeAction) -> Unit = {},
        onNavigateBack: () -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                CookingModeContent(
                    state = state,
                    onAction = onAction,
                    onNavigateBack = onNavigateBack,
                )
            }
        }
    }

    // ── Yükleniyor / boş durumlar ───────────────────────────────────────────

    @Test
    fun `yukleniyorken halka cizilir ve gezinti cubugu yok`() = runComposeUiTest {
        setContent(content(CookingModeUiState(isLoading = true)))

        onNodeWithTag("loading_indicator").assertIsDisplayed()
        assertEquals(0, onAllNodesWithTag("cooking_next_button").fetchSemanticsNodes().size)
        assertEquals(0, onAllNodesWithTag("cooking_previous_button").fetchSemanticsNodes().size)
    }

    @Test
    fun `tarif bulunamazsa aciklama gosterilir`() = runComposeUiTest {
        setContent(content(CookingModeUiState(isLoading = false, recipe = null)))

        onNodeWithTag("cooking_recipe_not_found").assertIsDisplayed()
    }

    @Test
    fun `adimsiz tarif bos durum gosterir`() = runComposeUiTest {
        setContent(
            content(
                CookingModeUiState(
                    isLoading = false,
                    recipe = ScreenshotFixtures.recipe.copy(steps = emptyList()),
                ),
            ),
        )

        onNodeWithTag("cooking_no_steps").assertIsDisplayed()
        assertEquals(0, onAllNodesWithTag("cooking_finish_button").fetchSemanticsNodes().size)
    }

    // ── Adım gezintisi ──────────────────────────────────────────────────────

    @Test
    fun `ilk adimda onceki dugmesi kilitli`() = runComposeUiTest {
        setContent(content(ScreenshotFixtures.cookingStep.copy(currentStepIndex = 0)))

        onNodeWithTag("cooking_previous_button").assertIsNotEnabled()
        onNodeWithTag("cooking_next_button").assertIsEnabled()
    }

    @Test
    fun `son adimda tamamla dugmesi cizilir`() = runComposeUiTest {
        setContent(content(ScreenshotFixtures.cookingTimerIdle))

        onNodeWithTag("cooking_finish_button").assertIsDisplayed()
        assertEquals(0, onAllNodesWithTag("cooking_next_button").fetchSemanticsNodes().size)
    }

    @Test
    fun `ileri geri ve tamamla aksiyonlari iletilir`() = runComposeUiTest {
        val actions = mutableListOf<CookingModeAction>()
        setContent(content(ScreenshotFixtures.cookingStep, onAction = { actions += it }))

        onNodeWithTag("cooking_next_button").performClick()
        onNodeWithTag("cooking_previous_button").performClick()

        assertEquals(
            listOf(CookingModeAction.NextStep, CookingModeAction.PreviousStep),
            actions,
        )
    }

    @Test
    fun `adim sayaci bulunulan adimi gosterir`() = runComposeUiTest {
        setContent(content(ScreenshotFixtures.cookingStep))

        onNodeWithTag("cooking_step_counter").assertTextEquals("Adım 2 / 3")
    }

    // ── Adım malzemeleri ────────────────────────────────────────────────────

    /**
     * Kabul ölçütü: adımda geçen malzeme ve **ölçeklenmiş** miktarı adım
     * kartında görünür. Fikstür 4 porsiyonluk; iki katına ölçeklenince
     * kekiğin miktarı da iki katına çıkmalı.
     */
    @Test
    fun `adim rozeti olceklenmis miktari gosterir`() = runComposeUiTest {
        val scaled = com.fridgewizard.app.core.model.RecipeScaler
            .scale(ScreenshotFixtures.recipe, targetServings = 8)
        setContent(content(ScreenshotFixtures.cookingStep.copy(recipe = scaled)))

        onNodeWithTag("cooking_step_ingredients").assertIsDisplayed()
        onNodeWithText("Kekik — 2 çay kaşığı").assertIsDisplayed()
    }

    @Test
    fun `malzemesi gecmeyen adimda rozet seridi cizilmez`() = runComposeUiTest {
        setContent(content(ScreenshotFixtures.cookingTimerIdle))

        assertEquals(0, onAllNodesWithTag("cooking_step_ingredients").fetchSemanticsNodes().size)
    }

    // ── Sayaç ───────────────────────────────────────────────────────────────

    @Test
    fun `suresi olmayan adimda sayac karti cizilmez`() = runComposeUiTest {
        setContent(content(ScreenshotFixtures.cookingStep))

        assertEquals(0, onAllNodesWithTag("cooking_timer_card").fetchSemanticsNodes().size)
    }

    @Test
    fun `suresi olan adimda sayac adimin suresiyle onerilir`() = runComposeUiTest {
        setContent(content(ScreenshotFixtures.cookingTimerIdle))

        onNodeWithTag("cooking_timer_card").assertIsDisplayed()
        onNodeWithTag("cooking_timer_remaining").assertTextEquals("35:00")
        onNodeWithTag("cooking_timer_start").assertIsDisplayed()
    }

    @Test
    fun `calisan sayacta duraklat ve kaldir cizilir`() = runComposeUiTest {
        val actions = mutableListOf<CookingModeAction>()
        setContent(content(ScreenshotFixtures.cookingTimerRunning, onAction = { actions += it }))

        onNodeWithTag("cooking_timer_remaining").assertTextEquals("20:12")
        onNodeWithTag("cooking_timer_pause").performClick()
        onNodeWithTag("cooking_timer_dismiss").performClick()
        assertEquals(0, onAllNodesWithTag("cooking_timer_start").fetchSemanticsNodes().size)

        assertEquals(
            listOf(CookingModeAction.PauseTimer, CookingModeAction.DismissTimer),
            actions,
        )
    }

    /**
     * Sayaç başka bir adımın sayacıyken bu adımın kartında **gösterilmez**:
     * fırın çalışırken bir sonraki adımı okuyan kullanıcı, o adıma ait
     * olmayan bir geri sayımı kendi adımının süresi sanmamalı.
     */
    @Test
    fun `baska adimin sayaci bu adimda gosterilmez`() = runComposeUiTest {
        setContent(content(ScreenshotFixtures.cookingTimerRunning.copy(currentStepIndex = 1)))

        assertEquals(0, onAllNodesWithTag("cooking_timer_card").fetchSemanticsNodes().size)
    }

    /**
     * Tamamlanma paneli "kaçıncı kez" bilgisini taşır ve tek birincil
     * düğmeyle kapanır (issue #202). Adım gezintisi panel görünürken
     * çizilmez: pişirme bitmiştir, ikinci birincil eylem yanıltırdı.
     */
    @Test
    fun `tamamlanma paneli sayiyi gosterir ve kapatma aksiyonu gonderir`() = runComposeUiTest {
        val actions = mutableListOf<CookingModeAction>()
        setContent(
            content(
                ScreenshotFixtures.cookingTimerIdle.copy(completedCookCount = 3),
                onAction = { actions += it },
            ),
        )

        onNodeWithTag("cooking_completed_panel").assertIsDisplayed()
        onNodeWithText("Bu tarifi 3. kez pişirdin.").assertIsDisplayed()
        assertEquals(0, onAllNodesWithTag("cooking_finish_button").fetchSemanticsNodes().size)

        onNodeWithTag("cooking_completed_close").performClick()

        assertEquals(listOf(CookingModeAction.DismissCompleted), actions)
    }

    @Test
    fun `kapat dugmesi geri cagrisini tetikler`() = runComposeUiTest {
        var closed = 0
        setContent(content(ScreenshotFixtures.cookingStep, onNavigateBack = { closed++ }))

        onNodeWithTag("back_button").performClick()

        assertEquals(1, closed)
    }
}
