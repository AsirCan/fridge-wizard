package com.fridgewizard.app.presentation.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.ingredients.IngredientsScreen
import com.fridgewizard.app.presentation.onboarding.OnboardingScreen
import com.fridgewizard.app.presentation.pantry.PantryScreen
import com.fridgewizard.app.presentation.recognition.RecognitionScreen
import com.fridgewizard.app.presentation.recipes.RecipesScreen
import com.fridgewizard.app.presentation.saved.HistoryRecipeDetailScreen
import com.fridgewizard.app.presentation.saved.SavedRecipeDetailScreen
import com.fridgewizard.app.presentation.saved.SavedRecipesScreen
import com.fridgewizard.app.presentation.settings.OssLicensesScreen
import com.fridgewizard.app.presentation.settings.SettingsScreen
import com.fridgewizard.app.presentation.shopping.ShoppingListScreen
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween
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

/**
 * Tanıtım (issue #22). İlk açılışta başlangıç hedefidir; Ayarlar'dan da
 * elle açılabilir. Alt gezinmede sekmesi yoktur, çubuk gizlenir.
 */
@Serializable
data object OnboardingRoute

/**
 * Alt gezinme sekmeleri (ROADMAP 11a — Faz 5b): dört üst düzey hedef.
 * Tarif/tanıma/detay gibi akış ekranları tam ekran açılır, çubuk gizlenir.
 */
private data class TopLevelDestination(
    val route: Any,
    val icon: ImageVector,
    val labelRes: Int,
    val contentDescRes: Int,
    val testTag: String,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(
        route = IngredientsRoute,
        icon = Icons.Filled.Home,
        labelRes = R.string.nav_home_label,
        contentDescRes = R.string.nav_home_content_desc,
        testTag = "nav_home_button",
    ),
    TopLevelDestination(
        route = SavedRecipesRoute,
        icon = Icons.Filled.Favorite,
        labelRes = R.string.nav_saved_label,
        contentDescRes = R.string.nav_saved_content_desc,
        testTag = "nav_saved_button",
    ),
    TopLevelDestination(
        route = ShoppingListRoute,
        icon = Icons.Filled.ShoppingCart,
        labelRes = R.string.nav_shopping_label,
        contentDescRes = R.string.nav_shopping_content_desc,
        testTag = "nav_shopping_button",
    ),
    TopLevelDestination(
        route = SettingsRoute,
        icon = Icons.Filled.Settings,
        labelRes = R.string.nav_settings_label,
        contentDescRes = R.string.nav_settings_content_desc,
        testTag = "nav_settings_button",
    ),
)

/**
 * Sekme rotalarının Navigation'ın gördüğü ad karşılığı. Geçiş animasyonu
 * seçimi buna bakar (issue #25): iki uç da sekmeyse yanal hareket, değilse
 * yığın hareketi. Aynı dosyada türetilir ki liste ile ayrışamasın.
 */
internal val topLevelRouteNames: Set<String> =
    topLevelDestinations.mapNotNullTo(mutableSetOf()) { it.route::class.qualifiedName }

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

    Scaffold(
        // Kenar dolgularını içerideki ekran Scaffold'ları yönetir; burada yalnız
        // alt çubuk yüksekliği hesaba katılır (çift dolguyu önler).
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            // Çubuk akış ekranlarında görünmez. Eskiden anında yok oluyordu ve
            // altındaki içerik 80dp zıplıyordu; şimdi yüksekliğiyle birlikte
            // kayarak iniyor — Scaffold dolguyu her karede yeniden hesaplar,
            // içerik de onunla akar (issue #25).
            AnimatedVisibility(
                visible = selectedTopLevel != null,
                enter = expandVertically(animationSpec = motionTween(MotionTokens.DURATION_SCREEN_MILLIS)) +
                    slideInVertically(
                        animationSpec = motionTween(MotionTokens.DURATION_SCREEN_MILLIS),
                        initialOffsetY = { height -> height },
                    ),
                exit = shrinkVertically(animationSpec = motionTween(MotionTokens.DURATION_SCREEN_MILLIS)) +
                    slideOutVertically(
                        animationSpec = motionTween(MotionTokens.DURATION_SCREEN_MILLIS),
                        targetOffsetY = { height -> height },
                    ),
            ) {
                NavigationBar {
                    topLevelDestinations.forEach { destination ->
                        val contentDesc = stringResource(destination.contentDescRes)
                        NavigationBarItem(
                            selected = destination == selectedTopLevel,
                            onClick = {
                                if (destination != selectedTopLevel) {
                                    navController.navigate(destination.route) {
                                        popUpTo(IngredientsRoute) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = contentDesc,
                                )
                            },
                            label = { Text(text = stringResource(destination.labelRes)) },
                            modifier = Modifier.testTag(destination.testTag),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding),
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
                )
            }
            composable<SavedRecipeDetailRoute> { entry ->
                val route = entry.toRoute<SavedRecipeDetailRoute>()
                SavedRecipeDetailScreen(
                    recipeId = route.recipeId,
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable<HistoryRecipeDetailRoute> { entry ->
                val route = entry.toRoute<HistoryRecipeDetailRoute>()
                HistoryRecipeDetailScreen(
                    recipeId = route.recipeId,
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable<ShoppingListRoute> {
                ShoppingListScreen()
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    onNavigateToOnboarding = { navController.navigate(OnboardingRoute) },
                    onNavigateToOssLicenses = { navController.navigate(OssLicensesRoute) },
                )
            }
            composable<OssLicensesRoute> {
                OssLicensesScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }
    }
}
