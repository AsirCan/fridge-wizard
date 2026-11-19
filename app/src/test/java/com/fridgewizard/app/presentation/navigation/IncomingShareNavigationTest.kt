package com.fridgewizard.app.presentation.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.presentation.share.IncomingShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Gelen `ACTION_SEND` paylaşımının `NavHost` içinde tüketilmesi ve geri yığını
 * sentezi testleri (issue #195, ADR-0014 Karar 7).
 *
 * Gerçek Navigation Compose `NavHost` + `rememberNavController` ile çalışır:
 * Malzemeler → Kayıtlı → Önizleme yığını, tanıtım bitene kadar bekletme,
 * yarım kalan önizlemenin üstüne ikinci paylaşım itme ve tek seferlik tüketim
 * davranışlarını doğrular.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class IncomingShareNavigationTest {

    @Test
    fun `ana akis hazirken paylasim tuketilir ve Malzemeler Kayitli Onizleme yigini kurulur`() =
        runComposeUiTest {
            var navController: NavHostController? = null
            var pendingShare by mutableStateOf<IncomingShare?>(
                IncomingShare(sharedUrl = "https://ornek.com/tarif/1"),
            )
            var consumeCount = 0

            setContent {
                val controller = rememberNavController()
                navController = controller
                val backStackEntry by controller.currentBackStackEntryAsState()

                ConsumeIncomingShareEffect(
                    navController = controller,
                    currentDestination = backStackEntry?.destination,
                    pendingShare = pendingShare,
                    onConsumePendingShare = {
                        consumeCount++
                        pendingShare = null
                    },
                    navigateToTopLevel = controller::navigateToTopLevelDestination,
                )
                NavHost(
                    navController = controller,
                    startDestination = IngredientsRoute,
                ) {
                    composable<OnboardingRoute> {}
                    composable<IngredientsRoute> {}
                    composable<SavedRecipesRoute> {}
                    composable<ShoppingListRoute> {}
                    composable<ImportPreviewRoute> {}
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            assertEquals("paylaşım tek sefer tüketilmeli", 1, consumeCount)
            assertNull(pendingShare)
            assertEquals(
                ImportPreviewRoute(sharedUrl = "https://ornek.com/tarif/1", sharedWithoutUrl = false),
                runOnIdle { controller.currentBackStackEntry?.toRoute<ImportPreviewRoute>() },
            )

            // Geri: Önizleme -> Kayıtlı -> Malzemeler
            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                IngredientsRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            assertFalse(runOnIdle { controller.popBackStack() })
        }

    @Test
    fun `tanitim sirasinda bekleyen paylasim tuketilmez tanitim bitince tuketilir`() =
        runComposeUiTest {
            var navController: NavHostController? = null
            var pendingShare by mutableStateOf<IncomingShare?>(
                IncomingShare(sharedUrl = "https://ornek.com/tarif/tanitim"),
            )
            var consumeCount = 0

            setContent {
                val controller = rememberNavController()
                navController = controller
                val backStackEntry by controller.currentBackStackEntryAsState()

                ConsumeIncomingShareEffect(
                    navController = controller,
                    currentDestination = backStackEntry?.destination,
                    pendingShare = pendingShare,
                    onConsumePendingShare = {
                        consumeCount++
                        pendingShare = null
                    },
                    navigateToTopLevel = controller::navigateToTopLevelDestination,
                )
                NavHost(
                    navController = controller,
                    startDestination = OnboardingRoute,
                ) {
                    composable<OnboardingRoute> {}
                    composable<IngredientsRoute> {}
                    composable<SavedRecipesRoute> {}
                    composable<ImportPreviewRoute> {}
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            assertEquals("tanıtım bitmeden tüketilmemeli", 0, consumeCount)
            assertEquals(
                OnboardingRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            // Tanıtım tamamlandığında yapılan üretim geçişiyle aynı geçiş
            runOnIdle {
                controller.navigate(IngredientsRoute) {
                    popUpTo(OnboardingRoute) { inclusive = true }
                }
            }
            waitForIdle()

            assertEquals("tanıtım bitince tek sefer tüketilmeli", 1, consumeCount)
            assertNull(pendingShare)
            assertEquals(
                ImportPreviewRoute(sharedUrl = "https://ornek.com/tarif/tanitim", sharedWithoutUrl = false),
                runOnIdle { controller.currentBackStackEntry?.toRoute<ImportPreviewRoute>() },
            )

            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                IngredientsRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
        }

    @Test
    fun `yarim onizleme varken gelen ikinci paylasim uste itilir ve ilkini ezmez`() =
        runComposeUiTest {
            var navController: NavHostController? = null
            var pendingShare by mutableStateOf<IncomingShare?>(
                IncomingShare(sharedUrl = "https://ornek.com/tarif/bir"),
            )
            var consumeCount = 0

            setContent {
                val controller = rememberNavController()
                navController = controller
                val backStackEntry by controller.currentBackStackEntryAsState()

                ConsumeIncomingShareEffect(
                    navController = controller,
                    currentDestination = backStackEntry?.destination,
                    pendingShare = pendingShare,
                    onConsumePendingShare = {
                        consumeCount++
                        pendingShare = null
                    },
                    navigateToTopLevel = controller::navigateToTopLevelDestination,
                )
                NavHost(
                    navController = controller,
                    startDestination = IngredientsRoute,
                ) {
                    composable<OnboardingRoute> {}
                    composable<IngredientsRoute> {}
                    composable<SavedRecipesRoute> {}
                    composable<ShoppingListRoute> {}
                    composable<ImportPreviewRoute> {}
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            assertEquals(1, consumeCount)

            // Yarım önizleme açıkken ikinci paylaşım gelir
            runOnIdle {
                pendingShare = IncomingShare(sharedUrl = "https://ornek.com/tarif/iki")
            }
            waitForIdle()

            assertEquals(2, consumeCount)
            assertNull(pendingShare)
            assertEquals(
                ImportPreviewRoute(sharedUrl = "https://ornek.com/tarif/iki", sharedWithoutUrl = false),
                runOnIdle { controller.currentBackStackEntry?.toRoute<ImportPreviewRoute>() },
            )

            // Geri: ikinci önizleme -> yarım kalan ilk önizleme -> Kayıtlı -> Malzemeler
            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                ImportPreviewRoute(sharedUrl = "https://ornek.com/tarif/bir", sharedWithoutUrl = false),
                runOnIdle { controller.currentBackStackEntry?.toRoute<ImportPreviewRoute>() },
            )

            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                IngredientsRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
        }

    @Test
    fun `adressiz paylasim sharedWithoutUrl true argumaniyla onizlemeyi acar`() =
        runComposeUiTest {
            var navController: NavHostController? = null
            var pendingShare by mutableStateOf<IncomingShare?>(IncomingShare(sharedUrl = null))

            setContent {
                val controller = rememberNavController()
                navController = controller
                val backStackEntry by controller.currentBackStackEntryAsState()

                ConsumeIncomingShareEffect(
                    navController = controller,
                    currentDestination = backStackEntry?.destination,
                    pendingShare = pendingShare,
                    onConsumePendingShare = { pendingShare = null },
                    navigateToTopLevel = controller::navigateToTopLevelDestination,
                )
                NavHost(
                    navController = controller,
                    startDestination = IngredientsRoute,
                ) {
                    composable<OnboardingRoute> {}
                    composable<IngredientsRoute> {}
                    composable<SavedRecipesRoute> {}
                    composable<ImportPreviewRoute> {}
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            assertNull(pendingShare)
            assertEquals(
                ImportPreviewRoute(sharedUrl = null, sharedWithoutUrl = true),
                runOnIdle { controller.currentBackStackEntry?.toRoute<ImportPreviewRoute>() },
            )
        }

    @Test
    fun `AppStartState LOADING iken bekleyen paylasim tuketilmez MAIN olunca tuketilir`() =
        runComposeUiTest {
            var navController: NavHostController? = null
            var appStartState by mutableStateOf(AppStartState.LOADING)
            var pendingShare by mutableStateOf<IncomingShare?>(
                IncomingShare(sharedUrl = "https://ornek.com/tarif/yukleniyor"),
            )
            var consumeCount = 0

            setContent {
                val controller = rememberNavController()
                navController = controller
                val backStackEntry by controller.currentBackStackEntryAsState()

                // `FridgeWizardNavHost` LOADING durumunda NavHost'u kurmaz;
                // `currentDestination == null` iken paylaşım tüketilmeden bekler.
                ConsumeIncomingShareEffect(
                    navController = controller,
                    currentDestination = backStackEntry?.destination,
                    pendingShare = pendingShare,
                    onConsumePendingShare = {
                        consumeCount++
                        pendingShare = null
                    },
                    navigateToTopLevel = controller::navigateToTopLevelDestination,
                )
                when (appStartState) {
                    AppStartState.LOADING -> Unit
                    AppStartState.ONBOARDING -> NavHost(
                        navController = controller,
                        startDestination = OnboardingRoute,
                    ) {
                        composable<OnboardingRoute> {}
                        composable<IngredientsRoute> {}
                        composable<SavedRecipesRoute> {}
                        composable<ImportPreviewRoute> {}
                    }
                    AppStartState.MAIN -> NavHost(
                        navController = controller,
                        startDestination = IngredientsRoute,
                    ) {
                        composable<OnboardingRoute> {}
                        composable<IngredientsRoute> {}
                        composable<SavedRecipesRoute> {}
                        composable<ImportPreviewRoute> {}
                    }
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            assertEquals("LOADING durumunda paylaşım tüketilmemeli", 0, consumeCount)
            assertEquals(
                IncomingShare(sharedUrl = "https://ornek.com/tarif/yukleniyor"),
                pendingShare,
            )
            assertNull(runOnIdle { controller.currentDestination })

            runOnIdle { appStartState = AppStartState.MAIN }
            waitForIdle()

            assertEquals("MAIN olunca tek sefer tüketilmeli", 1, consumeCount)
            assertNull(pendingShare)
            assertEquals(
                ImportPreviewRoute(
                    sharedUrl = "https://ornek.com/tarif/yukleniyor",
                    sharedWithoutUrl = false,
                ),
                runOnIdle { controller.currentBackStackEntry?.toRoute<ImportPreviewRoute>() },
            )

            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                IngredientsRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            assertFalse(runOnIdle { controller.popBackStack() })
        }

    @Test
    fun `Malzemeler derin yiginindayken paylasim gelirse Malzemeler Kayitli Onizleme yigini kurulur`() =
        runComposeUiTest {
            var navController: NavHostController? = null
            var pendingShare by mutableStateOf<IncomingShare?>(null)
            var consumeCount = 0

            setContent {
                val controller = rememberNavController()
                navController = controller
                val backStackEntry by controller.currentBackStackEntryAsState()

                ConsumeIncomingShareEffect(
                    navController = controller,
                    currentDestination = backStackEntry?.destination,
                    pendingShare = pendingShare,
                    onConsumePendingShare = {
                        consumeCount++
                        pendingShare = null
                    },
                    navigateToTopLevel = controller::navigateToTopLevelDestination,
                )
                NavHost(
                    navController = controller,
                    startDestination = IngredientsRoute,
                ) {
                    composable<IngredientsRoute> {}
                    composable<RecipesRoute> {}
                    composable<SavedRecipesRoute> {}
                    composable<ImportPreviewRoute> {}
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            runOnIdle { controller.navigate(RecipesRoute) }
            waitForIdle()
            assertEquals(
                RecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            runOnIdle {
                pendingShare = IncomingShare(sharedUrl = "https://ornek.com/tarif/tariflerden")
            }
            waitForIdle()

            assertEquals(1, consumeCount)
            assertNull(pendingShare)
            assertEquals(
                ImportPreviewRoute(
                    sharedUrl = "https://ornek.com/tarif/tariflerden",
                    sharedWithoutUrl = false,
                ),
                runOnIdle { controller.currentBackStackEntry?.toRoute<ImportPreviewRoute>() },
            )

            // Geri: Önizleme -> Kayıtlı -> Malzemeler (mevcut navigateToTopLevel semantiği)
            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                IngredientsRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            assertFalse(runOnIdle { controller.popBackStack() })
        }

    @Test
    fun `Ayarlar alt ekranindayken paylasim gelirse Malzemeler Kayitli Onizleme yigini kurulur`() =
        runComposeUiTest {
            var navController: NavHostController? = null
            var pendingShare by mutableStateOf<IncomingShare?>(null)
            var consumeCount = 0

            setContent {
                val controller = rememberNavController()
                navController = controller
                val backStackEntry by controller.currentBackStackEntryAsState()

                ConsumeIncomingShareEffect(
                    navController = controller,
                    currentDestination = backStackEntry?.destination,
                    pendingShare = pendingShare,
                    onConsumePendingShare = {
                        consumeCount++
                        pendingShare = null
                    },
                    navigateToTopLevel = controller::navigateToTopLevelDestination,
                )
                NavHost(
                    navController = controller,
                    startDestination = IngredientsRoute,
                ) {
                    composable<IngredientsRoute> {}
                    composable<SavedRecipesRoute> {}
                    composable<SettingsRoute> {}
                    composable<AccountRoute> {}
                    composable<ImportPreviewRoute> {}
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

            runOnIdle {
                pendingShare = IncomingShare(sharedUrl = "https://ornek.com/tarif/ayarlardan")
            }
            waitForIdle()

            assertEquals(1, consumeCount)
            assertNull(pendingShare)
            assertEquals(
                ImportPreviewRoute(
                    sharedUrl = "https://ornek.com/tarif/ayarlardan",
                    sharedWithoutUrl = false,
                ),
                runOnIdle { controller.currentBackStackEntry?.toRoute<ImportPreviewRoute>() },
            )

            // Geri: Önizleme -> Kayıtlı -> Malzemeler (mevcut navigateToTopLevel semantiği)
            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                IngredientsRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            assertFalse(runOnIdle { controller.popBackStack() })
        }

    /**
     * Aynı adres art arda iki kez paylaşıldığında `ImportPreviewRoute`
     * `launchSingleTop` olmadan ikinci kez yığına itilir: ilk ekranda kullanıcı
     * alanları düzenlemiş olabileceğinden üstteki önizleme ezilmez; Geri ile
     * ilk önizleme girdisine dönülür (ADR-0014 Karar 7, #195).
     */
    @Test
    fun `ayni adresin iki kez paylasilmasi iki ayri onizleme iter ve ilkini ezmez`() =
        runComposeUiTest {
            val sameUrl = "https://ornek.com/tarif/ayni"
            var navController: NavHostController? = null
            var pendingShare by mutableStateOf<IncomingShare?>(IncomingShare(sharedUrl = sameUrl))
            var consumeCount = 0

            setContent {
                val controller = rememberNavController()
                navController = controller
                val backStackEntry by controller.currentBackStackEntryAsState()

                ConsumeIncomingShareEffect(
                    navController = controller,
                    currentDestination = backStackEntry?.destination,
                    pendingShare = pendingShare,
                    onConsumePendingShare = {
                        consumeCount++
                        pendingShare = null
                    },
                    navigateToTopLevel = controller::navigateToTopLevelDestination,
                )
                NavHost(
                    navController = controller,
                    startDestination = IngredientsRoute,
                ) {
                    composable<IngredientsRoute> {}
                    composable<SavedRecipesRoute> {}
                    composable<ImportPreviewRoute> {}
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            val firstEntryId = runOnIdle { controller.currentBackStackEntry?.id }
            assertNotNull(firstEntryId)
            assertEquals(1, consumeCount)

            runOnIdle { pendingShare = IncomingShare(sharedUrl = sameUrl) }
            waitForIdle()

            val secondEntryId = runOnIdle { controller.currentBackStackEntry?.id }
            assertNotNull(secondEntryId)
            assertNotEquals("aynı adres ikinci ayrı yığın girdisi açmalı", firstEntryId, secondEntryId)
            assertEquals(2, consumeCount)
            assertNull(pendingShare)
            assertEquals(
                ImportPreviewRoute(sharedUrl = sameUrl, sharedWithoutUrl = false),
                runOnIdle { controller.currentBackStackEntry?.toRoute<ImportPreviewRoute>() },
            )

            // Geri: ikinci önizleme -> ilk önizleme (aynı girdi kimliği) -> Kayıtlı -> Malzemeler
            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(firstEntryId, runOnIdle { controller.currentBackStackEntry?.id })
            assertEquals(
                ImportPreviewRoute(sharedUrl = sameUrl, sharedWithoutUrl = false),
                runOnIdle { controller.currentBackStackEntry?.toRoute<ImportPreviewRoute>() },
            )

            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                SavedRecipesRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            assertTrue(runOnIdle { controller.popBackStack() })
            waitForIdle()
            assertEquals(
                IngredientsRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )

            assertFalse(runOnIdle { controller.popBackStack() })
        }
}
