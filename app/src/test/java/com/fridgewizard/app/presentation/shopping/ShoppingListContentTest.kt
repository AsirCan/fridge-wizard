package com.fridgewizard.app.presentation.shopping

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithTag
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

    private fun loaded(items: List<com.fridgewizard.app.core.model.ShoppingListItem>) =
        ShoppingListUiState(isLoading = false, items = items)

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

        assertEquals(listOf(ShoppingListAction.ClearChecked), actions)
    }

    /** Liste boşken ne iskelet ne de temizleme düğmesi; yalnız boş durum. */
    @Test
    fun `liste bosken bos durum gorunur`() = runComposeUiTest {
        setContent(content(loaded(emptyList())))

        onNodeWithTag("shopping_empty").assertIsDisplayed()
        onNodeWithTag("clear_checked_button").assertDoesNotExist()
    }
}
