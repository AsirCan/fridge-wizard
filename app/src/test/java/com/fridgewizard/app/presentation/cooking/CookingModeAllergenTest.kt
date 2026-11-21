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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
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
    fun `ilk adimda alerjen uyarisi ve hatirlatmasi mergeDescendants ile cift okuma yapmadan gorunur`() {
        val state = CookingModeUiState(
            isLoading = false,
            recipe = ScreenshotFixtures.recipe,
            currentStepIndex = 0,
            userAllergens = listOf("süt", "yer fıstığı"),
        )

        runComposeUiTest {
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

            val warningNode = onNodeWithTag("cooking_allergen_section").assertIsDisplayed().fetchSemanticsNode()
            val warningTexts = warningNode.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            val warningDescriptions = warningNode.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            assertTrue("Birleştirilmiş uyarı kartı başlığı içermeli: $warningTexts", warningTexts.contains("Alerjen uyarıları"))
            assertTrue("Birleştirilmiş uyarı kartı metni içermeli: $warningTexts", warningTexts.contains("Süt ürünü içerir"))
            assertTrue("Çift okuma olmaması için mükerrer contentDescription bulunmamalı: $warningDescriptions", warningDescriptions.isEmpty())
            assertNotNull("Uyarı kartında heading semantiği olmalı", warningNode.config.getOrNull(SemanticsProperties.Heading))

            val reminderNode = onNodeWithTag("cooking_allergen_reminder").assertIsDisplayed().fetchSemanticsNode()
            val reminderTexts = reminderNode.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            val reminderDescriptions = reminderNode.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            assertTrue("Hatırlatma kartı ayrı başlık metni taşımalı: $reminderTexts", reminderTexts.contains("Alerjen hatırlatması"))
            assertTrue("Hatırlatma kartı eşleşmeyen alerjeni içermeli: $reminderTexts", reminderTexts.any { it.contains("yer fıstığı") })
            assertTrue("Hatırlatma kartında mükerrer contentDescription bulunmamalı: $reminderDescriptions", reminderDescriptions.isEmpty())
            assertNotNull("Hatırlatma kartında heading semantiği olmalı", reminderNode.config.getOrNull(SemanticsProperties.Heading))
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        CookingModeContent(
                            state = state.copy(userAllergens = listOf("milk", "peanut")),
                            onAction = {},
                            onNavigateBack = {},
                        )
                    }
                }
            }

            val warningTexts = onNodeWithTag("cooking_allergen_section")
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            val reminderTexts = onNodeWithTag("cooking_allergen_reminder")
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            assertEquals("Allergen warnings", warningTexts.first())
            assertEquals("Allergen reminder", reminderTexts.first())
        }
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
    fun `kayitli tarifin displayTitle ve personalNote alanlari ilk adim alerjen taramasina dahil edilir`() =
        runComposeUiTest {
            val baseRecipe = ScreenshotFixtures.recipe.copy(
                title = "Pratik Sos",
                description = "Basit sos",
                usedIngredients = listOf(
                    RecipeIngredient(
                        id = "ing-1",
                        name = "Domates",
                        quantity = 2.0,
                        unit = MeasurementUnit.PIECE,
                    ),
                ),
                missingIngredients = emptyList(),
                steps = listOf(RecipeStep(order = 1, text = "Karıştırıp pişirin.")),
                allergenWarnings = emptyList(),
            )
            val state = CookingModeUiState(
                isLoading = false,
                recipe = baseRecipe,
                currentStepIndex = 0,
                userAllergens = listOf("yer fıstığı", "süt"),
                displayTitle = "Fıstık Ezmeli Sos",
                personalNote = "Servis ederken tereyağı ekle.",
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

            val warningNode = onNodeWithTag("cooking_allergen_section").assertIsDisplayed().fetchSemanticsNode()
            val warningTexts = warningNode.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            assertTrue("Kırmızı uyarı kartı başlığı taşımalı: $warningTexts", warningTexts.contains("Alerjen uyarıları"))
            assertTrue("displayTitle içindeki alerjen yakalanmalı: $warningTexts", warningTexts.any { it.contains("yer fıstığı") })
            assertTrue("personalNote içindeki alerjen yakalanmalı: $warningTexts", warningTexts.any { it.contains("süt") })
            onNodeWithTag("cooking_allergen_reminder").assertDoesNotExist()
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
