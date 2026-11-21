package com.fridgewizard.app.presentation.saved

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.SavedRecipe
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SavedRecipeDetailContentTest {

    private fun detailContent(
        saved: SavedRecipe,
        userAllergens: List<String> = emptyList(),
        onShareImage: (Recipe) -> Unit = {},
        onShareText: (String, String) -> Unit = { _, _ -> },
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                SavedRecipeDetailContent(
                    recipeId = saved.recipe.id,
                    state = SavedRecipeDetailUiState(
                        isLoading = false,
                        recipe = saved,
                        userAllergens = userAllergens,
                    ),
                    onNavigateBack = {},
                    onStartCooking = { _, _ -> },
                    onShareImage = onShareImage,
                    onShareText = onShareText,
                )
            }
        }
    }

    @Test
    fun `kisisellestirilmis detayda displayTitle rozet ve Notun bolumu gosterilir`() = runComposeUiTest {
        val saved = SavedRecipe(
            recipe = ScreenshotFixtures.recipe.copy(title = "Orijinal AI Başlığı"),
            userTitle = "Annemin usulü güveç",
            userNote = "Tuzu az, biberi unutma",
            cookCount = 3,
        )
        setContent(detailContent(saved))

        onNodeWithText("Annemin usulü güveç").assertIsDisplayed()
        onNodeWithText("Orijinal AI Başlığı").assertDoesNotExist()
        onNodeWithContentDescription("Senin sürümün, 3 kez pişirdin").assertIsDisplayed()
        onNodeWithTag("saved_user_note_section").assertIsDisplayed()
        onNodeWithTag("saved_user_note_text").assertIsDisplayed()
        onNodeWithText("Notun").assertIsDisplayed()
        onNodeWithText("Tuzu az, biberi unutma").assertIsDisplayed()
    }

    @Test
    fun `not yoksa Notun bolumu cizilmez ve paylasim onay diyalogu acilmaz`() = runComposeUiTest {
        val shared = mutableListOf<Pair<String, String>>()
        val saved = SavedRecipe(
            recipe = ScreenshotFixtures.recipe.copy(title = "Orijinal AI Başlığı"),
            userTitle = "Benim güvecim",
            userNote = null,
            cookCount = 1,
        )
        setContent(detailContent(saved, onShareText = { s, t -> shared += s to t }))

        onNodeWithTag("saved_user_note_section").assertDoesNotExist()

        onNodeWithTag("share_button").performClick()
        onNodeWithTag("share_as_text_option").performClick()

        onNodeWithTag("share_note_dialog").assertDoesNotExist()
        assertEquals(1, shared.size)
        assertEquals("Benim güvecim", shared.single().first)
        assertTrue(shared.single().second.startsWith("Benim güvecim\n"))
        assertFalse(shared.single().second.contains("Notun"))
    }

    @Test
    fun `not varsa paylasim diyalogu varsayilan kapali acilir ve onayla not eklenir`() = runComposeUiTest {
        val shared = mutableListOf<Pair<String, String>>()
        var densityPx = 1f
        val saved = SavedRecipe(
            recipe = ScreenshotFixtures.recipe,
            userTitle = "Benim güvecim",
            userNote = "Tuzu az, biberi unutma",
            cookCount = 2,
        )
        setContent {
            densityPx = LocalDensity.current.density
            detailContent(saved, onShareText = { s, t -> shared += s to t })()
        }

        // İlk deneme: onay kutusuna dokunmadan paylaş — not dahil olmamalı.
        onNodeWithTag("share_button").performClick()
        onNodeWithTag("share_as_text_option").performClick()
        onNodeWithTag("share_note_dialog").assertIsDisplayed()
        onNodeWithTag("share_include_note_row").assertIsOff()

        val rowBounds = onNodeWithTag("share_include_note_row").fetchSemanticsNode().boundsInRoot
        assertTrue("Satır dokunma hedefi en az 48dp olmalı", rowBounds.height / densityPx >= 48f)

        onNodeWithTag("share_note_confirm").performClick()
        assertEquals(1, shared.size)
        assertEquals("Benim güvecim", shared[0].first)
        assertFalse(shared[0].second.contains("Tuzu az"))

        // İkinci deneme: satırın tamamına dokunarak kutuyu aç — not dahil edilmeli.
        onNodeWithTag("share_button").performClick()
        onNodeWithTag("share_as_text_option").performClick()
        onNodeWithTag("share_include_note_row").assertIsOff()
        onNodeWithTag("share_include_note_row").performClick()
        onNodeWithTag("share_include_note_row").assertIsOn()
        onNodeWithTag("share_note_confirm").performClick()

        assertEquals(2, shared.size)
        assertEquals("Benim güvecim", shared[1].first)
        assertTrue(shared[1].second.contains("Notun\nTuzu az, biberi unutma"))
    }

    @Test
    fun `gorsel paylasim da displayTitle basligini kullanir`() = runComposeUiTest {
        val sharedRecipes = mutableListOf<Recipe>()
        val saved = SavedRecipe(
            recipe = ScreenshotFixtures.recipe.copy(title = "Orijinal Başlık"),
            userTitle = "Özel Başlığım",
            userNote = "Tuzu az",
        )
        setContent(detailContent(saved, onShareImage = { sharedRecipes += it }))

        onNodeWithTag("share_button").performClick()
        onNodeWithTag("share_as_image_option").performClick()

        assertEquals(1, sharedRecipes.size)
        assertEquals("Özel Başlığım", sharedRecipes.single().title)
    }

    @Test
    fun `kisisellestirilmis detay erisilebilirlik kapısından gecer`() {
        val saved = ScreenshotFixtures.personalizedSavedRecipes.first()
        auditScreen {
            SavedRecipeDetailContent(
                recipeId = saved.recipe.id,
                state = SavedRecipeDetailUiState(isLoading = false, recipe = saved),
                onNavigateBack = {},
                onStartCooking = { _, _ -> },
            )
        }.assertNoViolations("Kayıtlı tarif detayı — sahiplenilmiş")
    }

    @Test
    fun `kayitli tarif detayinda kullanici alerjeni varken uyari bos olsa da alerjen bolumu gorunur`() = runComposeUiTest {
        val saved = SavedRecipe(
            recipe = ScreenshotFixtures.recipe.copy(allergenWarnings = emptyList()),
        )
        setContent(detailContent(saved, userAllergens = listOf("yer fıstığı")))

        onNodeWithTag("recipe_allergen_section").performScrollTo().assertIsDisplayed()
        onNodeWithText("yer fıstığı", substring = true).performScrollTo().assertIsDisplayed()
    }
}
