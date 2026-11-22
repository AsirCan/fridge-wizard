package com.fridgewizard.app.presentation.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewContent
import com.fridgewizard.app.presentation.recipes.RecipesContent
import com.fridgewizard.app.presentation.recipes.RecipesUiState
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
            val trReminderHeading = onNodeWithText("Alerjen hatırlatması").performScrollTo().assertIsDisplayed()
                .fetchSemanticsNode()
            assertNotNull(trReminderHeading.config.getOrNull(SemanticsProperties.Heading))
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
            val enReminderHeading = onNodeWithText("Allergen reminder").performScrollTo().assertIsDisplayed()
                .fetchSemanticsNode()
            assertNotNull(enReminderHeading.config.getOrNull(SemanticsProperties.Heading))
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

    @Test
    fun `kisisellestirilmis baslik ve kisisel not alerjen taramasina dahil edilir`() {
        val baseRecipe = ScreenshotFixtures.recipe.copy(
            title = "Pratik Sos",
            description = "Basit sos",
            usedIngredients = listOf(
                RecipeIngredient(id = "ing-1", name = "Domates", quantity = 2.0, unit = MeasurementUnit.PIECE),
            ),
            missingIngredients = emptyList(),
            steps = listOf(RecipeStep(order = 1, text = "Karıştırıp pişirin.")),
            allergenWarnings = emptyList(),
        )

        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            RecipeContent(
                                recipe = baseRecipe,
                                title = "Fıstık Ezmeli Sos",
                                personalNote = "Servis ederken tereyağı ekle.",
                                userAllergens = listOf("yer fıstığı", "süt"),
                            )
                        }
                    }
                }
            }

            onNodeWithTag("recipe_allergen_section").performScrollTo().assertIsDisplayed()
            onNodeWithText("yer fıstığı", substring = true).performScrollTo().assertIsDisplayed()
            onNodeWithText("süt", substring = true).performScrollTo().assertIsDisplayed()
            onNodeWithTag("recipe_allergen_reminder").assertDoesNotExist()
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            RecipeContent(
                                recipe = baseRecipe,
                                title = "Peanut Butter Sauce",
                                personalNote = "Finish with butter before serving.",
                                userAllergens = listOf("peanut", "milk"),
                            )
                        }
                    }
                }
            }

            onNodeWithTag("recipe_allergen_section").performScrollTo().assertIsDisplayed()
            onNodeWithText("peanut", substring = true).performScrollTo().assertIsDisplayed()
            onNodeWithText("milk", substring = true).performScrollTo().assertIsDisplayed()
            onNodeWithTag("recipe_allergen_reminder").assertDoesNotExist()
        }
    }

    @Test
    fun `ayni gruba dusen birden fazla alerjen RecipeAllergenScanner uyarisinda anilir ve sessizce dusmez`() {
        val flourRecipe = ScreenshotFixtures.recipe.copy(
            title = "Ev Ekmeği",
            usedIngredients = listOf(
                RecipeIngredient(id = "ing-1", name = "2 su bardağı un", quantity = 2.0, unit = MeasurementUnit.CUP),
            ),
            missingIngredients = emptyList(),
            steps = listOf(RecipeStep(order = 1, text = "Yoğurup pişirin.")),
            allergenWarnings = emptyList(),
        )
        val trEval = RecipeAllergenScanner.evaluate(
            recipe = flourRecipe,
            userAllergens = listOf("arpa", "buğday", "yer fıstığı"),
            language = "tr",
        )
        assertEquals(1, trEval.warnings.size)
        assertTrue(trEval.warnings.single().contains("arpa"))
        assertTrue(trEval.warnings.single().contains("buğday"))
        assertEquals(listOf("yer fıstığı"), trEval.unmatchedAllergens)

        val enEval = RecipeAllergenScanner.evaluate(
            recipe = flourRecipe.copy(
                usedIngredients = listOf(
                    RecipeIngredient(id = "ing-1", name = "butter", quantity = 20.0, unit = MeasurementUnit.GRAM),
                ),
            ),
            userAllergens = listOf("cheese", "butter", "peanut"),
            language = "en",
        )
        assertEquals(1, enEval.warnings.size)
        assertTrue(enEval.warnings.single().contains("cheese"))
        assertTrue(enEval.warnings.single().contains("butter"))
        assertEquals(listOf("peanut"), enEval.unmatchedAllergens)
    }

    @Test
    fun `deterministik uyari baska grubun uyarisini ve hatirlatmasini dusurmez`() {
        val peanutOnlyRecipe = ScreenshotFixtures.recipe.copy(
            title = "Yer Fıstıklı Sos",
            description = "Kremamsı sos",
            usedIngredients = listOf(
                RecipeIngredient(id = "ing-1", name = "100 g yer fıstığı", quantity = 100.0, unit = MeasurementUnit.GRAM),
            ),
            missingIngredients = emptyList(),
            steps = listOf(RecipeStep(order = 1, text = "Karıştırın.")),
            allergenWarnings = emptyList(),
        )
        val peanutOnlyEval = RecipeAllergenScanner.evaluate(
            recipe = peanutOnlyRecipe,
            userAllergens = listOf("fıstık", "Antep fıstığı"),
            language = "tr",
        )
        assertEquals(1, peanutOnlyEval.warnings.size)
        assertTrue(peanutOnlyEval.warnings.single().contains("'fıstık'"))
        assertEquals(listOf("Antep fıstığı"), peanutOnlyEval.unmatchedAllergens)

        // Önceki taramadan kayıtlı deterministik uyarı da başka grubu hatırlatmadan silmemeli.
        val savedDeterministicEval = RecipeAllergenScanner.evaluate(
            recipe = peanutOnlyRecipe.copy(allergenWarnings = peanutOnlyEval.warnings),
            userAllergens = listOf("fıstık", "Antep fıstığı"),
            language = "tr",
        )
        assertEquals(1, savedDeterministicEval.warnings.size)
        assertEquals(listOf("Antep fıstığı"), savedDeterministicEval.unmatchedAllergens)

        val bothRecipe = peanutOnlyRecipe.copy(
            usedIngredients = listOf(
                RecipeIngredient(
                    id = "ing-1",
                    name = "100 g yer fıstığı, 100 g Antep fıstığı",
                    quantity = 200.0,
                    unit = MeasurementUnit.GRAM,
                ),
            ),
        )
        val bothEval = RecipeAllergenScanner.evaluate(
            recipe = bothRecipe,
            userAllergens = listOf("fıstık", "Antep fıstığı"),
            language = "tr",
        )
        assertEquals(2, bothEval.warnings.size)
        assertTrue(bothEval.warnings.any { it.contains("'fıstık'") })
        assertTrue(bothEval.warnings.any { it.contains("'Antep fıstığı'") })
        assertTrue(bothEval.unmatchedAllergens.isEmpty())
    }

    @Test
    fun `import onizleme uyari ve hatirlatma kartlari ayri baslik ve heading semantigi tasir`() {
        val state = ScreenshotFixtures.importPreview.copy(
            allergenWarnings = listOf("Otomatik kontrol: Bu tarif 'gluten' içerebilir."),
            userAllergens = listOf("gluten", "yer fıstığı"),
            unmatchedAllergens = listOf("yer fıstığı"),
        )

        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        ImportPreviewContent(
                            state = state,
                            onAction = {},
                            onNavigateBack = {},
                        )
                    }
                }
            }

            onNodeWithTag("import_allergen_warnings").assertIsDisplayed()
            val warningHeading = onNodeWithText("Alerjen uyarıları").assertIsDisplayed().fetchSemanticsNode()
            assertNotNull(warningHeading.config.getOrNull(SemanticsProperties.Heading))

            onNodeWithTag("import_allergen_reminder").assertIsDisplayed()
            val reminderHeading = onNodeWithText("Alerjen hatırlatması").assertIsDisplayed().fetchSemanticsNode()
            assertNotNull(reminderHeading.config.getOrNull(SemanticsProperties.Heading))
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        ImportPreviewContent(
                            state = state.copy(
                                allergenWarnings = listOf("Automatic check: This recipe may contain 'gluten'."),
                                userAllergens = listOf("gluten", "peanut"),
                                unmatchedAllergens = listOf("peanut"),
                            ),
                            onAction = {},
                            onNavigateBack = {},
                        )
                    }
                }
            }

            val warningHeading = onNodeWithText("Allergen warnings").assertIsDisplayed().fetchSemanticsNode()
            assertNotNull(warningHeading.config.getOrNull(SemanticsProperties.Heading))
            val reminderHeading = onNodeWithText("Allergen reminder").assertIsDisplayed().fetchSemanticsNode()
            assertNotNull(reminderHeading.config.getOrNull(SemanticsProperties.Heading))
        }
    }

    @Test
    fun `ozet karti uc sutunu birlesik semantik durak olarak TR ve EN okunur`() {
        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            RecipeContent(recipe = ScreenshotFixtures.recipe)
                        }
                    }
                }
            }

            onNodeWithTag("recipe_cuisine_badge").assertIsDisplayed()
            onNodeWithText("Vejetaryen").assertIsDisplayed()
            onNodeWithText("2 / 3", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            val summaryChildren = onNodeWithTag("recipe_summary_card")
                .performScrollTo()
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .children
            val columnTexts = summaryChildren.map { child ->
                val descriptions = child.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                val texts = child.config.getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .map { it.text }
                (descriptions + texts).joinToString(" ")
            }.filter { it.isNotBlank() }
            assertEquals(
                listOf("4 porsiyon", "50 dk toplam süre", "Elinizde 3 malzemeden 2 tanesi var"),
                columnTexts,
            )
            onNodeWithTag("recipe_disclaimer").performScrollTo().assertIsDisplayed()
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            RecipeContent(recipe = ScreenshotFixtures.recipe)
                        }
                    }
                }
            }

            onNodeWithText("2 / 3", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            val summaryChildren = onNodeWithTag("recipe_summary_card")
                .performScrollTo()
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .children
            val columnTexts = summaryChildren.map { child ->
                val descriptions = child.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                val texts = child.config.getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .map { it.text }
                (descriptions + texts).joinToString(" ")
            }.filter { it.isNotBlank() }
            assertEquals(
                listOf("4 servings", "50 min total time", "2 of 3 ingredients on hand"),
                columnTexts,
            )
        }
    }

    @Test
    fun `malzeme satirlari ad ve miktari tek semantik durakta birlestirir ve bolum basliklari heading tasir`() =
        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            RecipeContent(recipe = ScreenshotFixtures.recipe)
                        }
                    }
                }
            }

            val headings = listOf(
                ScreenshotFixtures.recipe.title,
                "Elinizdeki malzemeler",
                "Eksik malzemeler",
                "Adımlar",
                "Alerjen uyarıları",
                "Gıda güvenliği",
                "Önemli not",
            )
            headings.forEach { headingText ->
                val node = onNodeWithText(headingText).performScrollTo().assertIsDisplayed().fetchSemanticsNode()
                assertNotNull("$headingText başlığı heading() semantiği taşımalı", node.config.getOrNull(SemanticsProperties.Heading))
            }

            val expectedMergedRows = listOf(
                "Domates" to "3 adet",
                "Kaşar peyniri" to "200 g",
                "Kekik" to "1 çay kaşığı",
            )
            expectedMergedRows.forEach { (name, quantity) ->
                val rowNode = onNodeWithText(name).performScrollTo().assertIsDisplayed().fetchSemanticsNode()
                val mergedTexts = rowNode.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                assertEquals(listOf(name, quantity), mergedTexts)
            }
        }
}
