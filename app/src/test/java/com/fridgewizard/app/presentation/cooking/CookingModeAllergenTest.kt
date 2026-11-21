package com.fridgewizard.app.presentation.cooking

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipeStep
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.shared.measurement.MeasurementUnit
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pişirme modunda alerjen uyarı ve hatırlatma görünürlüğü ile erişilebilirlik
 * denetimleri (issue #233, ADR-0024).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CookingModeAllergenTest {

    @Test
    fun `ilk adimda tarifin alerjen uyarisi ve a11y etiketi gorunur`() = runComposeUiTest {
        val state = CookingModeUiState(
            isLoading = false,
            recipe = ScreenshotFixtures.recipe,
            currentStepIndex = 0,
            userAllergens = listOf("süt", "yer fıstığı"),
        )

        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    CookingModeContent(
                        state = state,
                        onAction = {},
                        onNavigateBack = {},
                    )
                }
            }
        }

        val bannerNode = onNodeWithTag("cooking_allergen_section").assertIsDisplayed().fetchSemanticsNode()
        val descriptions = bannerNode.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        assertTrue(
            "Pişirme modu alerjen kartı erişilebilirlik etiketi taşımalı: $descriptions",
            descriptions.any { it.contains("Süt ürünü içerir") },
        )
        onNodeWithText("Süt ürünü içerir").assertIsDisplayed()
        onNodeWithTag("cooking_allergen_reminder").assertIsDisplayed()
        onNodeWithText("yer fıstığı", substring = true).assertIsDisplayed()
    }

    @Test
    fun `kayitli uyarisi olmayan tarifte sonradan eklenen alerjen istemcide taranip ilk adimda uyari verir`() =
        runComposeUiTest {
            val unscannedRecipe = ScreenshotFixtures.recipe.copy(
                title = "Fıstık Ezmeli Kurabiye",
                usedIngredients = listOf(
                    RecipeIngredient(
                        id = "ing-1",
                        name = "Fıstık ezmesi",
                        quantity = 100.0,
                        unit = MeasurementUnit.GRAM,
                    ),
                ),
                steps = listOf(RecipeStep(order = 1, text = "Fıstık ezmesini karıştırın.")),
                allergenWarnings = emptyList(),
            )
            val state = CookingModeUiState(
                isLoading = false,
                recipe = unscannedRecipe,
                currentStepIndex = 0,
                userAllergens = listOf("fıstık"),
            )

            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        CookingModeContent(
                            state = state,
                            onAction = {},
                            onNavigateBack = {},
                        )
                    }
                }
            }

            onNodeWithTag("cooking_allergen_section").assertIsDisplayed()
            onNodeWithText("Otomatik kontrol:", substring = true).assertIsDisplayed()
        }

    @Test
    fun `alerjen uyarisi ve hatirlatmasi olan pisirme modu 200 yazi olceginde erisilebilirlik kapisindan gecer`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditScreen {
                CookingModeContent(
                    state = CookingModeUiState(
                        isLoading = false,
                        recipe = ScreenshotFixtures.recipe,
                        currentStepIndex = 0,
                        userAllergens = listOf("süt", "yer fıstığı"),
                    ),
                    onAction = {},
                    onNavigateBack = {},
                )
            }.assertNoViolations("Pişirme modu — ilk adım alerjen uyarısı ve hatırlatması")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
