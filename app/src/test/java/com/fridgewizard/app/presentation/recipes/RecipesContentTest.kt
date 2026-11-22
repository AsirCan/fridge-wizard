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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.adaptive.assertNoViolations
import com.fridgewizard.app.adaptive.auditAdaptive
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.model.RecipePersonalization
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.shared.contract.ValidationCode
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecipesContentTest {

    private fun content(
        state: RecipesUiState,
        onAction: (RecipesAction) -> Unit = {},
        onNavigateToSavedRecipes: () -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                RecipesContent(
                    state = state,
                    onAction = onAction,
                    onNavigateBack = {},
                    onStartCooking = { _, _ -> },
                    onNavigateToSavedRecipes = onNavigateToSavedRecipes,
                )
            }
        }
    }

    private fun ready(
        isSaving: Boolean = false,
        isSaved: Boolean = false,
        isAddingToShoppingList: Boolean = false,
        isAddedToShoppingList: Boolean = false,
        showSignInOffer: Boolean = false,
        showSaveSheet: Boolean = false,
        isUnsavedNoticeDismissed: Boolean = false,
        userAllergens: List<String> = emptyList(),
    ) = RecipesUiState(
        recipe = ScreenshotFixtures.recipe,
        isSaving = isSaving,
        isSaved = isSaved,
        isAddingToShoppingList = isAddingToShoppingList,
        isAddedToShoppingList = isAddedToShoppingList,
        showSignInOffer = showSignInOffer,
        showSaveSheet = showSaveSheet,
        isUnsavedNoticeDismissed = isUnsavedNoticeDismissed,
        userAllergens = userAllergens,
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

    /** Aşama listesi ve "Vazgeç" görünür; uzama notu eşikten önce yoktur (issue #201). */
    @Test
    fun `yukleme asamalari ve vazgec gorunur uzama notu yoktur`() = runComposeUiTest {
        setContent(content(RecipesUiState(isLoading = true)))

        waitUntil(timeoutMillis = SKELETON_WAIT_MILLIS) {
            onAllNodesWithTag("recipe_loading_stages").fetchSemanticsNodes().isNotEmpty()
        }

        onNodeWithTag("recipe_loading_stages").assertIsDisplayed()
        onNodeWithTag("recipe_loading_cancel").assertIsDisplayed()
        onNodeWithTag("recipe_loading_long_note").assertDoesNotExist()
    }

    /** Bayrak açılınca uzama notu görünür. */
    @Test
    fun `uzama bayragi aciksa not gorunur`() = runComposeUiTest {
        setContent(content(RecipesUiState(isLoading = true, isTakingLong = true)))

        waitUntil(timeoutMillis = SKELETON_WAIT_MILLIS) {
            onAllNodesWithTag("recipe_loading_long_note").fetchSemanticsNodes().isNotEmpty()
        }

        onNodeWithTag("recipe_loading_long_note").assertIsDisplayed()
    }

    /** "Vazgeç" düğmesi iptal eylemini gönderir. */
    @Test
    fun `vazgec iptal eylemini gonderir`() = runComposeUiTest {
        val actions = mutableListOf<RecipesAction>()
        setContent(content(RecipesUiState(isLoading = true), onAction = { actions += it }))

        waitUntil(timeoutMillis = SKELETON_WAIT_MILLIS) {
            onAllNodesWithTag("recipe_loading_cancel").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag("recipe_loading_cancel").performClick()

        assertEquals(listOf<RecipesAction>(RecipesAction.CancelGeneration), actions)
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

    @Test
    fun `ag hatasinda kayitli tariflere bak CTA gorunur ve geri cagrisini tetikler`() = runComposeUiTest {
        var browsedSaved = 0
        setContent(
            content(
                state = RecipesUiState(error = AppError.Network),
                onNavigateToSavedRecipes = { browsedSaved++ },
            ),
        )

        onNodeWithTag("retry_button").assertIsDisplayed()
        onNodeWithTag("recipes_error_saved_cta").assertIsDisplayed().performClick()

        assertEquals(1, browsedSaved)
    }

    @Test
    fun `dogrulama hatasinda kayitli tariflere bak CTA gosterilmez`() = runComposeUiTest {
        setContent(
            content(RecipesUiState(error = AppError.Validation(ValidationCode.EMPTY_INGREDIENTS))),
        )

        onNodeWithTag("edit_ingredients_button").assertIsDisplayed()
        onNodeWithTag("recipes_error_saved_cta").assertDoesNotExist()
        onNodeWithTag("retry_button").assertDoesNotExist()
    }

    @Test
    fun `icerik engeli hatasinda kayitli tariflere bak CTA gosterilmez`() = runComposeUiTest {
        setContent(content(RecipesUiState(error = AppError.ContentBlocked)))

        onNodeWithTag("edit_ingredients_button").assertIsDisplayed()
        onNodeWithTag("recipes_error_saved_cta").assertDoesNotExist()
        onNodeWithTag("retry_button").assertDoesNotExist()
    }

    /**
     * Günlük servis kapasitesi dolduğunda mesaj "bugünlük yoğun" dediği için
     * kullanıcıyı boşa yeniden denemeye itmek yerine tek birincil CTA olarak
     * "Kayıtlı tariflere bak" sunulur (issue #232).
     */
    @Test
    fun `servis kapasitesi doldugunda birincil CTA kayitli tariflere bak olur ve yeniden dene gosterilmez`() =
        runComposeUiTest {
            var browsedSaved = 0
            setContent(
                content(
                    state = RecipesUiState(error = AppError.ServiceCapacityExhausted),
                    onNavigateToSavedRecipes = { browsedSaved++ },
                ),
            )

            onNodeWithTag("error_text").assertIsDisplayed()
            onNodeWithTag("recipes_error_saved_cta").assertIsDisplayed().performClick()
            onNodeWithTag("retry_button").assertDoesNotExist()
            onNodeWithTag("edit_ingredients_button").assertDoesNotExist()

            assertEquals(1, browsedSaved)
        }

    // ── Hazır aşama: kaydetme ───────────────────────────────────────────────

    @Test
    fun `kaydet dokunusu sheet acma aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<RecipesAction>()
        setContent(content(ready(), actions::add))

        onNodeWithTag("save_button").performScrollTo().assertIsEnabled().performClick()

        assertEquals(listOf(RecipesAction.OpenSaveSheet), actions)
    }

    @Test
    fun `sahiplenme sayfasi acikken ad ve notla kaydetme ve atlama calisir`() = runComposeUiTest {
        val actions = mutableListOf<RecipesAction>()
        setContent(content(ready(showSaveSheet = true), actions::add))

        onNodeWithTag("save_sheet").assertIsDisplayed()
        onNodeWithTag("save_sheet_title_field").performTextInput("Annemin usulü mercimek")
        onNodeWithTag("save_sheet_note_field").performTextInput("tuzu az, biberi unutma")
        onNodeWithTag("save_sheet_confirm").assertIsEnabled().performClick()
        onNodeWithTag("save_sheet_skip").assertIsEnabled().performClick()

        assertEquals(
            listOf(
                RecipesAction.SaveRecipe(
                    RecipePersonalization(
                        userTitle = "Annemin usulü mercimek",
                        userNote = "tuzu az, biberi unutma",
                    ),
                ),
                RecipesAction.SaveRecipe(personalization = null),
            ),
            actions,
        )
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

    @Test
    fun `kullanicinin alerjeni varken uyari bos olsa da alerjen bolumu gorunur`() = runComposeUiTest {
        setContent(
            content(
                RecipesUiState(
                    recipe = ScreenshotFixtures.recipe.copy(allergenWarnings = emptyList()),
                    userAllergens = listOf("yer fıstığı"),
                ),
            ),
        )

        onNodeWithTag("recipe_allergen_section").performScrollTo().assertIsDisplayed()
    }

    // ── İlk kayıt sonrası Google ile giriş teklifi (issue #201) ─────────────

    @Test
    fun `giris teklifi kapaliyken sheet cizilmez`() = runComposeUiTest {
        setContent(content(ready(isSaved = true, showSignInOffer = false)))

        onNodeWithTag("sign_in_offer_sheet").assertDoesNotExist()
    }

    @Test
    fun `giris teklifi acikken sheet icerigi gorunur ve aksiyonlar tetiklenir`() = runComposeUiTest {
        val actions = mutableListOf<RecipesAction>()
        setContent(content(ready(isSaved = true, showSignInOffer = true), actions::add))

        onNodeWithTag("sign_in_offer_sheet").assertIsDisplayed()
        onNodeWithTag("sign_in_offer_title").assertIsDisplayed()
        onNodeWithTag("sign_in_offer_body").assertIsDisplayed()
        onNodeWithTag("sign_in_offer_accept").assertIsDisplayed().performClick()
        onNodeWithTag("sign_in_offer_dismiss").assertIsDisplayed().performClick()

        assertEquals(
            listOf(RecipesAction.SignInOfferAccepted, RecipesAction.SignInOfferDismissed),
            actions,
        )
    }

    @Test
    fun `giris teklifi govdesi 200 yazi olceginde erisilebilirlik ve adaptif kapilardan gecer`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditScreen {
                SignInOfferSheetBody(onAccept = {}, onDismiss = {})
            }.assertNoViolations("İlk kayıt sonrası giriş teklifi")

            auditAdaptive(
                requiredTags = listOf(
                    "sign_in_offer_title",
                    "sign_in_offer_body",
                    "sign_in_offer_accept",
                    "sign_in_offer_dismiss",
                ),
                topLevel = false,
            ) {
                SignInOfferSheetBody(onAccept = {}, onDismiss = {})
            }.assertNoViolations("İlk kayıt sonrası giriş teklifi")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    // ── Kayıtsız tarif bilgi şeridi (issue #203) ────────────────────────────

    @Test
    fun `kayitsiz tarif bilgi seridi gorunur ve eylemler tetiklenir`() = runComposeUiTest {
        val actions = mutableListOf<RecipesAction>()
        setContent(content(ready(isSaved = false, isUnsavedNoticeDismissed = false), actions::add))

        onNodeWithTag("unsaved_recipe_notice").performScrollTo().assertIsDisplayed()
        onNodeWithTag("unsaved_notice_save_button").performScrollTo().assertIsEnabled().performClick()
        onNodeWithTag("unsaved_notice_dismiss_button").performScrollTo().assertIsEnabled().performClick()

        assertEquals(
            listOf(RecipesAction.OpenSaveSheet, RecipesAction.DismissUnsavedNotice),
            actions,
        )
    }

    @Test
    fun `kaydedilmis veya reddedilmis tarifte bilgi seridi cizilmez`() = runComposeUiTest {
        setContent(content(ready(isSaved = true, isUnsavedNoticeDismissed = false)))
        onNodeWithTag("unsaved_recipe_notice").assertDoesNotExist()
    }

    @Test
    fun `gerek yok ile reddedilince bilgi seridi cizilmez`() = runComposeUiTest {
        setContent(content(ready(isSaved = false, isUnsavedNoticeDismissed = true)))
        onNodeWithTag("unsaved_recipe_notice").assertDoesNotExist()
    }

    @Test
    fun `kayitsiz tarif bilgi seridi 200 yazi olceginde erisilebilirlik ve adaptif kapilardan gecer`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditScreen {
                UnsavedRecipeNoticeBanner(
                    isSaving = false,
                    onSave = {},
                    onDismiss = {},
                )
            }.assertNoViolations("Kayıtsız tarif bilgi şeridi")

            auditAdaptive(
                requiredTags = listOf(
                    "unsaved_recipe_notice",
                    "unsaved_notice_save_button",
                    "unsaved_notice_dismiss_button",
                ),
                topLevel = false,
            ) {
                UnsavedRecipeNoticeBanner(
                    isSaving = false,
                    onSave = {},
                    onDismiss = {},
                )
            }.assertNoViolations("Kayıtsız tarif bilgi şeridi")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    private companion object {
        /** İskeletin belirmesi için üst sınır; eşik 300 ms, pay bolca bırakıldı. */
        const val SKELETON_WAIT_MILLIS = 5_000L
    }
}
