package com.fridgewizard.app.presentation.navigation

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.domain.update.UpdateRequiredState
import com.fridgewizard.app.presentation.update.InAppUpdateLauncher
import com.fridgewizard.app.presentation.update.InAppUpdateOutcome
import com.fridgewizard.app.presentation.update.UpdateRequiredScreen
import com.fridgewizard.app.presentation.update.UpdateRequiredViewModel
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Zorunlu güncelleme (426 `UPGRADE_REQUIRED`) olayının `NavHost` seviyesinde
 * dinlenmesi testleri (issue #237).
 *
 * Soğuk açılışta kompozisyondan önce yayılan olayın düşürülmeden
 * [UpdateRequiredRoute] ekranını açtığını, tüketilen olayın yeniden abonelikte
 * (döndürme benzeri) tekrar oynatılmadığını, `clear()` sonrası bekleyen
 * olayın ekranı açmadığını, [UpdateRequiredRoute]'un sekme durumuna
 * kaydedilmediğini ve tanıtım sırasında alt çubuğun gizlendiğini doğrular.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
class UpdateRequiredNavigationTest {

    @Test
    fun `kompozisyondan once yayilan 426 olayi guncelleme ekranini acar`() = runComposeUiTest {
        val updateState = UpdateRequiredState()
        updateState.notifyUpdateRequired()
        var navController: NavHostController? = null

        setContent {
            val controller = rememberNavController()
            navController = controller

            ObserveUpdateRequiredEffect(
                navController = controller,
                updateRequiredEvents = updateState.events,
            )
            NavHost(
                navController = controller,
                startDestination = IngredientsRoute,
            ) {
                composable<OnboardingRoute> {}
                composable<IngredientsRoute> {}
                composable<SavedRecipesRoute> {}
                composable<UpdateRequiredRoute> {}
            }
        }
        waitForIdle()

        val controller = requireNotNull(navController)
        assertEquals(
            UpdateRequiredRoute::class.qualifiedName,
            runOnIdle { controller.currentDestination?.route },
        )
    }

    @Test
    fun `AppStartState LOADING iken yayilan 426 olayi MAIN olunca guncelleme ekranini acar`() =
        runComposeUiTest {
            val updateState = UpdateRequiredState()
            var appStartState by mutableStateOf(AppStartState.LOADING)
            var navController: NavHostController? = null

            setContent {
                val controller = rememberNavController()
                navController = controller

                when (appStartState) {
                    AppStartState.LOADING -> Unit
                    AppStartState.ONBOARDING,
                    AppStartState.MAIN,
                    -> {
                        ObserveUpdateRequiredEffect(
                            navController = controller,
                            updateRequiredEvents = updateState.events,
                        )
                        NavHost(
                            navController = controller,
                            startDestination = IngredientsRoute,
                        ) {
                            composable<IngredientsRoute> {}
                            composable<UpdateRequiredRoute> {}
                        }
                    }
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            runOnIdle { updateState.notifyUpdateRequired() }
            waitForIdle()
            assertNull(runOnIdle { controller.currentDestination })

            runOnIdle { appStartState = AppStartState.MAIN }
            waitForIdle()

            assertEquals(
                UpdateRequiredRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
        }

    @Test
    fun `tuketilen olay yeniden abonelikte tekrar oynatilmaz yeni 426 yeniden acar`() =
        runComposeUiTest {
            val updateState = UpdateRequiredState()
            updateState.notifyUpdateRequired()
            var observeEnabled by mutableStateOf(true)
            var navController: NavHostController? = null

            setContent {
                val controller = rememberNavController()
                navController = controller

                if (observeEnabled) {
                    ObserveUpdateRequiredEffect(
                        navController = controller,
                        updateRequiredEvents = updateState.events,
                    )
                }
                NavHost(
                    navController = controller,
                    startDestination = IngredientsRoute,
                ) {
                    composable<IngredientsRoute> {}
                    composable<SavedRecipesRoute> {}
                    composable<UpdateRequiredRoute> {}
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            assertEquals(
                UpdateRequiredRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            // Kullanıcı çevrimdışı Kayıtlı sekmesine geçer; ardından toplayıcı yeniden kurulur.
            runOnIdle { controller.navigateToTopLevelDestination(SavedRecipesRoute) }
            waitForIdle()
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            runOnIdle { observeEnabled = false }
            waitForIdle()
            runOnIdle { observeEnabled = true }
            waitForIdle()

            assertEquals(
                "tüketilen olay yeniden abonelikte tekrar açılmamalı",
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            // Yeni bir 426 yanıtı güncelleme ekranını tekrar açar.
            runOnIdle { updateState.notifyUpdateRequired() }
            waitForIdle()
            assertEquals(
                UpdateRequiredRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
        }

    @Test
    fun `clear sonrasi bekleyen olay kompozisyonda guncelleme ekranini acmaz`() = runComposeUiTest {
        val updateState = UpdateRequiredState()
        updateState.notifyUpdateRequired()
        updateState.clear()
        var navController: NavHostController? = null

        setContent {
            val controller = rememberNavController()
            navController = controller

            ObserveUpdateRequiredEffect(
                navController = controller,
                updateRequiredEvents = updateState.events,
            )
            NavHost(
                navController = controller,
                startDestination = IngredientsRoute,
            ) {
                composable<IngredientsRoute> {}
                composable<UpdateRequiredRoute> {}
            }
        }
        waitForIdle()

        val controller = requireNotNull(navController)
        assertEquals(
            IngredientsRoute::class.qualifiedName,
            runOnIdle { controller.currentDestination?.route },
        )
    }

    @Test
    fun `SavedRecipes uzerinde ImportPreview varken 426 gelince kayitli tariflerime git SavedRecipesRoute hedefini acar`() =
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
                                composable<ImportPreviewRoute> { Text("import_preview") }
                                composable<ShoppingListRoute> { Text("shopping_list") }
                                composable<SettingsRoute> { Text("settings") }
                                composable<UpdateRequiredRoute> {
                                    UpdateRequiredScreen(
                                        onNavigateToSavedRecipes = {
                                            controller.navigateFromUpdateRequiredToSavedRecipes()
                                        },
                                        onNavigateBack = {
                                            controller.popUpdateRequiredIfPresent()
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
            runOnIdle {
                controller.navigateToTopLevelDestination(SavedRecipesRoute)
                controller.navigate(ImportPreviewRoute())
            }
            waitForIdle()
            assertEquals(
                ImportPreviewRoute(),
                runOnIdle { controller.currentBackStackEntry?.toRoute<ImportPreviewRoute>() },
            )

            runOnIdle { updateState.notifyUpdateRequired() }
            waitForIdle()
            assertEquals(
                UpdateRequiredRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            onNodeWithTag("update_required_saved_button")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            waitForIdle()

            assertEquals(
                "Kayıtlı tariflerime git doğrudan SavedRecipesRoute'a inmeli",
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
            assertFalse(
                "UpdateRequiredRoute yığında kalmamalı",
                runOnIdle { controller.hasBackStackEntry<UpdateRequiredRoute>() },
            )

            // Başka sekmeye geçip Kayıtlı sekmesine dönünce güncelleme ekranı geri gelmemeli.
            onNodeWithTag("nav_shopping_button").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(
                ShoppingListRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            onNodeWithTag("nav_saved_button").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
        }

    @Test
    fun `guncelleme ekranindayken baska sekmeye gecip onceki sekmeye donunce guncelleme ekrani geri gelmez`() =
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
                                composable<AccountRoute> { Text("account") }
                                composable<UpdateRequiredRoute> {
                                    UpdateRequiredScreen(
                                        onNavigateToSavedRecipes = {
                                            controller.navigateFromUpdateRequiredToSavedRecipes()
                                        },
                                        onNavigateBack = {
                                            controller.popUpdateRequiredIfPresent()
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
            runOnIdle {
                controller.navigateToTopLevelDestination(SettingsRoute)
                controller.navigate(AccountRoute)
            }
            waitForIdle()
            assertEquals(
                AccountRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            runOnIdle { updateState.notifyUpdateRequired() }
            waitForIdle()
            assertEquals(
                UpdateRequiredRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            // Alt çubuktan başka sekmeye geç, sonra Ayarlar sekmesine geri dön.
            onNodeWithTag("nav_shopping_button").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(
                ShoppingListRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            onNodeWithTag("nav_settings_button").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(
                "UpdateRequiredRoute sekme durumuna kaydedilmemeli; Ayarlar altında Hesap geri gelmeli",
                AccountRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
            assertFalse(
                runOnIdle { controller.hasBackStackEntry<UpdateRequiredRoute>() },
            )
        }

    @Test
    fun `tanitim tamamlanmadan 426 geldiginde alt gezinme cubugu ve cevrimdisi dugmesi gosterilmez`() =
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
                                startDestination = OnboardingRoute,
                            ) {
                                composable<OnboardingRoute> { Text("onboarding") }
                                composable<IngredientsRoute> { Text("ingredients") }
                                composable<SavedRecipesRoute> { Text("saved_recipes") }
                                composable<UpdateRequiredRoute> {
                                    UpdateRequiredScreen(
                                        onNavigateToSavedRecipes = {
                                            controller.navigateFromUpdateRequiredToSavedRecipes()
                                        },
                                        onNavigateBack = {
                                            controller.popUpdateRequiredIfPresent()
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
            onNodeWithTag("nav_home_button").assertDoesNotExist()
            onNodeWithTag("nav_saved_button").assertDoesNotExist()
            onNodeWithTag("nav_shopping_button").assertDoesNotExist()
            onNodeWithTag("nav_settings_button").assertDoesNotExist()
            onNodeWithTag("update_required_saved_button").assertDoesNotExist()

            // Tekrar dene yığından UpdateRequiredRoute'u atıp tanıtıma geri döner.
            onNodeWithTag("update_required_retry_button")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            waitForIdle()

            assertFalse(updateState.isUpdateRequired.value)
            assertEquals(
                OnboardingRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
        }

    @Test
    fun `popUpdateRequiredIfPresent grafikte rota yokken firlatmaz ve yigina dokunmaz`() =
        runComposeUiTest {
            var navController: NavHostController? = null

            setContent {
                val controller = rememberNavController()
                navController = controller

                // UpdateRequiredRoute kasten grafiğe eklenmiyor (daraltılmış test grafiği).
                NavHost(
                    navController = controller,
                    startDestination = IngredientsRoute,
                ) {
                    composable<IngredientsRoute> {}
                    composable<SavedRecipesRoute> {}
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            runOnIdle { controller.navigate(SavedRecipesRoute) }
            waitForIdle()
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            val popped = runOnIdle { controller.popUpdateRequiredIfPresent() }
            waitForIdle()

            assertFalse("grafikte rota yokken false dönmeli", popped)
            assertFalse(
                "grafikte olmayan rota yığında görünmemeli",
                runOnIdle { controller.hasBackStackEntry<UpdateRequiredRoute>() },
            )
            assertEquals(
                "yığın tepesi değişmemeli",
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
            assertEquals(
                "alttaki yığın girişi korunmalı",
                IngredientsRoute::class.qualifiedName,
                runOnIdle { controller.previousBackStackEntry?.destination?.route },
            )

            // Aynı grafikte üst düzey sekme geçişi de fırlatmadan çalışmalı.
            // SavedRecipesRoute başlangıç yığınına itili olduğundan
            // popUpTo(IngredientsRoute){saveState=true} + restoreState=true mevcut
            // yığını geri yükler; amaç geçişin fırlatmadığını doğrulamaktır.
            runOnIdle { controller.navigateToTopLevelDestination(IngredientsRoute) }
            waitForIdle()
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
        }

    @Test
    fun `popUpdateRequiredIfPresent rota yigindayken dusurur`() = runComposeUiTest {
        var navController: NavHostController? = null

        setContent {
            val controller = rememberNavController()
            navController = controller

            NavHost(
                navController = controller,
                startDestination = IngredientsRoute,
            ) {
                composable<IngredientsRoute> {}
                composable<SavedRecipesRoute> {}
                composable<UpdateRequiredRoute> {}
            }
        }
        waitForIdle()

        val controller = requireNotNull(navController)
        runOnIdle { controller.navigate(SavedRecipesRoute) }
        waitForIdle()

        // Rota grafikte kayıtlı ama henüz yığında değilken yığına dokunulmamalı.
        assertFalse(
            "rota yığında değilken false dönmeli",
            runOnIdle { controller.popUpdateRequiredIfPresent() },
        )
        assertEquals(
            SavedRecipesRoute::class.qualifiedName,
            runOnIdle { controller.currentDestination?.route },
        )

        runOnIdle { controller.navigate(UpdateRequiredRoute) }
        waitForIdle()
        assertEquals(
            UpdateRequiredRoute::class.qualifiedName,
            runOnIdle { controller.currentDestination?.route },
        )
        assertTrue(runOnIdle { controller.hasBackStackEntry<UpdateRequiredRoute>() })

        val popped = runOnIdle { controller.popUpdateRequiredIfPresent() }
        waitForIdle()

        assertTrue("rota yığındayken true dönmeli", popped)
        assertFalse(
            "UpdateRequiredRoute yığından düşmüş olmalı",
            runOnIdle { controller.hasBackStackEntry<UpdateRequiredRoute>() },
        )
        assertEquals(
            SavedRecipesRoute::class.qualifiedName,
            runOnIdle { controller.currentDestination?.route },
        )
    }
}
