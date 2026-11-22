package com.fridgewizard.app.presentation.shopping

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Alışveriş listesinin **etkileşim** testleri (issue #28).
 *
 * Kapılar bu ekranı çizerken iki şeyi göremez: (1) işaretleme eyleminin
 * satırın tamamına mı yoksa yalnız onay kutusuna mı bağlı olduğunu — ADR-0013
 * gereği satırın tamamına bağlı olmalı — ve (2) "işaretlileri temizle"
 * düğmesinin işaretli kalem yokken hiç çizilmemesi gerektiğini.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
class ShoppingListContentTest {

    private fun content(
        state: ShoppingListUiState,
        onAction: (ShoppingListAction) -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                ShoppingListContent(state = state, onAction = onAction)
            }
        }
    }

    private fun loaded(
        items: List<com.fridgewizard.app.core.model.ShoppingListItem>,
        grouped: Boolean = true,
        collapsed: Set<String> = emptySet(),
    ) = ShoppingListUiState(
        isLoading = false,
        items = items,
        isGroupedByAisle = grouped,
        collapsedAisleIds = collapsed,
    )

    /**
     * İşaretleme satırın tamamında: kullanıcı kalemin adına dokunarak
     * işaretleyebilir. Eylem yalnız onay kutusunda olsaydı TalkBack iki ayrı
     * düğüm okurdu ve dokunma hedefi 20dp'ye inerdi (issue #15).
     */
    @Test
    fun `kalem satirina dokunmak isaretleme aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(content(loaded(ScreenshotFixtures.shoppingItems), actions::add))

        onNode(isToggleable() and hasText("Kekik", substring = true)).performClick()

        assertEquals(listOf(ShoppingListAction.SetChecked("shp-1", true)), actions)
    }

    /** İşaretli kalem dokunulunca işaret **kalkar** — durum tersine döner. */
    @Test
    fun `isaretli kaleme dokunmak isareti kaldirir`() = runComposeUiTest {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(content(loaded(ScreenshotFixtures.shoppingItems), actions::add))

        onNode(isToggleable() and hasText("Kaşar peyniri", substring = true)).performClick()

        assertEquals(listOf(ShoppingListAction.SetChecked("shp-2", false)), actions)
    }

    /**
     * İşaretli kalem yokken temizleme düğmesi **bestelenmez**. Pasif bir düğme
     * göstermek, kullanıcıya temizlenecek bir şey varmış izlenimi verirdi.
     */
    @Test
    fun `isaretli kalem yokken temizle dugmesi cizilmez`() = runComposeUiTest {
        val unchecked = ScreenshotFixtures.shoppingItems.map { it.copy(isChecked = false) }
        setContent(content(loaded(unchecked)))

        onNodeWithTag("clear_checked_button").assertDoesNotExist()
    }

    @Test
    fun `isaretli kalem varken temizle dugmesi aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(content(loaded(ScreenshotFixtures.shoppingItems), actions::add))

        onNodeWithTag("clear_checked_button").assertIsDisplayed().performClick()
        // Toplu silme geri alınamaz; önce onay istenir, eylem onaydan sonra gider.
        assertEquals(emptyList<ShoppingListAction>(), actions)
        onNodeWithTag("clear_checked_confirm").assertIsDisplayed().performClick()

        assertEquals(listOf(ShoppingListAction.ClearChecked), actions)
    }

    /** Liste boşken ne iskelet ne de temizleme düğmesi; yalnız boş durum. */
    @Test
    fun `liste bosken bos durum gorunur`() = runComposeUiTest {
        setContent(content(loaded(emptyList())))

        onNodeWithTag("shopping_empty").assertIsDisplayed()
        onNodeWithTag("shopping_empty_cta").assertIsDisplayed()
        onNodeWithTag("clear_checked_button").assertDoesNotExist()
    }

    @Test
    fun `bos durum CTA dugmesi mevcut kalem ekleme diyalogunu acar`() = runComposeUiTest {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(content(loaded(emptyList()), actions::add))

        onNodeWithTag("shopping_empty_cta").assertIsDisplayed().performClick()

        assertEquals(listOf(ShoppingListAction.OpenAddDialog), actions)
    }

    // --- Reyon gruplaması (issue #151) ---

    /**
     * Gruplu görünümde her reyonun başlığı çizilir. Fikstür iki kalem taşıyor:
     * kekik baharata, kaşar peyniri şarküteriye düşer.
     */
    @Test
    fun `gruplu gorunumde reyon basliklari cizilir`() = runComposeUiTest {
        setContent(content(loaded(ScreenshotFixtures.shoppingItems)))

        onNodeWithTag("aisle_header_${GroceryAisle.DAIRY_DELI.name}").assertIsDisplayed()
        onNodeWithTag("aisle_header_${GroceryAisle.SPICES_SAUCES.name}").assertIsDisplayed()
    }

    /** Düz listede başlık yok; gruplama tercihi gerçekten görünümü değiştirir. */
    @Test
    fun `duz listede reyon basligi cizilmez`() = runComposeUiTest {
        setContent(content(loaded(ScreenshotFixtures.shoppingItems, grouped = false)))

        onNodeWithTag("aisle_header_${GroceryAisle.SPICES_SAUCES.name}").assertDoesNotExist()
        onNode(isToggleable() and hasText("Kekik", substring = true)).assertIsDisplayed()
    }

    @Test
    fun `reyon basligina dokunmak daraltma aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(content(loaded(ScreenshotFixtures.shoppingItems), actions::add))

        onNodeWithTag("aisle_header_${GroceryAisle.SPICES_SAUCES.name}").performClick()

        assertEquals(
            listOf(ShoppingListAction.ToggleAisleCollapsed(GroceryAisle.SPICES_SAUCES.name)),
            actions,
        )
    }

    /**
     * Daraltılmış reyonun başlığı durur, kalemleri çizilmez — sayaç zaten
     * başlıkta, kullanıcı grubu açmadan ilerlemesini görebiliyor.
     */
    @Test
    fun `daraltilmis reyonun kalemleri cizilmez`() = runComposeUiTest {
        setContent(
            content(
                loaded(
                    ScreenshotFixtures.shoppingItems,
                    collapsed = setOf(GroceryAisle.SPICES_SAUCES.name),
                ),
            ),
        )

        onNodeWithTag("aisle_header_${GroceryAisle.SPICES_SAUCES.name}").assertIsDisplayed()
        onNode(isToggleable() and hasText("Kekik", substring = true)).assertDoesNotExist()
        // Diğer reyon etkilenmez.
        onNode(isToggleable() and hasText("Kaşar peyniri", substring = true)).assertIsDisplayed()
    }

    /** Görünüm anahtarı yalnız dolu listede çizilir. */
    @Test
    fun `liste bosken gruplama anahtari cizilmez`() = runComposeUiTest {
        setContent(content(loaded(emptyList())))

        onNodeWithTag("grouping_toggle_button").assertDoesNotExist()
    }

    @Test
    fun `gruplama anahtari aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(content(loaded(ScreenshotFixtures.shoppingItems), actions::add))

        onNodeWithTag("grouping_toggle_button").assertIsDisplayed().performClick()

        assertEquals(listOf(ShoppingListAction.ToggleGrouping), actions)
    }

    /**
     * Reyon menüsü kalemin reyonunu değiştirir. Menünün açık olup olmadığı MVI
     * durumunda değil, kartın kendi hatırladığı hâlde durur; test de o yüzden
     * önce düğmeye, sonra menü kalemine dokunuyor.
     */
    @Test
    fun `reyon menusunden secim aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(content(loaded(ScreenshotFixtures.shoppingItems), actions::add))

        onNodeWithTag("aisle_menu_button_shp-1").performClick()
        onNodeWithTag("aisle_option_${GroceryAisle.DRY_GOODS.name}").performClick()

        assertEquals(
            listOf(ShoppingListAction.SetAisle("shp-1", GroceryAisle.DRY_GOODS.name)),
            actions,
        )
    }

    // --- Elle ekleme ve düzenleme (issue #239) ---

    /**
     * Düzenleyici gövdesini `BasicAlertDialog` penceresi olmadan çizer.
     *
     * Robolectric JVM ortamında `Dialog` + `OutlinedTextField` bileşimi sonsuz
     * yeniden ölçüm döngüsüne girip `ShadowTrace` kuyruğunu OOM'a taşırıyor ve
     * aynı sınıfın sonraki testlerini de düşürüyor (bkz. `AisleSettingsContentTest`).
     * Bu yüzden form davranışı, doğrulama semantiği ve birim menüsü doğrudan
     * [ShoppingItemEditorDialogContent] üzerinden doğrulanır; pencere
     * sarmalayıcısının gerçek cihazda açılışı instrumented testlerin konusudur.
     */
    private fun editorContent(
        editor: ShoppingItemEditorState,
        onAction: (ShoppingListAction) -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                ShoppingItemEditorDialogContent(editor = editor, onAction = onAction)
            }
        }
    }

    @Test
    fun `kalem ekle dugmesi ekleme diyalogunu acma aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(content(loaded(emptyList()), actions::add))

        onNodeWithTag("shopping_add_item_button").assertIsDisplayed().performClick()

        assertEquals(listOf(ShoppingListAction.OpenAddDialog), actions)
    }

    @Test
    fun `ekleme diyalogu acikken ad bosken kaydet devre disidir`() = runComposeUiTest {
        setContent(editorContent(ShoppingItemEditorState()))

        onNodeWithTag("shopping_editor_dialog").assertIsDisplayed()
        onNodeWithTag("shopping_editor_save_button").assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun `ekleme diyalogunda ad doluyken kaydet etkindir ve aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(
            editorContent(
                editor = ShoppingItemEditorState(nameDraft = "Ekmek", quantityDraft = "1,5"),
                onAction = actions::add,
            ),
        )

        onNodeWithTag("shopping_editor_save_button").assertIsEnabled().performClick()

        assertEquals(listOf(ShoppingListAction.SaveEditor), actions)
    }

    @Test
    fun `gecersiz miktar hata semantigi gosterir ve kaydeti kapatir`() = runComposeUiTest {
        setContent(
            editorContent(
                editor = ShoppingItemEditorState(
                    nameDraft = "Süt",
                    quantityDraft = "abc",
                    quantityError = ShoppingQuantityError.INVALID,
                ),
            ),
        )

        // `supportingText`, `OutlinedTextField`'ın birleşik semantik düğümünde
        // toplanır ve `TestTag` üst düğüme taşınmaz; bu yüzden birleştirilmemiş
        // ağaçtan sorgulanır.
        onNodeWithTag("shopping_editor_quantity_error", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag("shopping_editor_save_button").assertIsNotEnabled()
        val errorSemantic = onNodeWithTag("shopping_editor_quantity_field")
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.Error)
        assertTrue("Miktar alanı hata semantiği taşımalı", !errorSemantic.isNullOrBlank())
    }

    @Test
    fun `duzenle dugmesi kalem adini iceren erisilebilir ad tasir ve aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(content(loaded(ScreenshotFixtures.shoppingItems), actions::add))

        val editNode = onNodeWithTag("shopping_edit_button_shp-1")
        val description = editNode.fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.ContentDescription)
            ?.joinToString(" ")
            .orEmpty()
        assertTrue("Düzenleme açıklaması kalem adını içermeli: $description", description.contains("Kekik"))

        editNode.performClick()
        assertEquals(listOf(ShoppingListAction.OpenEditDialog("shp-1")), actions)
    }

    @Test
    fun `birim secicisi secenekleri acar ve birim degisimi aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<ShoppingListAction>()
        setContent(editorContent(ShoppingItemEditorState(nameDraft = "Un"), actions::add))

        onNodeWithTag("shopping_editor_unit_button").performClick()
        onNodeWithTag("shopping_editor_unit_option_${MeasurementUnit.KILOGRAM.name}").performClick()

        assertEquals(listOf(ShoppingListAction.EditorUnitChanged(MeasurementUnit.KILOGRAM)), actions)
    }
}
