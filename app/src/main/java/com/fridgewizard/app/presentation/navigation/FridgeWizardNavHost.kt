package com.fridgewizard.app.presentation.navigation

import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.fridgewizard.app.presentation.ingredients.IngredientsScreen
import com.fridgewizard.app.presentation.account.AccountScreen
import com.fridgewizard.app.presentation.cooking.CookingModeScreen
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewScreen
import com.fridgewizard.app.presentation.onboarding.OnboardingScreen
import com.fridgewizard.app.presentation.pantry.PantryScreen
import com.fridgewizard.app.presentation.recognition.RecognitionScreen
import com.fridgewizard.app.presentation.recipes.RecipesScreen
import com.fridgewizard.app.presentation.saved.HistoryRecipeDetailScreen
import com.fridgewizard.app.presentation.saved.SavedRecipeDetailScreen
import com.fridgewizard.app.presentation.saved.SavedRecipesScreen
import com.fridgewizard.app.presentation.aisles.AisleSettingsScreen
import com.fridgewizard.app.presentation.settings.OssLicensesScreen
import com.fridgewizard.app.presentation.settings.SettingsScreen
import com.fridgewizard.app.presentation.shopping.ShoppingListScreen
import com.fridgewizard.app.presentation.upgrade.QuotaLimitScreen
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import kotlinx.serialization.Serializable

/**
 * Type-safe rotalar (ROADMAP 11.5.2). Ekranlar arasında yalnızca
 * kimlik taşınır; büyük nesneler oturum repository'sinde kalır.
 */
@Serializable
data object IngredientsRoute

@Serializable
data object RecipesRoute

@Serializable
data object SavedRecipesRoute

@Serializable
data class SavedRecipeDetailRoute(val recipeId: String)

@Serializable
data class HistoryRecipeDetailRoute(val recipeId: String)

/**
 * Bağlantıdan tarif içe aktarma önizlemesi (issue #150, ADR-0023).
 *
 * Kayıtlı sekmesinden açılır; alt gezinmede sekmesi **yoktur** ve
 * `topLevelDestinations` listesinde olmadığı için gezinme çubuğu kendiliğinden
 * gizlenir — Kiler ve Hesap ile aynı mekanizma.
 *
 * Rota **argümansız**: adres ekranda yazılıyor. Adresi rota argümanı yapmak
 * ancak paylaşım menüsü girişiyle (issue #150 kapsamında, ayrı iş) anlam
 * kazanır; o iş manifeste bir `intent-filter` eklemek demek ve deep link
 * kararı ADR-0014 Karar 6'da ertelendi — `NavigationManifestTest` o kararı
 * kapıya bağlamış durumda. Bugün var olmayan bir giriş için argüman taşımak,
 * kullanılmayan bir yolu bakımda tutmak olurdu.
 */
@Serializable
data object ImportPreviewRoute

/**
 * Pişirme modu (issue #149). Tarif kimlikle çözülür (ROADMAP 11.5.2);
 * [servings] o an ekranda görünen — kullanıcının ölçeklemiş olabileceği —
 * porsiyondur, böylece adım kartındaki malzeme miktarları detaydakiyle aynı
 * kalır. Alt gezinmede sekmesi yoktur, çubuk gizlenir.
 */
@Serializable
data class CookingModeRoute(val recipeId: String, val servings: Int)

@Serializable
data object RecognitionRoute

@Serializable
data object CameraRoute

@Serializable
data object ShoppingListRoute

/**
 * Kiler (issue #21). Alt gezinmeye eklenmedi (ürün kararı): Türkçe etiketlerle
 * beşinci sekme küçük ekran + büyük fontta sıkışıyor. Malzemeler'den tam ekran
 * açılır, çubuk gizlenir.
 */
@Serializable
data object PantryRoute

@Serializable
data object SettingsRoute

@Serializable
data object OssLicensesRoute

/** Reyon yönetimi (issue #154). Ayarlar'dan açılır; alt gezinmede sekmesi yoktur. */
@Serializable
data object AisleSettingsRoute

/**
 * Hesap (issue #103). Ayarlar'dan açılır; alt gezinmede sekmesi **yoktur**.
 *
 * `topLevelDestinations` listesine eklenmediği için gezinme çubuğu
 * kendiliğinden gizlenir (`AppNavigationScaffold`: `selected == null`) —
 * Tanıtım ve Kiler ile aynı mekanizma. Beşinci bir sekme zaten reddedilmişti.
 */
@Serializable
data object AccountRoute

/**
 * Tanıtım (issue #22). İlk açılışta başlangıç hedefidir; Ayarlar'dan da
 * elle açılabilir. Alt gezinmede sekmesi yoktur, çubuk gizlenir.
 */
@Serializable
data object OnboardingRoute

/**
 * Kota sınır ve yükseltme ekranı (issue #204). Malzemeler veya Ayarlar'daki
 * kota göstergesinden açılır; alt gezinmede sekmesi yoktur, çubuk gizlenir.
 */
@Serializable
data object QuotaLimitRoute

@Composable
fun FridgeWizardNavHost(
    navController: NavHostController = rememberNavController(),
    appStartViewModel: AppStartViewModel = hiltViewModel(),
) {
    val appStartState by appStartViewModel.state.collectAsStateWithLifecycle()

    // Bayrak okunmadan NavHost kurulmaz: yanlış başlangıç hedefiyle kurulursa
    // tanıtım bir kare görünüp kaybolur (ya da tam tersi). Okuma tek bir
    // DataStore erişimidir, kullanıcı bunu bir çerçeve olarak görmez.
    when (appStartState) {
        AppStartState.LOADING -> Unit
        AppStartState.ONBOARDING -> FridgeWizardNavHostContent(navController, OnboardingRoute)
        AppStartState.MAIN -> FridgeWizardNavHostContent(navController, IngredientsRoute)
    }
}

@Composable
private fun FridgeWizardNavHostContent(
    navController: NavHostController,
    startDestination: Any,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val selectedTopLevel = topLevelDestinations.firstOrNull { destination ->
        currentDestination?.route == destination.route::class.qualifiedName
    }
    // Geçiş lambda'ları `@Composable` değil; tercih burada okunup yakalanır.
    // Kullanıcı ayarı değiştirince bu blok yeniden çalışır ve lambda'lar tazelenir.
    val reduceMotion = LocalReduceMotion.current

    val navigateToTopLevel: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(IngredientsRoute) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Gezinme kabuğu (alt çubuk ↔ ray) ve içerik panosu ayrı bir dosyada:
    // pencere sınıfına bağlı tüm kararlar orada toplanıyor (issue #26).
    AppNavigationScaffold(
        selected = selectedTopLevel,
        onSelect = { destination -> navigateToTopLevel(destination.route) },
    ) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            enterTransition = { appEnterTransition(topLevelRouteNames, reduceMotion) },
            exitTransition = { appExitTransition(topLevelRouteNames, reduceMotion) },
            popEnterTransition = { appEnterTransition(topLevelRouteNames, reduceMotion, pop = true) },
            popExitTransition = { appExitTransition(topLevelRouteNames, reduceMotion, pop = true) },
        ) {
            composable<OnboardingRoute> {
                OnboardingScreen(
                    onFinished = {
                        // Ayarlardan açıldıysa geri dönülür; ilk açılış akışında
                        // tanıtım yığından düşürülür ki geri tuşu oraya dönmesin.
                        if (navController.previousBackStackEntry != null) {
                            navController.popBackStack()
                        } else {
                            navController.navigate(IngredientsRoute) {
                                popUpTo(OnboardingRoute) { inclusive = true }
                            }
                        }
                    },
                )
            }
            composable<IngredientsRoute> {
                IngredientsScreen(
                    onNavigateToRecipes = { navController.navigate(RecipesRoute) },
                    onNavigateToRecognition = { navController.navigate(RecognitionRoute) },
                    onNavigateToPantry = { navController.navigate(PantryRoute) },
                    onNavigateToSavedRecipes = { navigateToTopLevel(SavedRecipesRoute) },
                    onNavigateToShoppingList = { navigateToTopLevel(ShoppingListRoute) },
                    onNavigateToSettings = { navigateToTopLevel(SettingsRoute) },
                    onOpenQuotaLimit = {
                        navController.navigate(QuotaLimitRoute) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable<PantryRoute> {
                PantryScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable<RecognitionRoute> { backStackEntry ->
                val viewModel: com.fridgewizard.app.presentation.recognition.RecognitionViewModel = hiltViewModel()
                val capturedUri by backStackEntry.savedStateHandle
                    .getStateFlow<String?>("camera_captured_uri", null)
                    .collectAsStateWithLifecycle()

                LaunchedEffect(capturedUri) {
                    capturedUri?.let { uri ->
                        viewModel.onAction(com.fridgewizard.app.presentation.recognition.RecognitionAction.ImagePicked(uri))
                        backStackEntry.savedStateHandle.remove<String>("camera_captured_uri")
                    }
                }

                RecognitionScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToCamera = { navController.navigate(CameraRoute) },
                    viewModel = viewModel,
                )
            }
            composable<CameraRoute> {
                com.fridgewizard.app.presentation.camera.CameraScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onPhotoCaptured = { uriString ->
                        navController.previousBackStackEntry
                            ?.savedStateHandle
                            ?.set("camera_captured_uri", uriString)
                        navController.popBackStack()
                    },
                )
            }
            composable<RecipesRoute> {
                RecipesScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onStartCooking = { recipeId, servings ->
                        navController.navigate(CookingModeRoute(recipeId, servings))
                    },
                    onNavigateToAccount = {
                        navController.navigate(AccountRoute) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable<CookingModeRoute> {
                CookingModeScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable<SavedRecipesRoute> {
                SavedRecipesScreen(
                    onOpenRecipe = { recipeId ->
                        navController.navigate(SavedRecipeDetailRoute(recipeId))
                    },
                    onOpenHistoryRecipe = { recipeId ->
                        navController.navigate(HistoryRecipeDetailRoute(recipeId))
                    },
                    onImportFromLink = { navController.navigate(ImportPreviewRoute) },
                    onNavigateToAccount = {
                        navController.navigate(AccountRoute) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable<ImportPreviewRoute> {
                ImportPreviewScreen(
                    // Kayıt tamamlandığında da buraya dönülüyor (`Saved` etkisi
                    // aynı geri çağrıya bağlı): içe aktarılan tarifin gideceği
                    // yer Kayıtlı listesi ve kullanıcı ekranı tam da oradan
                    // açtı. Ayrı bir hedefe gitmek, geri yığınında önizlemeyi
                    // bırakırdı.
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable<SavedRecipeDetailRoute> { entry ->
                val route = entry.toRoute<SavedRecipeDetailRoute>()
                SavedRecipeDetailScreen(
                    recipeId = route.recipeId,
                    onNavigateBack = { navController.popBackStack() },
                    onStartCooking = { recipeId, servings ->
                        navController.navigate(CookingModeRoute(recipeId, servings))
                    },
                )
            }
            composable<HistoryRecipeDetailRoute> { entry ->
                val route = entry.toRoute<HistoryRecipeDetailRoute>()
                HistoryRecipeDetailScreen(
                    recipeId = route.recipeId,
                    onNavigateBack = { navController.popBackStack() },
                    onStartCooking = { recipeId, servings ->
                        navController.navigate(CookingModeRoute(recipeId, servings))
                    },
                )
            }
            composable<ShoppingListRoute> {
                ShoppingListScreen()
            }
            composable<SettingsRoute> {
                val context = LocalContext.current
                SettingsScreen(
                    // Politika herkese açık bir URL'de barınıyor (issue #9);
                    // uygulama içi bir kopya ikinci bir doğruluk kaynağı
                    // olurdu. Tarayıcı adresi kullanıcıya da gösterir.
                    //
                    // `runCatching`: tarayıcısı olmayan cihazda
                    // `ActivityNotFoundException` gelir ve ayarlar ekranında
                    // çökmek, bağlantının açılmamasından kötüdür.
                    onOpenPrivacyPolicy = { url ->
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                        }
                    },
                    onNavigateToOnboarding = { navController.navigate(OnboardingRoute) },
                    onNavigateToOssLicenses = { navController.navigate(OssLicensesRoute) },
                    onNavigateToAccount = { navController.navigate(AccountRoute) },
                    onNavigateToAisleSettings = { navController.navigate(AisleSettingsRoute) },
                    onOpenQuotaLimit = {
                        navController.navigate(QuotaLimitRoute) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable<OssLicensesRoute> {
                OssLicensesScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable<AisleSettingsRoute> {
                AisleSettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable<AccountRoute> {
                AccountScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable<QuotaLimitRoute> {
                QuotaLimitScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onStartPurchase = { /* #105 bağlayacak */ },
                )
            }
        }
    }
}
