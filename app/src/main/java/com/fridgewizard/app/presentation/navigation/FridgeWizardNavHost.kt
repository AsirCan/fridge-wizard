package com.fridgewizard.app.presentation.navigation

import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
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
import com.fridgewizard.app.presentation.share.IncomingShare
import com.fridgewizard.app.presentation.shopping.ShoppingListScreen
import com.fridgewizard.app.presentation.update.UpdateRequiredScreen
import com.fridgewizard.app.presentation.upgrade.QuotaLimitScreen
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.flow.Flow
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
 * Bağlantıdan tarif içe aktarma önizlemesi (issue #150, #195, ADR-0023).
 *
 * Kayıtlı sekmesinden veya sistem Paylaş menüsünden (`ACTION_SEND` `text/plain`,
 * ADR-0014 Karar 7) açılır; alt gezinmede sekmesi **yoktur** ve
 * `topLevelDestinations` listesinde olmadığı için gezinme çubuğu kendiliğinden
 * gizlenir — Kiler ve Hesap ile aynı mekanizma.
 *
 * Uygulama içi giriş (`ImportPreviewRoute()`) argümansız açılır. Paylaş
 * menüsünden gelindiğinde ayıklanan adres [sharedUrl] olarak rota argümanında
 * taşınır (type-safe serileştirme URL kodlamasını üstlenir); paylaşılan metinde
 * geçerli bir bağlantı bulunamazsa [sharedWithoutUrl] `true` geçilerek ekranda
 * bilgilendirme gösterilir. Gelen deep link (`ACTION_VIEW` / `BROWSABLE`)
 * ADR-0014 Karar 6 uyarınca hâlâ ertelenmiş ve kapalıdır.
 */
@Serializable
data class ImportPreviewRoute(
    val sharedUrl: String? = null,
    val sharedWithoutUrl: Boolean = false,
)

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

/**
 * Zorunlu güncelleme ekranı (issue #237).
 *
 * Sunucudan 426 `UPGRADE_REQUIRED` geldiğinde `NavHost` seviyesinde açılır
 * (tanıtım sırasında dahil). Tanıtım tamamlanmışsa (yığında [IngredientsRoute]
 * varsa) gezinme çubuğu/rayı görünür kalır ki kullanıcı çevrimdışı hedeflere
 * doğrudan geçebilsin; ilk açılış tanıtımı sırasında gezinme çubuğu ve
 * çevrimdışı düğmesi gizlenir. Ekrandan çıkan her yol önce bu rotayı yığından
 * atar; böylece hiçbir sekmenin kaydedilmiş durumuna girmez.
 */
@Serializable
data object UpdateRequiredRoute

@Composable
fun FridgeWizardNavHost(
    navController: NavHostController = rememberNavController(),
    appStartViewModel: AppStartViewModel = hiltViewModel(),
    pendingShare: IncomingShare? = null,
    onConsumePendingShare: () -> Unit = {},
) {
    val appStartState by appStartViewModel.state.collectAsStateWithLifecycle()

    // Bayrak okunmadan NavHost kurulmaz: yanlış başlangıç hedefiyle kurulursa
    // tanıtım bir kare görünüp kaybolur (ya da tam tersi). LOADING boyunca
    // MainActivity sistem açılış ekranını `setKeepOnScreenCondition` ile tutar,
    // dolayısıyla kullanıcı boş kare görmez (issue #239).
    // LOADING durumunda NavHost henüz kurulmadığı için bekleyen paylaşım
    // tüketilmeden korunur; ONBOARDING'de ise tanıtım bitip ana akışa
    // geçildiğinde tüketilir (ADR-0014 Karar 7, #195).
    when (appStartState) {
        AppStartState.LOADING -> Unit
        AppStartState.ONBOARDING -> FridgeWizardNavHostContent(
            navController = navController,
            startDestination = OnboardingRoute,
            pendingShare = pendingShare,
            onConsumePendingShare = onConsumePendingShare,
            updateRequiredEvents = appStartViewModel.updateRequiredEvents,
        )
        AppStartState.MAIN -> FridgeWizardNavHostContent(
            navController = navController,
            startDestination = IngredientsRoute,
            pendingShare = pendingShare,
            onConsumePendingShare = onConsumePendingShare,
            updateRequiredEvents = appStartViewModel.updateRequiredEvents,
        )
    }
}

@Composable
private fun FridgeWizardNavHostContent(
    navController: NavHostController,
    startDestination: Any,
    pendingShare: IncomingShare?,
    onConsumePendingShare: () -> Unit,
    updateRequiredEvents: Flow<Unit>,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val hasIngredientsInBackStack = remember(navController, backStackEntry) {
        navController.hasBackStackEntry<IngredientsRoute>()
    }
    val selectedTopLevel = topLevelDestinations.firstOrNull { destination ->
        currentDestination?.route == destination.route::class.qualifiedName
    }
    val showNavigation = shouldShowNavigation(
        selectedTopLevel = selectedTopLevel,
        currentDestination = currentDestination,
        hasIngredientsInBackStack = hasIngredientsInBackStack,
    )
    // Geçiş lambda'ları `@Composable` değil; tercih burada okunup yakalanır.
    // Kullanıcı ayarı değiştirince bu blok yeniden çalışır ve lambda'lar tazelenir.
    val reduceMotion = LocalReduceMotion.current

    val navigateToTopLevel: (Any) -> Unit = { route ->
        navController.navigateToTopLevelDestination(route)
    }

    ConsumeIncomingShareEffect(
        navController = navController,
        currentDestination = currentDestination,
        pendingShare = pendingShare,
        onConsumePendingShare = onConsumePendingShare,
        navigateToTopLevel = navigateToTopLevel,
    )

    ObserveUpdateRequiredEffect(
        navController = navController,
        updateRequiredEvents = updateRequiredEvents,
    )

    // Gezinme kabuğu (alt çubuk ↔ ray) ve içerik panosu ayrı bir dosyada:
    // pencere sınıfına bağlı tüm kararlar orada toplanıyor (issue #26).
    AppNavigationScaffold(
        selected = selectedTopLevel,
        showNavigation = showNavigation,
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
                val capturedPhotoToken by backStackEntry.savedStateHandle
                    .getStateFlow<String?>(KEY_CAMERA_PHOTO_TOKEN, null)
                    .collectAsStateWithLifecycle()

                LaunchedEffect(capturedPhotoToken) {
                    val token = capturedPhotoToken
                    if (token != null) {
                        backStackEntry.savedStateHandle.remove<String>(KEY_CAMERA_PHOTO_TOKEN)
                        viewModel.onAction(
                            com.fridgewizard.app.presentation.recognition.RecognitionAction.CapturedPhotoReady(token),
                        )
                    }
                }

                RecognitionScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToCamera = { navController.navigate(CameraRoute) },
                    viewModel = viewModel,
                )
            }
            composable<CameraRoute> { cameraEntry ->
                com.fridgewizard.app.presentation.camera.CameraScreen(
                    onNavigateBack = {
                        if (navController.currentBackStackEntry?.id == cameraEntry.id) {
                            navController.popBackStack()
                        }
                    },
                    onPhotoCaptured = { photoToken ->
                        navController.deliverCapturedPhotoAndPop(
                            cameraEntryId = cameraEntry.id,
                            photoToken = photoToken,
                        )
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
                    onNavigateToSavedRecipes = { navigateToTopLevel(SavedRecipesRoute) },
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
                    onImportFromLink = { navController.navigate(ImportPreviewRoute()) },
                    onNavigateToAccount = {
                        navController.navigate(AccountRoute) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToIngredients = { navigateToTopLevel(IngredientsRoute) },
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
            composable<UpdateRequiredRoute> {
                UpdateRequiredScreen(
                    onNavigateToSavedRecipes = {
                        navController.navigateFromUpdateRequiredToSavedRecipes()
                    },
                    onNavigateBack = {
                        navController.popUpdateRequiredIfPresent()
                    },
                    showOfflineAction = hasIngredientsInBackStack,
                )
            }
        }
    }
}

/**
 * Alt gezinme sekmeleri arasında durum koruyarak geçiş yapar: mevcut sekmenin
 * yığını [IngredientsRoute] üstünde kaydedilir (`saveState = true`), hedef
 * sekmenin önceden kaydedilmiş yığını varsa geri yüklenir (`restoreState = true`).
 *
 * Güncelleme ekranı ([UpdateRequiredRoute]) hiçbir sekmenin kaydedilmiş
 * durumuna girmesin diye sekme değişiminden önce yığından atılır (issue #237).
 */
internal fun NavHostController.navigateToTopLevelDestination(route: Any) {
    popUpdateRequiredIfPresent()
    navigate(route) {
        popUpTo(IngredientsRoute) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Zorunlu güncelleme ekranından çevrimdışı [SavedRecipesRoute] hedefine geçer
 * (issue #237).
 *
 * Önce [UpdateRequiredRoute] yığından düşürülür ki hiçbir sekmenin kaydedilmiş
 * durumuna girmesin. Mevcut yığında zaten [SavedRecipesRoute] varsa (ör.
 * `SavedRecipesRoute → ImportPreviewRoute` üstünde 426 alındıysa) üstteki
 * çevrimiçi ekranlar atılarak doğrudan [SavedRecipesRoute]'a inilir; yoksa
 * `restoreState` kapalı olarak Kayıtlı sekmesine geçilir.
 */
internal fun NavHostController.navigateFromUpdateRequiredToSavedRecipes() {
    popUpdateRequiredIfPresent()
    if (!hasBackStackEntry<IngredientsRoute>()) return
    if (currentDestination?.route == SavedRecipesRoute::class.qualifiedName) return
    if (hasBackStackEntry<SavedRecipesRoute>() &&
        popBackStack<SavedRecipesRoute>(inclusive = false)
    ) {
        return
    }
    navigate(SavedRecipesRoute) {
        popUpTo(IngredientsRoute) { saveState = true }
        launchSingleTop = true
        restoreState = false
    }
}

/**
 * Geri yığınında [UpdateRequiredRoute] girişi varsa yığından düşürür (issue #237).
 *
 * Rota gezinme grafiğinde kayıtlı değilse (ör. daraltılmış test grafikleri)
 * veya yığında yer almıyorsa fırlatmaz ve yığına dokunmadan `false` döner.
 */
internal fun NavHostController.popUpdateRequiredIfPresent(): Boolean {
    if (!hasBackStackEntry<UpdateRequiredRoute>()) return false
    return popBackStack<UpdateRequiredRoute>(inclusive = true)
}

/**
 * Belirtilen rotanın geçerli geri yığınında bulunup bulunmadığını döndürür.
 *
 * Grafik henüz kurulmamışsa veya rota grafikte kayıtlı değilse fırlatmak
 * yerine `false` döner.
 */
internal inline fun <reified T : Any> NavHostController.hasBackStackEntry(): Boolean =
    runCatching { getBackStackEntry<T>() }.isSuccess

/**
 * Gezinme çubuğunun/rayının görünür olup olmayacağını belirler.
 *
 * Üst düzey sekmelerde daima görünür; [UpdateRequiredRoute] üzerinde ise
 * yalnızca tanıtım tamamlanmışsa (yığında [IngredientsRoute] varsa) gösterilir
 * (issue #237).
 */
internal fun shouldShowNavigation(
    selectedTopLevel: TopLevelDestination?,
    currentDestination: NavDestination?,
    hasIngredientsInBackStack: Boolean,
): Boolean = selectedTopLevel != null ||
    (currentDestination?.route == UpdateRequiredRoute::class.qualifiedName &&
        hasIngredientsInBackStack)

/**
 * Bekleyen `ACTION_SEND` paylaşımını ana akış `NavHost`'u hazır olduğunda
 * tüketip geri yığınını sentezler (issue #195, ADR-0014 Karar 7).
 *
 * ## Ne zaman tüketilir?
 *
 * - `AppStartState.LOADING` sırasında bu bileşen hiç kurulmadığı için paylaşım
 *   beklemede kalır.
 * - `NavHost` grafiği bağlanana kadar (`currentDestination == null`) ve
 *   kullanıcı tanıtım ekranındayken (`OnboardingRoute` — ister ilk açılışta
 *   `AppStartState.ONBOARDING`, ister Ayarlar'dan yeniden açılmış olsun)
 *   paylaşım tüketilmez. İlk açılışta `AppStartViewModel.state` başlangıç
 *   kararını bir kez verdiği için tanıtım tamamlanıp `IngredientsRoute`'a
 *   geçildiğinde [currentDestination] değişimi bu etkiyi hemen tetikler ve
 *   paylaşım kaybolmadan işlenir.
 *
 * ## Geri yığını sentezi ve ikinci paylaşım davranışı
 *
 * Önce [navigateToTopLevel] ile `SavedRecipesRoute`'a geçilir, ardından
 * `launchSingleTop` olmadan `ImportPreviewRoute(sharedUrl, sharedWithoutUrl)`
 * itilir. Sonuç yığını `IngredientsRoute` → `SavedRecipesRoute` →
 * `ImportPreviewRoute` olur; önizlemede Geri ve kayıt sonrası mevcut
 * `popBackStack` sözleşmesiyle Kayıtlı'ya dönülür.
 *
 * Uygulama açıkken ve Kayıtlı sekmesinde yarım kalmış bir önizleme varken
 * ikinci bir paylaşım geldiğinde, `popUpTo(IngredientsRoute) { saveState = true }`
 * Kayıtlı yığınını (yarım kalan önizleme dahil) saklar ve `restoreState = true`
 * aynı yığını geri yükler; yeni `ImportPreviewRoute` onun **üstüne** itilir.
 * Böylece yarım kalan önizleme ezilmez ve Geri tuşuyla ona dönülür.
 *
 * ## Tek seferlik tüketim garantisi
 *
 * `LaunchedEffect(pendingShare, isMainFlowReady)` ana iş parçacığında askı
 * noktası (suspension point) olmadan çalışır: önce bekleyen değer yerel
 * değişkene alınır, hemen [onConsumePendingShare] çağrılarak `StateFlow` ve
 * `SavedStateHandle` temizlenir, ardından iki gezinme çağrısı aynı çerçevede
 * ardışık olarak yürütülür. Böylece yeniden-kompozisyon, ekran döndürme veya
 * süreç ölümünde aynı paylaşım ikinci kez itilemez; döndürme ve süreç ölümünde
 * geri yığınını `NavController` kendisi geri kurar ve o noktada bekleyen
 * paylaşım zaten `null`'dır.
 */
@Composable
internal fun ConsumeIncomingShareEffect(
    navController: NavHostController,
    currentDestination: NavDestination?,
    pendingShare: IncomingShare?,
    onConsumePendingShare: () -> Unit,
    navigateToTopLevel: (Any) -> Unit,
) {
    val currentConsume by rememberUpdatedState(onConsumePendingShare)
    val currentNavigateToTopLevel by rememberUpdatedState(navigateToTopLevel)
    val isMainFlowReady = currentDestination != null &&
        currentDestination.route != OnboardingRoute::class.qualifiedName

    LaunchedEffect(pendingShare, isMainFlowReady) {
        val share = pendingShare ?: return@LaunchedEffect
        if (!isMainFlowReady) return@LaunchedEffect

        currentConsume()
        currentNavigateToTopLevel(SavedRecipesRoute)
        navController.navigate(
            ImportPreviewRoute(
                sharedUrl = share.sharedUrl,
                sharedWithoutUrl = share.sharedWithoutUrl,
            ),
        )
    }
}

/**
 * Çekilen fotoğraf jetonunu bir önceki ekrana (`RecognitionRoute`) tek seferlik
 * aktarır ve yalnızca [cameraEntryId] hâlâ yığının en üstündeyse geri çıkar (issue #234).
 *
 * Çift dokunuş veya pop animasyonu sırasında ikinci bir çağrı gelirse `false`
 * döner; böylece alttaki tanıma ekranı yanlışlıkla kapatılmaz.
 */
internal fun NavHostController.deliverCapturedPhotoAndPop(
    cameraEntryId: String,
    photoToken: String,
): Boolean {
    if (currentBackStackEntry?.id != cameraEntryId) return false
    val targetEntry = previousBackStackEntry
    return if (targetEntry != null) {
        // Yalnızca hafif bir jeton taşınır; fotoğraf baytları gezinme argümanına
        // veya diske yazılmaz (issue #234).
        targetEntry.savedStateHandle[KEY_CAMERA_PHOTO_TOKEN] = photoToken
        if (popBackStack()) {
            true
        } else {
            targetEntry.savedStateHandle.remove<String>(KEY_CAMERA_PHOTO_TOKEN)
            false
        }
    } else {
        popBackStack()
        false
    }
}

/**
 * Süreç genelindeki 426 `UPGRADE_REQUIRED` olaylarını gözler ve güncelleme
 * ekranına yönlendirir (issue #237).
 *
 * Tanıtım (`OnboardingRoute`) sırasında da çalışır. Kullanıcı zaten
 * [UpdateRequiredRoute] üzerindeyse aynı ekranı tekrar yığına itmez
 * (`launchSingleTop = true`).
 */
@Composable
internal fun ObserveUpdateRequiredEffect(
    navController: NavHostController,
    updateRequiredEvents: Flow<Unit>,
) {
    LaunchedEffect(navController, updateRequiredEvents) {
        updateRequiredEvents.collect {
            if (navController.currentDestination?.route != UpdateRequiredRoute::class.qualifiedName) {
                navController.navigate(UpdateRequiredRoute) {
                    launchSingleTop = true
                }
            }
        }
    }
}

internal const val KEY_CAMERA_PHOTO_TOKEN = "camera_photo_token"
