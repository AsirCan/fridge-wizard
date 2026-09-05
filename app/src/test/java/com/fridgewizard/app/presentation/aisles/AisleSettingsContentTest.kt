package com.fridgewizard.app.presentation.aisles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.core.model.ShoppingAisle
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Reyon yönetiminin **etkileşim** testleri (issue #154).
 *
 * Üç ekran kapısı bu ekranı çizerken şunları göremez: taşıma düğmelerinin
 * listenin uçlarında pasifleşmesi, "Diğer"in taşıma düğmelerinin hiç
 * çizilmemesi ve silme/birleştirmenin yalnız kullanıcının eklediği reyonda
 * sunulması. Üçü de kuralın kendisi.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
class AisleSettingsContentTest {

    private val customId = ShoppingAisle.CUSTOM_ID_PREFIX + "dondurulmus"

    private fun content(
        state: AisleSettingsUiState,
        onAction: (AisleSettingsAction) -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                AisleSettingsContent(state = state, onAction = onAction, onNavigateBack = {})
            }
        }
    }

    private fun loaded(aisles: List<ShoppingAisle> = ScreenshotFixtures.aisles) =
        AisleSettingsUiState(isLoading = false, aisles = aisles)

    @Test
    fun `reyonlar listelenir`() = runComposeUiTest {
        setContent(content(loaded()))

        onNodeWithTag("aisle_row_${GroceryAisle.PRODUCE.name}").assertIsDisplayed()
        onNodeWithTag("aisle_row_$customId").assertIsDisplayed()
    }

    @Test
    fun `asagi tasima aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<AisleSettingsAction>()
        setContent(content(loaded(), actions::add))

        onNodeWithTag("aisle_move_down_${GroceryAisle.PRODUCE.name}").performClick()

        assertEquals(listOf(AisleSettingsAction.MoveDown(GroceryAisle.PRODUCE.name)), actions)
    }

    /** İlk reyonun yukarı düğmesi pasif: liste dışına itilemez. */
    @Test
    fun `ilk reyonun yukari dugmesi pasif`() = runComposeUiTest {
        setContent(content(loaded()))

        onNodeWithTag("aisle_move_up_${GroceryAisle.PRODUCE.name}").assertIsNotEnabled()
        onNodeWithTag("aisle_move_down_${GroceryAisle.PRODUCE.name}").assertIsEnabled()
    }

    /**
     * "Diğer" sona sabit: taşıma düğmeleri **hiç çizilmez**. Pasif düğme
     * göstermek, kullanıcıya çalışmayacak bir seçenek sunmak olurdu.
     */
    @Test
    fun `diger reyonunda tasima dugmesi cizilmez`() = runComposeUiTest {
        setContent(content(loaded()))

        onNodeWithTag("aisle_move_up_${GroceryAisle.OTHER.name}").assertDoesNotExist()
        onNodeWithTag("aisle_move_down_${GroceryAisle.OTHER.name}").assertDoesNotExist()
    }

    /** Yerleşik reyonda silme ve birleştirme sunulmaz; adlandırma sunulur. */
    @Test
    fun `yerlesik reyon menusunde silme ve birlestirme yok`() = runComposeUiTest {
        setContent(content(loaded()))

        onNodeWithTag("aisle_menu_${GroceryAisle.PRODUCE.name}").performClick()

        onNodeWithTag("aisle_rename_${GroceryAisle.PRODUCE.name}").assertIsDisplayed()
        onNodeWithTag("aisle_delete_${GroceryAisle.PRODUCE.name}").assertDoesNotExist()
        onNodeWithTag("aisle_merge_${GroceryAisle.PRODUCE.name}").assertDoesNotExist()
    }

    @Test
    fun `kullanici reyonu menusunde silme ve birlestirme var`() = runComposeUiTest {
        val actions = mutableListOf<AisleSettingsAction>()
        setContent(content(loaded(), actions::add))

        onNodeWithTag("aisle_menu_$customId").performClick()
        onNodeWithTag("aisle_delete_$customId").assertIsDisplayed().performClick()

        assertEquals(listOf(AisleSettingsAction.RequestDelete(customId)), actions)
    }

    @Test
    fun `bos ad ile ekleme dugmesi pasif`() = runComposeUiTest {
        setContent(content(loaded().copy(newAisleDraft = "   ")))

        onNodeWithTag("add_aisle_button").assertIsNotEnabled()
    }

    @Test
    fun `dolu ad ile ekleme aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<AisleSettingsAction>()
        setContent(content(loaded().copy(newAisleDraft = "Dondurulmuş"), actions::add))

        onNodeWithTag("add_aisle_button").assertIsEnabled().performClick()

        assertEquals(listOf(AisleSettingsAction.AddAisle), actions)
    }

    @Test
    fun `silme diyalogu onay ve vazgec sunar`() = runComposeUiTest {
        val actions = mutableListOf<AisleSettingsAction>()
        setContent(content(loaded().copy(pendingDeleteAisleId = customId), actions::add))

        onNodeWithTag("delete_cancel_button").assertIsDisplayed()
        onNodeWithTag("delete_confirm_button").performClick()

        assertEquals(listOf(AisleSettingsAction.ConfirmDelete), actions)
    }

    @Test
    fun `birlestirme diyalogu kaynagi hedef olarak sunmaz`() = runComposeUiTest {
        setContent(content(loaded().copy(mergingAisleId = customId)))

        onNodeWithTag("merge_target_$customId").assertDoesNotExist()
        onNodeWithTag("merge_target_${GroceryAisle.DAIRY_DELI.name}").assertIsDisplayed()
    }

    @Test
    fun `birlestirme hedefi secmek aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<AisleSettingsAction>()
        setContent(content(loaded().copy(mergingAisleId = customId), actions::add))

        onNodeWithTag("merge_target_${GroceryAisle.DAIRY_DELI.name}").performClick()

        assertEquals(
            listOf(AisleSettingsAction.ConfirmMerge(GroceryAisle.DAIRY_DELI.name)),
            actions,
        )
    }

    /*
     * Adlandırma diyaloğu burada **çizilemiyor** — ve bu, ekranın değil test
     * ortamının sınırı.
     *
     * Ölçüldü: `renamingAisleId` dolu verildiğinde `runComposeUiTest` bir
     * dakika bekleyip `UncompletedCoroutinesError` ile düşüyor. Nedeni
     * `AlertDialog` içindeki `OutlinedTextField`; diyaloğun kendisi sorun değil
     * (silme ve birleştirme diyalogları yukarıda sorunsuz çiziliyor) ve metin
     * alanının kendisi de değil (ekleme satırındaki alan sorunsuz).
     * Bileşimleri Robolectric üstünde hiçbir zaman boşa düşmüyor.
     * `mainClock.autoAdvance = false` denendi, çözmedi.
     *
     * Kombinasyon gerçek cihazda standart ve çalışıyor; bu yüzden ekran
     * değiştirilmedi. Bunun yerine:
     *
     * - "Varsayılan adı kullan" düğmesinin **kuralı** modele taşındı
     *   (`ShoppingAisle.canResetName`) ve orada saf birim testiyle denetleniyor
     *   (`ShoppingAisleTest`). Ekran yalnız bayrağı okuyor.
     * - Diyaloğun gerçekten çizildiği `AisleSettingsDialogTest` ile **cihazda**
     *   doğrulanıyor (`androidTest`, nightly `Device Tests`).
     *
     * Kayıt TEST_LOG'da (5 Eylül 2026): koşulamayan bir denetim sessizce
     * bırakılmadı, karşılığı iki ayrı yerde kuruldu.
     */
}
