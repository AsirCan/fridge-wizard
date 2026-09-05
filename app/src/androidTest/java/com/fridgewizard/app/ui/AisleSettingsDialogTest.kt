package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.core.model.ShoppingAisle
import com.fridgewizard.app.presentation.aisles.AisleSettingsAction
import com.fridgewizard.app.presentation.aisles.AisleSettingsContent
import com.fridgewizard.app.presentation.aisles.AisleSettingsUiState
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Adlandırma diyaloğunun **cihazda** doğrulanması (issue #154).
 *
 * Neden burada ve JVM kapısında değil: `AlertDialog` içine konan bir
 * `OutlinedTextField`, Robolectric üstünde bileşimi hiçbir zaman boşa
 * düşürmüyor ve `runComposeUiTest` bir dakika sonra
 * `UncompletedCoroutinesError` ile düşüyor (ölçüldü, 5 Eylül 2026;
 * `mainClock.autoAdvance = false` de çözmedi). Diyaloğun kendisi ya da metin
 * alanının kendisi tek başına sorun değil — yalnız bileşimleri.
 *
 * Kombinasyon gerçek Android'de standart bir kalıp. Bu yüzden ekran
 * değiştirilmedi, denetim gerçek çerçevenin koştuğu yere taşındı.
 *
 * **Bu test nightly `Device Tests` ile koşar ve o iş required check değildir.**
 */
@RunWith(AndroidJUnit4::class)
class AisleSettingsDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val aisles: List<ShoppingAisle> = ShoppingAisle.defaults()

    private fun renamingState(customName: String? = null) = AisleSettingsUiState(
        isLoading = false,
        aisles = aisles.map {
            if (it.builtIn == GroceryAisle.PRODUCE) it.copy(customName = customName) else it
        },
        renamingAisleId = GroceryAisle.PRODUCE.name,
        renameDraft = customName.orEmpty(),
    )

    private fun setContent(
        state: AisleSettingsUiState,
        onAction: (AisleSettingsAction) -> Unit = {},
    ) {
        composeRule.setContent {
            FridgeWizardTheme {
                AisleSettingsContent(state = state, onAction = onAction, onNavigateBack = {})
            }
        }
    }

    /** Diyalog gerçekten çiziliyor ve metin alanı görünür. */
    @Test
    fun renameDialogRendersWithTextField() {
        setContent(renamingState())

        composeRule.onNodeWithTag("rename_aisle_field").assertIsDisplayed()
        composeRule.onNodeWithTag("rename_confirm_button").assertIsDisplayed()
        composeRule.onNodeWithTag("rename_cancel_button").assertIsDisplayed()
    }

    /** Yazılan metin aksiyona dönüşüyor. */
    @Test
    fun typingEmitsRenameDraftChanged() {
        val actions = mutableListOf<AisleSettingsAction>()
        setContent(renamingState(), actions::add)

        composeRule.onNodeWithTag("rename_aisle_field").performTextReplacement("Sebze-Meyve")

        assertTrue(
            "yazma RenameDraftChanged üretmeli, üretilen: $actions",
            actions.any { it is AisleSettingsAction.RenameDraftChanged },
        )
    }

    @Test
    fun confirmEmitsConfirmRename() {
        val actions = mutableListOf<AisleSettingsAction>()
        setContent(renamingState(customName = "Sebze-Meyve"), actions::add)

        composeRule.onNodeWithTag("rename_confirm_button").performClick()

        assertEquals(listOf(AisleSettingsAction.ConfirmRename), actions)
    }

    /**
     * "Varsayılan adı kullan" yalnız adlandırılmış yerleşik reyonda çıkar.
     * Kural `ShoppingAisle.canResetName`'de ve orada birim testi var; burada
     * ekranın onu gerçekten okuduğu doğrulanıyor.
     */
    @Test
    fun resetButtonAppearsOnlyForRenamedBuiltIn() {
        val actions = mutableListOf<AisleSettingsAction>()
        setContent(renamingState(customName = "Sebze-Meyve"), actions::add)

        composeRule.onNodeWithTag("rename_reset_button").assertIsDisplayed().performClick()

        assertEquals(listOf(AisleSettingsAction.ResetNameToDefault), actions)
    }

    @Test
    fun resetButtonHiddenWhenNameIsDefault() {
        setContent(renamingState(customName = null))

        composeRule.onNodeWithTag("rename_reset_button").assertDoesNotExist()
    }
}
