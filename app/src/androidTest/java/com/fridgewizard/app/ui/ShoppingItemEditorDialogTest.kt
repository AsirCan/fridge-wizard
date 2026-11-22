package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.presentation.shopping.ShoppingItemEditorState
import com.fridgewizard.app.presentation.shopping.ShoppingListAction
import com.fridgewizard.app.presentation.shopping.ShoppingListContent
import com.fridgewizard.app.presentation.shopping.ShoppingListUiState
import com.fridgewizard.app.presentation.shopping.ShoppingQuantityError
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Alışveriş kalemi düzenleyici diyaloğunun **cihazda** doğrulanması (issue #239).
 *
 * Neden burada ve JVM kapısında değil: `AlertDialog`/`BasicAlertDialog`
 * penceresi içine konan bir `OutlinedTextField`, Robolectric üstünde bileşimi
 * hiçbir zaman boşa düşürmüyor ve test `UncompletedCoroutinesError` ile
 * düşüyor (bkz. `AisleSettingsContentTest` ve `AisleSettingsDialogTest`
 * başlıkları). Bu yüzden diyaloğun gerçekten bir pencere olarak açıldığı
 * yalnız gerçek Android çerçevesinde sınanabilir.
 *
 * Ekranın durumsuz gövdesi ([ShoppingListContent]) çizilir; diyalog
 * `state.editor` dolu olduğunda üretimdeki `ShoppingItemEditorDialog`
 * sarmalayıcısıyla açılır.
 *
 * **Bu test nightly `Device Tests` ile koşar ve o iş required check değildir.**
 */
@RunWith(AndroidJUnit4::class)
class ShoppingItemEditorDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** Adı dolu, geçerli bir düzenleme durumu. */
    private fun validEditor(
        nameDraft: String = "Süt",
        quantityError: ShoppingQuantityError? = null,
    ) = ShoppingItemEditorState(
        editingItemId = "item-1",
        nameDraft = nameDraft,
        quantityDraft = "2",
        quantityError = quantityError,
    )

    private fun setContent(
        editor: ShoppingItemEditorState,
        onAction: (ShoppingListAction) -> Unit = {},
    ) {
        composeRule.setContent {
            FridgeWizardTheme {
                ShoppingListContent(
                    state = ShoppingListUiState(isLoading = false, editor = editor),
                    onAction = onAction,
                )
            }
        }
    }

    /** Diyalog pencere olarak açılıyor, ad alanı görünüyor ve yazma aksiyona dönüşüyor. */
    @Test
    fun dialogOpensTypingEmitsEditorNameChangedAndSaveEmitsSaveEditor() {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(validEditor(), actions::add)

        composeRule.onNodeWithTag("shopping_editor_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("shopping_editor_name_field").assertIsDisplayed()

        composeRule.onNodeWithTag("shopping_editor_name_field")
            .performTextReplacement("Ekmek")

        assertTrue(
            "yazma EditorNameChanged üretmeli, üretilen: $actions",
            actions.any { it == ShoppingListAction.EditorNameChanged("Ekmek") },
        )

        composeRule.onNodeWithTag("shopping_editor_save_button")
            .assertIsEnabled()
            .performClick()

        // Metin alanı birden fazla `onValueChange` yayabilir; kaydetme son
        // aksiyon olmalı, aradaki yazma olayları testi kırmamalı.
        assertEquals(ShoppingListAction.SaveEditor, actions.last())
    }

    /** Miktar geçersizken hata metni görünür ve kaydetme devre dışıdır. */
    @Test
    fun invalidQuantityShowsErrorAndDisablesSave() {
        setContent(validEditor(quantityError = ShoppingQuantityError.INVALID))

        // Material 3 OutlinedTextField supportingText düğümünü birleştirdiği için etiket yalnız birleşmemiş ağaçta bulunur.
        composeRule.onNodeWithTag("shopping_editor_quantity_error", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("shopping_editor_save_button").assertIsNotEnabled()
    }

    /** İptal düğmesi kapatma aksiyonunu üretiyor. */
    @Test
    fun cancelEmitsDismissEditor() {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(validEditor(), actions::add)

        composeRule.onNodeWithTag("shopping_editor_cancel_button")
            .assertIsEnabled()
            .performClick()

        assertEquals(listOf(ShoppingListAction.DismissEditor), actions)
    }
}
