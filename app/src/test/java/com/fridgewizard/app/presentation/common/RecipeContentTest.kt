package com.fridgewizard.app.presentation.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipeStep
import com.fridgewizard.app.presentation.recipes.RecipesContent
import com.fridgewizard.app.presentation.recipes.RecipesUiState
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.shared.measurement.MeasurementUnit
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [RecipeContent] bileşeninin alerjen bölümü görünürlük testleri (issue #233, ADR-0024).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecipeContentTest {

    @Test
    fun `kullanicinin alerjeni varken eslesme yoksa alerjen bolumu TR ve EN sinirli kontrol hatirlatmasi ile gorunur`() {
        val recipeWithoutWarnings = ScreenshotFixtures.recipe.copy(
            title = "Zeytinyağlı Sebze Güveci",
            usedIngredients = listOf(
                RecipeIngredient(id = "ing-1", name = "Domates", quantity = 3.0, unit = MeasurementUnit.PIECE),
            ),
            allergenWarnings = emptyList(),
        )

        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            RecipeContent(
                                recipe = recipeWithoutWarnings,
                                userAllergens = listOf("yer fıstığı", "süt"),
                            )
                        }
                    }
                }
            }

            onNodeWithTag("recipe_allergen_section").performScrollTo().assertIsDisplayed()
            onNodeWithText("Alerjen uyarıları").performScrollTo().assertIsDisplayed()
            onNodeWithText(
                "Otomatik alerjen kontrolü sınırlıdır",
                substring = true,
            ).performScrollTo().assertIsDisplayed()
            onNodeWithText(
                "yer fıstığı, süt",
                substring = true,
            ).performScrollTo().assertIsDisplayed()
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            RecipeContent(
                                recipe = recipeWithoutWarnings,
                                userAllergens = listOf("peanut", "milk"),
                            )
                        }
                    }
                }
            }

            onNodeWithTag("recipe_allergen_section").performScrollTo().assertIsDisplayed()
            onNodeWithText("Allergen warnings").performScrollTo().assertIsDisplayed()
            onNodeWithText(
                "Automatic allergen checking is limited",
                substring = true,
            ).performScrollTo().assertIsDisplayed()
            onNodeWithText(
                "peanut, milk",
                substring = true,
            ).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun `uretimden sonra eklenen alerjen istemcide yeniden taranir ve uyari gosterir`() = runComposeUiTest {
        val pre233Recipe = ScreenshotFixtures.recipe.copy(
            title = "Fıstık Ezmeli Kurabiye",
            usedIngredients = listOf(
                RecipeIngredient(id = "ing-1", name = "Fıstık ezmesi", quantity = 100.0, unit = MeasurementUnit.GRAM),
            ),
            steps = listOf(RecipeStep(order = 1, text = "Fıstık ezmesini karıştırıp pişirin.")),
            allergenWarnings = emptyList(),
        )

        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        RecipeContent(
                            recipe = pre233Recipe,
                            userAllergens = listOf("fıstık"),
                        )
                    }
                }
            }
        }

        onNodeWithTag("recipe_allergen_section").performScrollTo().assertIsDisplayed()
        onNodeWithText("Otomatik kontrol:", substring = true).performScrollTo().assertIsDisplayed()
        onNodeWithText("fıstık", substring = true).performScrollTo().assertIsDisplayed()
        onNodeWithTag("recipe_allergen_reminder").assertDoesNotExist()
    }

    @Test
    fun `bir alerjen uyarisi varken eslesmeyen diger alerjen icin hatirlatma da gorunur`() = runComposeUiTest {
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        RecipeContent(
                            recipe = ScreenshotFixtures.recipe,
                            userAllergens = listOf("süt", "yer fıstığı"),
                        )
                    }
                }
            }
        }

        onNodeWithTag("recipe_allergen_section").performScrollTo().assertIsDisplayed()
        onNodeWithText("Süt ürünü içerir").performScrollTo().assertIsDisplayed()
        onNodeWithTag("recipe_allergen_reminder").performScrollTo().assertIsDisplayed()
        onNodeWithText("yer fıstığı", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `tarifte alerjen uyarisi varken uyari satirlari gorunur`() = runComposeUiTest {
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        RecipeContent(
                            recipe = ScreenshotFixtures.recipe,
                            userAllergens = listOf("süt"),
                        )
                    }
                }
            }
        }

        onNodeWithTag("recipe_allergen_section").performScrollTo().assertIsDisplayed()
        onNodeWithText("Süt ürünü içerir").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `kullanici alerjeni ve tarif uyarisi yoksa alerjen bolumu cizilmez`() = runComposeUiTest {
        val recipeWithoutWarnings = ScreenshotFixtures.recipe.copy(allergenWarnings = emptyList())

        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        RecipeContent(
                            recipe = recipeWithoutWarnings,
                            userAllergens = emptyList(),
                        )
                    }
                }
            }
        }

        onNodeWithTag("recipe_allergen_section").assertDoesNotExist()
    }

    @Test
    fun `alerjen hatirlatma bolumu 200 yazi olceginde erisilebilirlik kapisindan gecer`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditScreen {
                RecipesContent(
                    state = RecipesUiState(
                        recipe = ScreenshotFixtures.recipe.copy(allergenWarnings = emptyList()),
                        userAllergens = listOf("yer fıstığı", "süt"),
                    ),
                    onAction = {},
                    onNavigateBack = {},
                    onStartCooking = { _, _ -> },
                )
            }.assertNoViolations("Tarif ekranı — alerjen hatırlatma bölümü")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
