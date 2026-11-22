package com.fridgewizard.app.presentation.report

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.model.RecipeHistoryEntry
import com.fridgewizard.app.core.model.SavedRecipe
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewContent
import com.fridgewizard.app.presentation.recipes.RecipesAction
import com.fridgewizard.app.presentation.recipes.RecipesContent
import com.fridgewizard.app.presentation.recipes.RecipesUiState
import com.fridgewizard.app.presentation.saved.HistoryRecipeDetailAction
import com.fridgewizard.app.presentation.saved.HistoryRecipeDetailContent
import com.fridgewizard.app.presentation.saved.HistoryRecipeDetailUiState
import com.fridgewizard.app.presentation.saved.SavedRecipeDetailAction
import com.fridgewizard.app.presentation.saved.SavedRecipeDetailContent
import com.fridgewizard.app.presentation.saved.SavedRecipeDetailUiState
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.shared.contract.ReportReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * AI içerik bildirimi Compose UI, görünürlük ve erişilebilirlik testleri
 * (issue #235, ADR-0025, ADR-0013).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReportRecipeContentTest {

    // ── Görünürlük kuralları (ADR-0025 Karar 4) ─────────────────────────────

    @Test
    fun `bildirim eylemi tarif onerisi ekraninda gorunur`() = runComposeUiTest {
        val actions = mutableListOf<RecipeReportAction>()
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    RecipesContent(
                        state = RecipesUiState(recipe = ScreenshotFixtures.recipe),
                        onAction = {},
                        onNavigateBack = {},
                        onStartCooking = { _, _ -> },
                        onReportAction = actions::add,
                    )
                }
            }
        }

        onNodeWithTag("report_recipe_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf<RecipeReportAction>(RecipeReportAction.Open), actions)
    }

    @Test
    fun `bildirim eylemi gecmis tarif detayinda gorunur`() = runComposeUiTest {
        val actions = mutableListOf<RecipeReportAction>()
        val entry = RecipeHistoryEntry(ScreenshotFixtures.recipe, ScreenshotFixtures.FIXED_NOW_MILLIS)
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    HistoryRecipeDetailContent(
                        recipeId = entry.recipe.id,
                        state = HistoryRecipeDetailUiState(isLoading = false, history = listOf(entry)),
                        onAction = {},
                        onNavigateBack = {},
                        onStartCooking = { _, _ -> },
                        onReportAction = actions::add,
                    )
                }
            }
        }

        onNodeWithTag("report_recipe_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf<RecipeReportAction>(RecipeReportAction.Open), actions)
    }

    @Test
    fun `bildirim eylemi AI ile uretilmis kayitli tarifte gorunur`() = runComposeUiTest {
        val actions = mutableListOf<RecipeReportAction>()
        val savedAi = SavedRecipe(recipe = ScreenshotFixtures.recipe, sourceUrl = null)
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    SavedRecipeDetailContent(
                        recipeId = savedAi.recipe.id,
                        state = SavedRecipeDetailUiState(isLoading = false, recipe = savedAi),
                        onNavigateBack = {},
                        onStartCooking = { _, _ -> },
                        onReportAction = actions::add,
                    )
                }
            }
        }

        onNodeWithTag("report_recipe_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf<RecipeReportAction>(RecipeReportAction.Open), actions)
    }

    @Test
    fun `bildirim eylemi ice aktarilmis kayitli tarifte gizlidir`() = runComposeUiTest {
        val imported = SavedRecipe(
            recipe = ScreenshotFixtures.recipe,
            sourceUrl = "https://ornek-yemek-tarifleri.com/tarifler/guvec",
        )
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    SavedRecipeDetailContent(
                        recipeId = imported.recipe.id,
                        state = SavedRecipeDetailUiState(isLoading = false, recipe = imported),
                        onNavigateBack = {},
                        onStartCooking = { _, _ -> },
                    )
                }
            }
        }

        onNodeWithTag("report_recipe_button").assertDoesNotExist()
    }

    @Test
    fun `bildirim eylemi ice aktarma onizleme ekraninda gizlidir`() = runComposeUiTest {
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    ImportPreviewContent(
                        state = ScreenshotFixtures.importPreview,
                        onAction = {},
                        onNavigateBack = {},
                    )
                }
            }
        }

        onNodeWithTag("report_recipe_button").assertDoesNotExist()
    }

    // ── Bildirim alt sayfası etkileşim ve semantik testleri ─────────────────

    @Test
    fun `neden secilmeden gonder pasif secilince aktif ve RadioButton semantigi tasir`() = runComposeUiTest {
        val selectedReasons = mutableListOf<ReportReason>()
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    ReportRecipeSheetContent(
                        state = RecipeReportUiState(isSheetOpen = true, selectedReason = null),
                        onSelectReason = selectedReasons::add,
                        onCommentChange = {},
                        onSubmit = {},
                        onDismiss = {},
                        onHideRecipe = {},
                    )
                }
            }
        }

        onNodeWithTag("report_submit_button").performScrollTo().assertIsNotEnabled()
        onNodeWithTag("report_comment_counter", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        onNodeWithText("0 / 500", useUnmergedTree = true).assertIsDisplayed()

        val radioNode = onNodeWithTag("report_reason_wrong_allergen").fetchSemanticsNode()
        assertEquals(Role.RadioButton, radioNode.config.getOrNull(SemanticsProperties.Role))
        assertEquals(false, radioNode.config.getOrNull(SemanticsProperties.Selected))

        onNodeWithTag("report_reason_wrong_allergen").performClick()
        assertEquals(listOf(ReportReason.WRONG_ALLERGEN), selectedReasons)
    }

    @Test
    fun `neden seciliyken gonder etkin yuklenirken pasif olur`() = runComposeUiTest {
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    ReportRecipeSheetContent(
                        state = RecipeReportUiState(
                            isSheetOpen = true,
                            selectedReason = ReportReason.HARMFUL,
                            isSubmitting = false,
                        ),
                        onSelectReason = {},
                        onCommentChange = {},
                        onSubmit = {},
                        onDismiss = {},
                        onHideRecipe = {},
                    )
                }
            }
        }

        onNodeWithTag("report_submit_button").performScrollTo().assertIsEnabled()
    }

    @Test
    fun `gonderim surerken yukleniyor gostergesi gorunur ve dugme pasiftir`() = runComposeUiTest {
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    ReportRecipeSheetContent(
                        state = RecipeReportUiState(
                            isSheetOpen = true,
                            selectedReason = ReportReason.HARMFUL,
                            isSubmitting = true,
                        ),
                        onSelectReason = {},
                        onCommentChange = {},
                        onSubmit = {},
                        onDismiss = {},
                        onHideRecipe = {},
                    )
                }
            }
        }

        onNodeWithTag("report_submitting_indicator").performScrollTo().assertIsDisplayed()
        onNodeWithTag("report_submit_button").assertIsNotEnabled()
    }

    @Test
    fun `429 hatasinda anlasilir mesaj ve yeniden dene gosterilir`() = runComposeUiTest {
        var retried = 0
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    ReportRecipeSheetContent(
                        state = RecipeReportUiState(
                            isSheetOpen = true,
                            selectedReason = ReportReason.INCORRECT,
                            error = AppError.RateLimited(60),
                        ),
                        onSelectReason = {},
                        onCommentChange = {},
                        onSubmit = { retried++ },
                        onDismiss = {},
                        onHideRecipe = {},
                    )
                }
            }
        }

        onNodeWithTag("report_error_banner").performScrollTo().assertIsDisplayed()
        onNodeWithText("Yeniden dene").performScrollTo().assertIsDisplayed()
        onNodeWithTag("report_submit_button").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun `basarida tesekkur mesaji ve tarifi gizle secenegi gorunur`() = runComposeUiTest {
        var hid = 0
        var closed = 0
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    ReportRecipeSheetContent(
                        state = RecipeReportUiState(
                            isSheetOpen = true,
                            selectedReason = ReportReason.HARMFUL,
                            isSubmitted = true,
                        ),
                        onSelectReason = {},
                        onCommentChange = {},
                        onSubmit = {},
                        onDismiss = { closed++ },
                        onHideRecipe = { hid++ },
                    )
                }
            }
        }

        onNodeWithTag("report_success_title").assertIsDisplayed()
        onNodeWithTag("report_hide_recipe_button").assertIsDisplayed().performClick()
        onNodeWithTag("report_done_button").assertIsDisplayed().performClick()
        assertEquals(1, hid)
        assertEquals(1, closed)
    }

    @Test
    fun `kayitli ve gecmis detayda tarifi gizleme onay ile silme aksiyonu verir`() = runComposeUiTest {
        val savedActions = mutableListOf<SavedRecipeDetailAction>()
        val savedAi = SavedRecipe(recipe = ScreenshotFixtures.recipe, sourceUrl = null)
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    SavedRecipeDetailContent(
                        recipeId = savedAi.recipe.id,
                        state = SavedRecipeDetailUiState(isLoading = false, recipe = savedAi),
                        onNavigateBack = {},
                        onStartCooking = { _, _ -> },
                        onAction = savedActions::add,
                        reportState = RecipeReportUiState(
                            isSheetOpen = false,
                            isSubmitted = true,
                            showHideConfirmDialog = true,
                        ),
                    )
                }
            }
        }

        onNodeWithTag("report_hide_confirm_dialog").assertIsDisplayed()
        onNodeWithTag("report_hide_confirm_button").performClick()
        assertEquals(listOf<SavedRecipeDetailAction>(SavedRecipeDetailAction.DeleteRecipe), savedActions)
    }

    @Test
    fun `gecmis detayda gizleme onayi DeleteRecipe aksiyonu verir`() = runComposeUiTest {
        val historyActions = mutableListOf<HistoryRecipeDetailAction>()
        val entry = RecipeHistoryEntry(ScreenshotFixtures.recipe, ScreenshotFixtures.FIXED_NOW_MILLIS)
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    HistoryRecipeDetailContent(
                        recipeId = entry.recipe.id,
                        state = HistoryRecipeDetailUiState(isLoading = false, history = listOf(entry)),
                        onAction = historyActions::add,
                        onNavigateBack = {},
                        onStartCooking = { _, _ -> },
                        reportState = RecipeReportUiState(
                            isSheetOpen = false,
                            isSubmitted = true,
                            showHideConfirmDialog = true,
                        ),
                    )
                }
            }
        }

        onNodeWithTag("report_hide_confirm_dialog").assertIsDisplayed()
        onNodeWithTag("report_hide_confirm_button").performClick()
        assertEquals(
            listOf<HistoryRecipeDetailAction>(HistoryRecipeDetailAction.DeleteRecipe(entry.recipe.id)),
            historyActions,
        )
    }

    // ── Erişilebilirlik ve Tab odak sırası (ADR-0013) ───────────────────────

    @Test
    fun `bildirim sayfasi hata ve basari halleri erisilebilirlik kapisindan gecer`() {
        auditScreen {
            ReportRecipeSheetContent(
                state = RecipeReportUiState(
                    isSheetOpen = true,
                    selectedReason = ReportReason.WRONG_ALLERGEN,
                    comment = "Alerjen bilgisi eksik.",
                    error = AppError.RateLimited(60),
                ),
                onSelectReason = {},
                onCommentChange = {},
                onSubmit = {},
                onDismiss = {},
                onHideRecipe = {},
            )
        }.assertNoViolations("AI içerik bildirimi — hata hâli")

        auditScreen {
            ReportRecipeSheetContent(
                state = RecipeReportUiState(
                    isSheetOpen = true,
                    selectedReason = ReportReason.WRONG_ALLERGEN,
                    isSubmitted = true,
                ),
                onSelectReason = {},
                onCommentChange = {},
                onSubmit = {},
                onDismiss = {},
                onHideRecipe = {},
            )
        }.assertNoViolations("AI içerik bildirimi — başarı hâli")
    }

    @Test
    @Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h1400dp-xhdpi")
    fun `bildirim formunda Tab odak sirasi donguye girmeden ilerler`() = runComposeUiTest {
        lateinit var focusManager: FocusManager
        lateinit var inputModeManager: InputModeManager
        setContent {
            focusManager = LocalFocusManager.current
            inputModeManager = LocalInputModeManager.current
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    Column {
                        Button(
                            onClick = {},
                            modifier = Modifier.testTag("outside_before"),
                        ) { Text("Önceki") }
                        ReportRecipeSheetContent(
                            state = RecipeReportUiState(
                                isSheetOpen = true,
                                selectedReason = ReportReason.HARMFUL,
                            ),
                            onSelectReason = {},
                            onCommentChange = {},
                            onSubmit = {},
                            onDismiss = {},
                            onHideRecipe = {},
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {},
                            modifier = Modifier.testTag("outside_after"),
                        ) { Text("Sonraki") }
                    }
                }
            }
        }

        runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }

        val orderedTags = listOf(
            "report_reason_harmful",
            "report_reason_wrong_allergen",
            "report_reason_inappropriate",
            "report_reason_incorrect",
            "report_reason_other",
            "report_comment_field",
            "report_submit_button",
            "report_cancel_button",
        )

        onNodeWithTag(orderedTags.first()).requestFocus()
        onNodeWithTag(orderedTags.first()).assertIsFocused()

        val visited = mutableSetOf(orderedTags.first())
        for (index in 1 until orderedTags.size) {
            val moved = runOnIdle { focusManager.moveFocus(FocusDirection.Next) }
            assertTrue("Odak ${orderedTags[index]} öğesine ilerlemeli", moved)
            onNodeWithTag(orderedTags[index]).assertIsFocused()
            assertTrue(
                "Odak sırası döngüye girmemeli: ${orderedTags[index]}",
                visited.add(orderedTags[index]),
            )
        }

        // Son düğmeden ileri gidildiğinde form dışına çıkmalı, başa sarmamalı (WCAG 2.1.2).
        runOnIdle { focusManager.moveFocus(FocusDirection.Next) }
        onNodeWithTag(orderedTags.first()).assertIsNotFocused()
        onNodeWithTag("outside_after").assertIsFocused()

        // İlk öğeden geri gidildiğinde de form dışına çıkmalı, sona sarmamalı.
        onNodeWithTag(orderedTags.first()).requestFocus()
        runOnIdle { focusManager.moveFocus(FocusDirection.Previous) }
        onNodeWithTag(orderedTags.last()).assertIsNotFocused()
        onNodeWithTag("outside_before").assertIsFocused()
    }

    @Test
    fun `tarif onerisi ekraninda tarifi gizle onay kutusu acar ve onayda HideReportedRecipe aksiyonu verir`() =
        runComposeUiTest {
            val recipeActions = mutableListOf<RecipesAction>()
            val reportActions = mutableListOf<RecipeReportAction>()
            var navigatedBack = 0

            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        RecipesContent(
                            state = RecipesUiState(recipe = ScreenshotFixtures.recipe),
                            onAction = recipeActions::add,
                            onNavigateBack = { navigatedBack++ },
                            onStartCooking = { _, _ -> },
                            reportState = RecipeReportUiState(
                                recipeId = ScreenshotFixtures.recipe.id,
                                isSheetOpen = false,
                                isSubmitted = true,
                                showHideConfirmDialog = true,
                            ),
                            onReportAction = reportActions::add,
                        )
                    }
                }
            }

            onNodeWithTag("report_hide_confirm_dialog").assertIsDisplayed()
            onNodeWithTag("report_hide_confirm_button").performClick()

            assertEquals(listOf<RecipesAction>(RecipesAction.HideReportedRecipe), recipeActions)
            assertEquals(listOf<RecipeReportAction>(RecipeReportAction.Dismiss), reportActions)
            assertEquals(0, navigatedBack)
        }

    @Test
    fun `eski tarife ait bildirim durumu yeni tarifte gosterilmez`() = runComposeUiTest {
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    RecipesContent(
                        state = RecipesUiState(recipe = ScreenshotFixtures.recipe.copy(id = "rcp-yeni")),
                        onAction = {},
                        onNavigateBack = {},
                        onStartCooking = { _, _ -> },
                        reportState = RecipeReportUiState(
                            recipeId = "rcp-eski",
                            isSheetOpen = true,
                            isSubmitted = true,
                            showHideConfirmDialog = true,
                        ),
                    )
                }
            }
        }

        onNodeWithTag("report_sheet").assertDoesNotExist()
        onNodeWithTag("report_hide_confirm_dialog").assertDoesNotExist()
    }

    @Test
    fun `hata seridi canli bolge ve metni ayni birlesik dugumde tasir`() = runComposeUiTest {
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    ReportRecipeSheetContent(
                        state = RecipeReportUiState(
                            isSheetOpen = true,
                            selectedReason = ReportReason.INCORRECT,
                            error = AppError.RateLimited(60),
                        ),
                        onSelectReason = {},
                        onCommentChange = {},
                        onSubmit = {},
                        onDismiss = {},
                        onHideRecipe = {},
                    )
                }
            }
        }

        val bannerNode = onNodeWithTag("report_error_banner").performScrollTo().fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, bannerNode.config.getOrNull(SemanticsProperties.LiveRegion))
        val mergedText = bannerNode.config.getOrNull(SemanticsProperties.Text)
            ?.joinToString(" ") { it.text }
            .orEmpty()
        assertTrue(
            "Hata şeridi birleşik düğümünde duyurulacak hata metni bulunmalı, bulunan: '$mergedText'",
            mergedText.contains("çok fazla bildirim", ignoreCase = true),
        )
    }

    @Test
    fun `neden grubu fazladan contentDescription tasimaz heading ile sunulur ve sayac yorum alanina baglidir`() =
        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        ReportRecipeSheetContent(
                            state = RecipeReportUiState(
                                isSheetOpen = true,
                                selectedReason = ReportReason.WRONG_ALLERGEN,
                                comment = "Deneme!",
                            ),
                            onSelectReason = {},
                            onCommentChange = {},
                            onSubmit = {},
                            onDismiss = {},
                            onHideRecipe = {},
                        )
                    }
                }
            }

            // Grup başlığı heading() ile sunulur.
            val headingNode = onNodeWithTag("report_reason_group_heading").fetchSemanticsNode()
            assertNotNull(
                "Neden grubu başlığı heading semantiği taşımalı",
                headingNode.config.getOrNull(SemanticsProperties.Heading),
            )

            // selectableGroup Column'u fazladan boş odak durağı oluşturan contentDescription taşımamalı.
            val groupNode = onNodeWithTag("report_reason_group").fetchSemanticsNode()
            assertNotNull(
                "Neden listesi selectableGroup semantiği taşımalı",
                groupNode.config.getOrNull(SemanticsProperties.SelectableGroup),
            )
            assertNull(
                "Birleştirmesiz selectableGroup kapsayıcısı contentDescription taşımamalı",
                groupNode.config.getOrNull(SemanticsProperties.ContentDescription),
            )

            // Yorum karakter sayacı supportingText üzerinden yorum alanına bağlı olmalı.
            val commentNode = onNodeWithTag("report_comment_field").performScrollTo().fetchSemanticsNode()
            val mergedDescriptions = commentNode.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            val mergedTexts = commentNode.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            assertTrue(
                "Karakter sayacı yorum alanının semantiğine bağlı olmalı (desc=$mergedDescriptions, text=$mergedTexts)",
                mergedDescriptions.any { it.contains("7") && it.contains("500") } ||
                    mergedTexts.any { it.contains("7 / 500") },
            )
        }
}
