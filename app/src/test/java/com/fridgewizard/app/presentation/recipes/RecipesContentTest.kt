package com.fridgewizard.app.presentation.recipes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Tarif ekranının **etkileşim** testleri (issue #28).
 *
 * Görsel, erişilebilirlik ve adaptif kapılar bu ekranı yalnız **çizer**:
 * "Kaydet" düğmesinin yerinde ve etiketli olduğunu görürler, dokununca ne
 * olduğunu — ve daha önemlisi, **dokunulamaması gerektiğinde dokunulup
 * dokunulamadığını** — görmezler. Kaydedilmiş bir tarifi ikinci kez kaydetmek
 * sessiz bir kopya üretir; kapılar bunu yakalayamaz.
 *
 * `RecognitionContentTest` ile aynı kurulum: emülatör gerekmez, Robolectric
 * üzerinde `build-test-lint` içinde koşar. `LocalReduceMotion` aşama geçiş
 * animasyonunu kapatır — animasyon ortasında yapılan dokunuş, geçici bir
 * yerleşime dokunmak olurdu.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
class RecipesContentTest {

    private fun content(
        state: RecipesUiState,
        onAction: (RecipesAction) -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                RecipesContent(
                    state = state,
                    onAction = onAction,
                    onNavigateBack = {},
                    onStartCooking = { _, _ -> },
                )
            }
        }
    }

    private fun ready(
        isSaving: Boolean = false,
        isSaved: Boolean = false,
        isAddingToShoppingList: Boolean = false,
        isAddedToShoppingList: Boolean = false,
    ) = RecipesUiState(
        recipe = ScreenshotFixtures.recipe,
        isSaving = isSaving,
        isSaved = isSaved,
        isAddingToShoppingList = isAddingToShoppingList,
        isAddedToShoppingList = isAddedToShoppingList,
    )

    // ── Yükleme aşaması ─────────────────────────────────────────────────────

    /**
     * Eşik dolmadan iskelet **hiç** çizilmez. Kısa yüklemede iskelet gösterip
     * hemen kaldırmak, ekranı sebepsiz titretir (issue #36).
     */
    @Test
    fun `esik dolmadan iskelet cizilmez`() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent(content(RecipesUiState(isLoading = true)))

        onNodeWithTag("loading_indicator").assertDoesNotExist()
    }

    /**
     * Yükleme eşiği aşarsa iskelet görünür; kullanıcı bir şeyin sürdüğünü anlar.
     *
     * Saat elle ilerletilmez: `delay` ile `withFrameMillis` iki ayrı adımdır ve
     * elle ilerletmede ikincisi kaçıyordu. Saatin kendi akışında bekleyip
     * düğümün belirmesini beklemek hem daha az kırılgan hem de eşiği
     * sabit bir sayıya bağlamıyor.
     */
    @Test
    fun `esik dolunca iskelet cizilir`() = runComposeUiTest {
        setContent(content(RecipesUiState(isLoading = true)))

        waitUntil(timeoutMillis = SKELETON_WAIT_MILLIS) {
            onAllNodesWithTag("loading_indicator").fetchSemanticsNodes().isNotEmpty()
        }

        onNodeWithTag("loading_indicator").assertIsDisplayed()
    }

    // ── Hata aşaması ────────────────────────────────────────────────────────

    /** Hata varken kullanıcıya hem sebep hem çıkış yolu gösterilir. */
    @Test
    fun `hata durumunda mesaj ve yeniden dene birlikte gorunur`() = runComposeUiTest {
        setContent(content(RecipesUiState(error = AppError.Network)))

        onNodeWithTag("error_text").assertIsDisplayed()
        onNodeWithTag("retry_button").assertIsDisplayed()
    }

    /**
     * Hata aşamasında kaydetme/alışveriş düğmeleri **bestelenmez**. Var olmayan
     * bir tarif üzerinde işlem sunmak, dokunulunca hiçbir şey yapmayan bir
     * düğme demektir.
     */
    @Test
    fun `hata durumunda tarif eylemleri cizilmez`() = runComposeUiTest {
        setContent(content(RecipesUiState(error = AppError.Network)))

        onNodeWithTag("save_button").assertDoesNotExist()
        onNodeWithTag("add_to_shopping_button").assertDoesNotExist()
    }

    @Test
    fun `yeniden dene dokunusu retry aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<RecipesAction>()
        setContent(content(RecipesUiState(error = AppError.Timeout), actions::add))

        onNodeWithTag("retry_button").performClick()

        assertEquals(listOf(RecipesAction.Retry), actions)
    }

    // ── Hazır aşama: kaydetme ───────────────────────────────────────────────

    @Test
    fun `kaydet dokunusu save aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<RecipesAction>()
        setContent(content(ready(), actions::add))

        onNodeWithTag("save_button").performScrollTo().assertIsEnabled().performClick()

        assertEquals(listOf(RecipesAction.SaveRecipe), actions)
    }

    /**
     * Kaydedildikten sonra düğme pasifleşir. Aktif kalsaydı ikinci dokunuş
     * aynı tarifin ikinci kopyasını üretirdi — kullanıcıya hiçbir uyarı
     * vermeden.
     */
    @Test
    fun `kayitliyken kaydet pasiftir`() = runComposeUiTest {
        setContent(content(ready(isSaved = true)))

        onNodeWithTag("save_button").assertIsNotEnabled()
    }

    /** Kaydetme sürerken de pasif: çift dokunuş çift yazma demektir. */
    @Test
    fun `kaydederken kaydet pasiftir`() = runComposeUiTest {
        setContent(content(ready(isSaving = true)))

        onNodeWithTag("save_button").assertIsNotEnabled()
    }

    // ── Hazır aşama: alışveriş listesi ──────────────────────────────────────

    @Test
    fun `alisverise ekle dokunusu aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<RecipesAction>()
        setContent(content(ready(), actions::add))

        onNodeWithTag("add_to_shopping_button").performScrollTo().assertIsEnabled().performClick()

        assertEquals(listOf(RecipesAction.AddMissingToShoppingList), actions)
    }

    @Test
    fun `eklendikten sonra alisveris dugmesi pasiftir`() = runComposeUiTest {
        setContent(content(ready(isAddedToShoppingList = true)))

        onNodeWithTag("add_to_shopping_button").assertIsNotEnabled()
    }

    /**
     * Eksik malzeme yoksa düğme hiç çizilmez. Boş bir listeye ekleme sunmak,
     * dokunulunca hiçbir şey değişmeyen bir eylem olurdu.
     */
    @Test
    fun `eksik malzeme yoksa alisveris dugmesi cizilmez`() = runComposeUiTest {
        setContent(
            content(
                RecipesUiState(
                    recipe = ScreenshotFixtures.recipe.copy(missingIngredients = emptyList()),
                ),
            ),
        )

        onNodeWithTag("save_button").performScrollTo().assertIsDisplayed()
        onNodeWithTag("add_to_shopping_button").assertDoesNotExist()
    }

    private companion object {
        /** İskeletin belirmesi için üst sınır; eşik 300 ms, pay bolca bırakıldı. */
        const val SKELETON_WAIT_MILLIS = 5_000L
    }
}
