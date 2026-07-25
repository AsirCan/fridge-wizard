package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeIngredient
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.model.RecipeStep
import com.fridgewizard.app.presentation.common.RecipeContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Guardrail testi (issue #10): tıbbi/alerjen feragat metni backend yanıtından
 * bağımsızdır ve HER tarifte görünür — alerjen uyarısı veya güvenlik notu
 * olmayan tarifte bile. Hiçbir kod yolu bu kartı düşüremez.
 */
@RunWith(AndroidJUnit4::class)
class RecipeContentDisclaimerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun recipe(
        allergenWarnings: List<String> = emptyList(),
        safetyNotes: List<String> = emptyList(),
    ) = Recipe(
        id = "rcp-test",
        title = "Test tarifi",
        description = "Açıklama",
        language = RecipeLanguage.TURKISH,
        servings = 2,
        prepTimeMinutes = 5,
        cookTimeMinutes = 10,
        usedIngredients = listOf(RecipeIngredient(id = "i1", name = "domates", quantity = null, unit = null)),
        missingIngredients = emptyList(),
        steps = listOf(RecipeStep(order = 1, text = "Pişirin.")),
        difficulty = "easy",
        cuisine = "Türk mutfağı",
        dietTags = emptyList(),
        allergenWarnings = allergenWarnings,
        safetyNotes = safetyNotes,
    )

    @Test
    fun disclaimerIsAlwaysVisible_evenWithoutWarnings() {
        composeRule.setContent { RecipeContent(recipe = recipe()) }

        composeRule.onNodeWithTag("recipe_disclaimer").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun disclaimerIsVisible_withAllWarningSectionsPresent() {
        composeRule.setContent {
            RecipeContent(
                recipe = recipe(
                    allergenWarnings = listOf("Fındık uyarısı"),
                    safetyNotes = listOf("İyice pişirin."),
                ),
            )
        }

        composeRule.onNodeWithTag("recipe_disclaimer").performScrollTo().assertIsDisplayed()
    }

    /** Mutfak rozeti (issue #23): tarif mutfağı meta satırında görünür. */
    @Test
    fun cuisineBadgeIsDisplayed() {
        composeRule.setContent { RecipeContent(recipe = recipe()) }

        composeRule.onNodeWithTag("recipe_cuisine_badge").assertIsDisplayed()
    }
}
