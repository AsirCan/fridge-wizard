package com.fridgewizard.app.presentation.update

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.domain.update.UpdateRequiredState
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewAction
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewContent
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewUiState
import com.fridgewizard.app.presentation.navigation.AppNavigationScaffold
import com.fridgewizard.app.presentation.navigation.IngredientsRoute
import com.fridgewizard.app.presentation.navigation.ObserveUpdateRequiredEffect
import com.fridgewizard.app.presentation.navigation.OnboardingRoute
import com.fridgewizard.app.presentation.navigation.SavedRecipesRoute
import com.fridgewizard.app.presentation.navigation.SettingsRoute
import com.fridgewizard.app.presentation.navigation.ShoppingListRoute
import com.fridgewizard.app.presentation.navigation.UpdateRequiredRoute
import com.fridgewizard.app.presentation.navigation.hasBackStackEntry
import com.fridgewizard.app.presentation.navigation.navigateFromUpdateRequiredToSavedRecipes
import com.fridgewizard.app.presentation.navigation.navigateToTopLevelDestination
import com.fridgewizard.app.presentation.navigation.shouldShowNavigation
import com.fridgewizard.app.presentation.navigation.topLevelDestinations
import com.fridgewizard.app.presentation.recipes.RecipesAction
import com.fridgewizard.app.presentation.recipes.RecipesContent
import com.fridgewizard.app.presentation.recipes.RecipesUiState
import com.fridgewizard.app.presentation.report.RecipeReportUiState
import com.fridgewizard.app.presentation.report.ReportRecipeSheetContent
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.shared.contract.ReportReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Zorunlu güncelleme gezinme, çevrimdışı geçiş ve kill switch UI testleri
 * (issue #237).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
class UpdateRequiredUiTest {

    @Test
    fun `426 olayi guncelleme ekranini acar ve cevrimdisi kayitli tariflere gecilebilir`() =
        runComposeUiTest {
            val updateState = UpdateRequiredState()
            val updateViewModel = UpdateRequiredViewModel(updateState)
            var navController: NavHostController? = null

            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        val controller = rememberNavController()
                        navController = controller
                        val backStackEntry by controller.currentBackStackEntryAsState()
                        val currentDestination = backStackEntry?.destination
                        val hasIngredientsInBackStack = remember(controller, backStackEntry) {
                            controller.hasBackStackEntry<IngredientsRoute>()
                        }
                        val selectedTopLevel = topLevelDestinations.firstOrNull { destination ->
                            currentDestination?.route == destination.route::class.qualifiedName
                        }
                        val showNavigation = shouldShowNavigation(
                            selectedTopLevel = selectedTopLevel,
                            currentDestination = currentDestination,
                            hasIngredientsInBackStack = hasIngredientsInBackStack,
                        )

                        ObserveUpdateRequiredEffect(
                            navController = controller,
                            updateRequiredEvents = updateState.events,
                        )

                        AppNavigationScaffold(
                            selected = selectedTopLevel,
                            showNavigation = showNavigation,
                            onSelect = { destination ->
                                controller.navigateToTopLevelDestination(destination.route)
                            },
                        ) {
                            NavHost(
                                navController = controller,
                                startDestination = IngredientsRoute,
                            ) {
                                composable<IngredientsRoute> { Text("ingredients") }
                                composable<SavedRecipesRoute> { Text("saved_recipes") }
                                composable<ShoppingListRoute> { Text("shopping_list") }
                                composable<SettingsRoute> { Text("settings") }
                                composable<UpdateRequiredRoute> {
                                    UpdateRequiredScreen(
                                        onNavigateToSavedRecipes = {
                                            controller.navigateFromUpdateRequiredToSavedRecipes()
                                        },
                                        onNavigateBack = {
                                            controller.popBackStack<UpdateRequiredRoute>(inclusive = true)
                                        },
                                        showOfflineAction = hasIngredientsInBackStack,
                                        viewModel = updateViewModel,
                                        inAppUpdateLauncher = InAppUpdateLauncher {
                                            InAppUpdateOutcome.FallbackToStore
                                        },
                                        onOpenPlayStore = {},
                                    )
                                }
                            }
                        }
                    }
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            runOnIdle { updateState.notifyUpdateRequired() }
            waitForIdle()

            assertEquals(
                UpdateRequiredRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
            onNodeWithTag("update_required_title").assertIsDisplayed()
            assertNotNull(
                "Başlık heading semantiği taşımalı",
                onNodeWithTag("update_required_title").fetchSemanticsNode()
                    .config.getOrNull(SemanticsProperties.Heading),
            )
            // Alt gezinme çubuğu görünür kalmalı
            onNodeWithTag("nav_saved_button").assertIsDisplayed()
            onNodeWithTag("nav_shopping_button").assertIsDisplayed()

            // Zaten o rotadayken ikinci 426 yeni bir yığın girdisi itmemeli
            val entryIdBefore = runOnIdle { controller.currentBackStackEntry?.id }
            runOnIdle { updateState.notifyUpdateRequired() }
            waitForIdle()
            assertEquals(entryIdBefore, runOnIdle { controller.currentBackStackEntry?.id })

            // Çevrimdışı hedefe ("Kayıtlı tariflerime git") geçilebilir
            onNodeWithTag("update_required_saved_button")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            waitForIdle()
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            // Durum hâlâ true iken yeni 426 geldiğinde güncelleme ekranı tekrar açılır
            assertTrue(updateState.isUpdateRequired.value)
            runOnIdle { updateState.notifyUpdateRequired() }
            waitForIdle()
            assertEquals(
                UpdateRequiredRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            // Tekrar dene: bellek içi durumu sıfırlar ve önceki ekrana döner
            onNodeWithTag("update_required_retry_button")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            waitForIdle()
            assertFalse(updateState.isUpdateRequired.value)
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
        }

    @Test
    fun `tanitim sirasinda gelen 426 olayi da guncelleme ekranini acar`() = runComposeUiTest {
        val updateState = UpdateRequiredState()
        var navController: NavHostController? = null

        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    val controller = rememberNavController()
                    navController = controller
                    ObserveUpdateRequiredEffect(
                        navController = controller,
                        updateRequiredEvents = updateState.events,
                    )
                    NavHost(
                        navController = controller,
                        startDestination = OnboardingRoute,
                    ) {
                        composable<OnboardingRoute> { Text("onboarding") }
                        composable<UpdateRequiredRoute> {
                            UpdateRequiredContent(
                                state = UpdateRequiredUiState(),
                                onAction = {},
                            )
                        }
                    }
                }
            }
        }
        waitForIdle()

        val controller = requireNotNull(navController)
        assertEquals(
            OnboardingRoute::class.qualifiedName,
            runOnIdle { controller.currentDestination?.route },
        )

        runOnIdle { updateState.notifyUpdateRequired() }
        waitForIdle()

        assertEquals(
            UpdateRequiredRoute::class.qualifiedName,
            runOnIdle { controller.currentDestination?.route },
        )
        onNodeWithTag("update_required_title").assertIsDisplayed()
    }

    @Test
    fun `kill switch ve zorunlu guncelleme kalkinca takilmamak icin tarif ekraninda kullanici yeniden denemesi aciktir`() =
        runComposeUiTest {
            var error by mutableStateOf<AppError>(AppError.FeatureTemporarilyUnavailable)
            val actions = mutableListOf<RecipesAction>()
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        RecipesContent(
                            state = RecipesUiState(error = error),
                            onAction = actions::add,
                            onNavigateBack = {},
                            onStartCooking = { _, _ -> },
                        )
                    }
                }
            }
            waitForIdle()

            onNodeWithTag("error_text").performScrollTo().assertIsDisplayed()
            onNodeWithTag("recipes_error_saved_cta").performScrollTo().assertIsDisplayed()
            onNodeWithTag("retry_button")
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsEnabled()
                .performClick()
            assertEquals(listOf(RecipesAction.Retry), actions)

            runOnIdle { error = AppError.UpdateRequired }
            waitForIdle()

            onNodeWithTag("error_text").performScrollTo().assertIsDisplayed()
            onNodeWithTag("recipes_error_saved_cta").performScrollTo().assertIsDisplayed()
            onNodeWithTag("retry_button")
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsEnabled()
                .performClick()
            assertEquals(listOf(RecipesAction.Retry, RecipesAction.Retry), actions)
        }

    @Test
    fun `kill switch ve zorunlu guncelleme kalkinca takilmamak icin ice aktarma dugmesi etkin kalir`() =
        runComposeUiTest {
            var error by mutableStateOf<AppError>(AppError.FeatureTemporarilyUnavailable)
            val actions = mutableListOf<ImportPreviewAction>()
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        ImportPreviewContent(
                            state = ImportPreviewUiState(
                                url = "https://ornek.com/tarif",
                                error = error,
                            ),
                            onAction = actions::add,
                            onNavigateBack = {},
                        )
                    }
                }
            }
            waitForIdle()

            onNodeWithTag("import_error").performScrollTo().assertIsDisplayed()
            onNodeWithTag("import_button")
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsEnabled()
                .performClick()
            assertEquals(listOf(ImportPreviewAction.ImportClicked), actions)

            runOnIdle { error = AppError.UpdateRequired }
            waitForIdle()

            onNodeWithTag("import_error").performScrollTo().assertIsDisplayed()
            onNodeWithTag("import_button")
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsEnabled()
                .performClick()
            assertEquals(
                listOf(ImportPreviewAction.ImportClicked, ImportPreviewAction.ImportClicked),
                actions,
            )
        }

    @Test
    fun `kill switch ve zorunlu guncelleme kalkinca takilmamak icin bildirim alt sayfasinda yeniden gonderme aciktir`() =
        runComposeUiTest {
            var error by mutableStateOf<AppError>(AppError.FeatureTemporarilyUnavailable)
            var submitCount = 0
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        ReportRecipeSheetContent(
                            state = RecipeReportUiState(
                                isSheetOpen = true,
                                selectedReason = ReportReason.INCORRECT,
                                error = error,
                            ),
                            onSelectReason = {},
                            onCommentChange = {},
                            onSubmit = { submitCount++ },
                            onDismiss = {},
                            onHideRecipe = {},
                        )
                    }
                }
            }
            waitForIdle()

            onNodeWithTag("report_error_banner").performScrollTo().assertIsDisplayed()
            onNodeWithTag("report_submit_button")
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsEnabled()
                .performClick()
            onNodeWithTag("report_cancel_button").performScrollTo().assertIsDisplayed()
            assertEquals(1, submitCount)

            runOnIdle { error = AppError.UpdateRequired }
            waitForIdle()

            onNodeWithTag("report_error_banner").performScrollTo().assertIsDisplayed()
            onNodeWithTag("report_submit_button")
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsEnabled()
                .performClick()
            assertEquals(2, submitCount)
        }
}
