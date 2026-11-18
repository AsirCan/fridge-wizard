package com.fridgewizard.app.presentation.ingredients

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.adaptive.assertNoViolations
import com.fridgewizard.app.adaptive.auditAdaptive
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Malzemeler ekranının kiler öneri çipleri için bileşen, erişilebilirlik ve
 * adaptif düzen testleri (issue #199).
 *
 * `ScreenScreenshotTest` altın görüntülerini bozmadan yeni boş durum ve
 * öneri çiplerini %200 yazı ölçeği + 320dp–1280dp matrisinde doğrular.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IngredientsContentTest {

    private val samplePantry = listOf(
        PantryItem(id = "p1", name = "Tuz", addedAtEpochMillis = 0L),
        PantryItem(id = "p2", name = "Zeytinyağı", addedAtEpochMillis = 0L),
        PantryItem(id = "p3", name = "Domates salçası", addedAtEpochMillis = 0L),
    )

    private fun content(
        state: IngredientsUiState,
        onAction: (IngredientsAction) -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                IngredientsContent(
                    state = state,
                    onAction = onAction,
                    onNavigateToRecognition = {},
                    onNavigateToPantry = {},
                )
            }
        }
    }

    @Test
    fun `kiler doluyken bos durumda plurals metin ve ekleme cipleri gosterilir`() = runComposeUiTest {
        val actions = mutableListOf<IngredientsAction>()
        setContent(
            content(
                state = IngredientsUiState(pantryItems = samplePantry),
                onAction = actions::add,
            ),
        )

        onNodeWithText("Kilerinde 3 malzeme var. Birine dokun, listene eklensin.").assertIsDisplayed()
        onNodeWithTag("pantry_suggestions_row").assertIsDisplayed()
        onNode(hasContentDescription("Tuz, listene ekle")).assertIsDisplayed()
        onNode(hasContentDescription("Zeytinyağı, listene ekle")).assertIsDisplayed()

        onNodeWithTag("pantry_suggestion_chip_0").performScrollTo().performClick()

        assertEquals(listOf(IngredientsAction.AddFromPantry("Tuz")), actions)
    }

    @Test
    fun `kiler tek ogeliyken ve ingilizce yerelde tekil plurals metni kullanilir`() = runComposeUiTest {
        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        setContent(
            content(
                state = IngredientsUiState(
                    pantryItems = listOf(PantryItem(id = "p1", name = "Salt", addedAtEpochMillis = 0L)),
                ),
            ),
        )

        onNodeWithText("You have 1 item in your pantry. Tap one to add it to your list.")
            .assertIsDisplayed()
        onNode(hasContentDescription("Salt, add to your list")).assertIsDisplayed()
    }

    @Test
    fun `kiler bosken mevcut bos durum mesaji kalir`() = runComposeUiTest {
        setContent(content(state = IngredientsUiState()))

        onNodeWithText("Henüz malzeme eklenmedi.").assertIsDisplayed()
        assertEquals(0, onAllNodesWithTag("pantry_suggestions_row").fetchSemanticsNodes().size)
    }

    @Test
    fun `liste doluyken kiler oneri cipleri gosterilmez`() = runComposeUiTest {
        setContent(
            content(
                state = IngredientsUiState(
                    ingredients = listOf(Ingredient(id = "i1", name = "Yumurta")),
                    pantryItems = samplePantry,
                ),
            ),
        )

        assertEquals(0, onAllNodesWithTag("pantry_suggestions_row").fetchSemanticsNodes().size)
    }

    @Test
    fun `kiler oneri cipleri 200 yazi olceginde erisilebilirlik kapısından gecer`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditScreen {
                IngredientsContent(
                    state = IngredientsUiState(pantryItems = samplePantry),
                    onAction = {},
                    onNavigateToRecognition = {},
                    onNavigateToPantry = {},
                )
            }.assertNoViolations("Malzemeler — kiler öneri çipleri")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `kiler oneri cipleri tum pencere matrisinde kirpilmaz`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditAdaptive(
                requiredTags = listOf(
                    "ingredients_empty_pantry_prompt",
                    "pantry_suggestions_row",
                    "pantry_suggestion_chip_0",
                    "pantry_suggestion_chip_1",
                    "pantry_suggestion_chip_2",
                    "continue_button",
                ),
            ) {
                IngredientsContent(
                    state = IngredientsUiState(pantryItems = samplePantry),
                    onAction = {},
                    onNavigateToRecognition = {},
                    onNavigateToPantry = {},
                )
            }.assertNoViolations("Malzemeler — kiler öneri çipleri")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
