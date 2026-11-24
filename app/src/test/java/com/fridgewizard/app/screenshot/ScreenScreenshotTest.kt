package com.fridgewizard.app.screenshot

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.presentation.account.AccountContent
import com.fridgewizard.app.presentation.account.AccountSignInError
import com.fridgewizard.app.presentation.account.AccountUiState
import com.fridgewizard.app.presentation.common.SaveRecipeSheetContent
import com.fridgewizard.app.presentation.cooking.CookingModeContent
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewContent
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewUiState
import com.fridgewizard.app.presentation.ingredients.IngredientInputError
import com.fridgewizard.app.presentation.ingredients.IngredientsContent
import com.fridgewizard.app.presentation.ingredients.IngredientsUiState
import com.fridgewizard.app.presentation.onboarding.OnboardingPages
import com.fridgewizard.app.presentation.pantry.PantryContent
import com.fridgewizard.app.presentation.pantry.PantryUiState
import com.fridgewizard.app.presentation.recipes.LoadingInputSummary
import com.fridgewizard.app.presentation.recipes.LoadingPhase
import com.fridgewizard.app.presentation.recipes.RecipesContent
import com.fridgewizard.app.presentation.recipes.RecipesUiState
import com.fridgewizard.app.presentation.recognition.RecognitionContent
import com.fridgewizard.app.presentation.report.ReportRecipeSheetContent
import com.fridgewizard.app.presentation.saved.SavedRecipesContent
import com.fridgewizard.app.presentation.saved.SavedRecipesUiState
import com.fridgewizard.app.presentation.saved.SavedSection
import com.fridgewizard.app.presentation.aisles.AisleSettingsContent
import com.fridgewizard.app.presentation.aisles.AisleSettingsUiState
import com.fridgewizard.app.presentation.camera.CameraContent
import com.fridgewizard.app.presentation.camera.CameraPermissionRationaleContent
import com.fridgewizard.app.presentation.settings.SettingsContent
import com.fridgewizard.app.presentation.settings.SettingsUiState
import com.fridgewizard.app.presentation.shopping.ShoppingListContent
import com.fridgewizard.app.presentation.shopping.ShoppingListUiState
import com.fridgewizard.app.presentation.update.UpdateRequiredContent
import com.fridgewizard.app.presentation.update.UpdateRequiredUiState
import com.fridgewizard.app.presentation.upgrade.QuotaLimitContent
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Görsel regresyon kapısı (issue #14, ROADMAP §11a D4).
 *
 * Her test bir ekranı/durumu matrisin sekiz kombinasyonunda çizer
 * (bkz. [ScreenshotMatrix]). Bilinçsiz bir tasarım değişikliği altın
 * görüntülerle uyuşmaz ve PR kırmızıya döner.
 *
 * `@Config(sdk = [34])`: Robolectric'in çizim yaptığı Android sürümü sabitlenir.
 * `compileSdk` yükseldiğinde altın görüntüler kendiliğinden değişmesin diye
 * bilinçli olarak sabit — sürüm yükseltmesi ayrı ve görünür bir karar olmalı.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenScreenshotTest {

    // ── Malzemeler ──────────────────────────────────────────────────────────

    @Test
    fun ingredientsEmpty() = captureScreenshotMatrix("ingredients_empty") {
        IngredientsContent(
            state = IngredientsUiState(),
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }

    @Test
    fun ingredientsPantrySuggestions() = captureScreenshotMatrix("ingredients_pantry_suggestions") {
        IngredientsContent(
            state = ScreenshotFixtures.ingredientsPantrySuggestions,
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }

    @Test
    fun ingredientsFilled() = captureScreenshotMatrix("ingredients_filled") {
        IngredientsContent(
            state = IngredientsUiState(
                ingredients = ScreenshotFixtures.ingredients,
                servings = 4,
                maxTimeText = "45",
            ),
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }

    @Test
    fun ingredientsInputError() = captureScreenshotMatrix("ingredients_error") {
        IngredientsContent(
            state = IngredientsUiState(
                draftName = "  ",
                inputError = IngredientInputError.NAME_REQUIRED,
            ),
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }

    @Test
    fun ingredientsReadinessMidway() = captureScreenshotMatrix("ingredients_readiness_midway") {
        IngredientsContent(
            state = ScreenshotFixtures.ingredientsReadinessMidway,
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }

    @Test
    fun ingredientsReadinessFinalStretch() =
        captureScreenshotMatrix("ingredients_readiness_final_stretch") {
            IngredientsContent(
                state = ScreenshotFixtures.ingredientsReadinessFinalStretch,
                onAction = {},
                onNavigateToRecognition = {},
                onNavigateToPantry = {},
            )
        }

    @Test
    fun ingredientsQuotaIndicator() = captureScreenshotMatrix("ingredients_quota_indicator") {
        IngredientsContent(
            state = ScreenshotFixtures.ingredientsQuotaIndicator,
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }

    // ── Tarif ───────────────────────────────────────────────────────────────

    @Test
    fun recipeReady() = captureScreenshotMatrix("recipe_ready") {
        RecipesContent(
            state = RecipesUiState(recipe = ScreenshotFixtures.recipe),
            onAction = {},
            onNavigateBack = {},
            onStartCooking = { _, _ -> },
        )
    }

    @Test
    fun recipeSaved() = captureScreenshotMatrix("recipe_saved") {
        RecipesContent(
            state = RecipesUiState(recipe = ScreenshotFixtures.recipe, isSaved = true),
            onAction = {},
            onNavigateBack = {},
            onStartCooking = { _, _ -> },
        )
    }

    @Test
    fun recipeLoadingStages() = captureScreenshotMatrix("recipe_loading_stages") {
        // Ekranın kendisi çizilir: Scaffold, tema arka planı ve iç boşluklar
        // gerçek ekranla aynı yerden gelir (issue #201). İskelet eşiği
        // atlanır, yoksa yükleme gövdesi ilk karede çizilmezdi.
        RecipesContent(
            state = RecipesUiState(
                isLoading = true,
                loadingInput = LoadingInputSummary(
                    ingredientCount = 7,
                    allergens = listOf("fındık"),
                    cuisine = "turkish",
                ),
                loadingPhase = LoadingPhase.RequestSent,
            ),
            onAction = {},
            onNavigateBack = {},
            onStartCooking = { _, _ -> },
            skipSkeletonDelay = true,
        )
    }

    @Test
    fun recipeLoadingTakingLong() = captureScreenshotMatrix("recipe_loading_taking_long") {
        RecipesContent(
            state = RecipesUiState(
                isLoading = true,
                loadingInput = LoadingInputSummary(ingredientCount = 7),
                loadingPhase = LoadingPhase.RequestSent,
                isTakingLong = true,
            ),
            onAction = {},
            onNavigateBack = {},
            onStartCooking = { _, _ -> },
            skipSkeletonDelay = true,
        )
    }

    @Test
    fun recipeError() = captureScreenshotMatrix("recipe_error") {
        RecipesContent(
            state = RecipesUiState(error = AppError.Network),
            onAction = {},
            onNavigateBack = {},
            onStartCooking = { _, _ -> },
        )
    }

    // ── Kayıtlı ─────────────────────────────────────────────────────────────

    @Test
    fun savedList() = captureScreenshotMatrix("saved_list") {
        SavedRecipesContent(
            state = SavedRecipesUiState(isLoading = false, savedCount = 2),
            recipes = pagingItemsOf(ScreenshotFixtures.savedRecipes),
            onAction = {},
            onOpenRecipe = {},
            onOpenHistoryRecipe = {},
        )
    }

    @Test
    fun savedEmpty() = captureScreenshotMatrix("saved_empty") {
        SavedRecipesContent(
            state = SavedRecipesUiState(isLoading = false, savedCount = 0),
            recipes = pagingItemsOf(emptyList()),
            onAction = {},
            onOpenRecipe = {},
            onOpenHistoryRecipe = {},
        )
    }

    @Test
    fun savedHistory() = captureScreenshotMatrix("saved_history") {
        SavedRecipesContent(
            state = SavedRecipesUiState(
                isLoading = false,
                section = SavedSection.HISTORY,
                history = ScreenshotFixtures.history,
            ),
            recipes = pagingItemsOf(emptyList()),
            onAction = {},
            onOpenRecipe = {},
            onOpenHistoryRecipe = {},
        )
    }

    // ── Alışveriş ───────────────────────────────────────────────────────────

    @Test
    fun shoppingList() = captureScreenshotMatrix("shopping_list") {
        ShoppingListContent(
            state = ShoppingListUiState(isLoading = false, items = ScreenshotFixtures.shoppingItems),
            onAction = {},
        )
    }

    @Test
    fun shoppingEmpty() = captureScreenshotMatrix("shopping_empty") {
        ShoppingListContent(
            state = ShoppingListUiState(isLoading = false, items = emptyList()),
            onAction = {},
        )
    }

    // ── Kiler ───────────────────────────────────────────────────────────────

    @Test
    fun pantryList() = captureScreenshotMatrix("pantry_list") {
        PantryContent(
            state = PantryUiState(isLoading = false, items = ScreenshotFixtures.pantryItems),
            onAction = {},
            onNavigateBack = {},
        )
    }

    @Test
    fun pantrySeedNotice() = captureScreenshotMatrix("pantry_seed_notice") {
        PantryContent(
            state = ScreenshotFixtures.pantrySeedNotice,
            onAction = {},
            onNavigateBack = {},
        )
    }

    // ── Tanıma ──────────────────────────────────────────────────────────────

    @Test
    fun recognitionCandidates() = captureScreenshotMatrix("recognition_candidates") {
        RecognitionContent(
            state = ScreenshotFixtures.recognitionState,
            onAction = {},
            onNavigateBack = {},
            onPickPhoto = {},
        )
    }

    // ── Ayarlar ─────────────────────────────────────────────────────────────

    @Test
    fun settings() = captureScreenshotMatrix("settings") {
        SettingsContent(
            state = SettingsUiState(
                dietTags = setOf("vegetarian", "gluten_free"),
                allergens = listOf("fındık"),
                // Adres yapılandırılmış hâl: bağlantı satırı kapılara girsin (issue #9).
                privacyPolicyUrl = "https://buzdolabisihirbazi.example/gizlilik",
            ),
            onAction = {},
            onNavigateToOnboarding = {},
            onNavigateToOssLicenses = {},
            onOpenPrivacyPolicy = {},
            onNavigateToAisleSettings = {},
            onNavigateToAccount = {},
        )
    }

    /**
     * Ayarların **tamamı** tek karede (issue #161).
     *
     * Telefon oranındaki `settings` altını ekranın yalnız üst kısmını
     * yakalıyor; ekran büyüdükçe alt yarısı görsel kapının dışında kaldı.
     * #155'te eklenen öğrenme anahtarı hiçbir altını değiştirmemişti — ölçüldü.
     *
     * Bu yakalama o boşluğu kapatıyor ve **onay için değil**: adındaki `_full`
     * eki, proje sahibinin tasarımı onaylarken buna bakmasının beklenmediğini
     * söylüyor. Telefon oranındaki altınlar olduğu gibi duruyor.
     */
    @Test
    fun settingsFull() = captureFullHeightScreenshot("settings") {
        SettingsContent(
            state = SettingsUiState(
                isLoading = false,
                dietTags = setOf("vegetarian", "gluten_free"),
                allergens = listOf("fındık"),
                // Adres yapılandırılmış hâl: bağlantı satırı kapılara girsin (issue #9).
                privacyPolicyUrl = "https://buzdolabisihirbazi.example/gizlilik",
                // Öğrenme açık: sıfırlama düğmesi de kareye girsin, yoksa
                // kapının görmediği bir alt bölüm kalırdı.
                isAisleOrderLearningEnabled = true,
            ),
            onAction = {},
            onNavigateToOnboarding = {},
            onNavigateToOssLicenses = {},
            onOpenPrivacyPolicy = {},
            onNavigateToAisleSettings = {},
            onNavigateToAccount = {},
        )
    }

    // -- Reyon yönetimi (issue #154) ---------------------------------------

    @Test
    fun aisleSettings() = captureScreenshotMatrix("aisle_settings") {
        AisleSettingsContent(
            state = AisleSettingsUiState(isLoading = false, aisles = ScreenshotFixtures.aisles),
            onAction = {},
            onNavigateBack = {},
        )
    }

    // -- Hesap (issue #103) ------------------------------------------------

    @Test
    fun accountSignedOut() = captureScreenshotMatrix("account_signed_out") {
        AccountContent(
            state = AccountUiState(isLoading = false),
            onAction = {},
            onNavigateBack = {},
        )
    }

    @Test
    fun accountSignedIn() = captureScreenshotMatrix("account_signed_in") {
        AccountContent(
            state = AccountUiState(isLoading = false, signedInEmail = "ornek@gmail.com"),
            onAction = {},
            onNavigateBack = {},
        )
    }

    @Test
    fun accountSignInError() = captureScreenshotMatrix("account_sign_in_error") {
        AccountContent(
            state = AccountUiState(
                isLoading = false,
                signInError = AccountSignInError.NO_ACCOUNT,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }


    // -- Pişirme modu (issue #149) -----------------------------------------

    @Test
    fun cookingModeStep() = captureScreenshotMatrix("cooking_step") {
        CookingModeContent(
            state = ScreenshotFixtures.cookingStep,
            onAction = {},
            onNavigateBack = {},
        )
    }

    @Test
    fun cookingModeTimerIdle() = captureScreenshotMatrix("cooking_timer_idle") {
        CookingModeContent(
            state = ScreenshotFixtures.cookingTimerIdle,
            onAction = {},
            onNavigateBack = {},
        )
    }

    @Test
    fun cookingModeTimerRunning() = captureScreenshotMatrix("cooking_timer_running") {
        CookingModeContent(
            state = ScreenshotFixtures.cookingTimerRunning,
            onAction = {},
            onNavigateBack = {},
        )
    }

    /**
     * Tamamlanma paneli (issue #202): adım gövdesi ve gezinme çubuğu yerine
     * tek eylemli panel. Altın adı sayaç hâlleriyle aynı kalıpta.
     */
    @Test
    fun cookingModeCompleted() = captureScreenshotMatrix("cooking_completed") {
        CookingModeContent(
            state = ScreenshotFixtures.cookingCompleted,
            onAction = {},
            onNavigateBack = {},
        )
    }

    // -- Bağlantıdan içe aktarma (issue #150) -------------------------------

    /**
     * Boş hâl ayrı çiziliyor: ekran ilk açıldığında yalnız adres alanı ve
     * "Getir" düğmesi görünür. Yalnız dolu hâli kapıya sokmak, kullanıcının
     * **her zaman** gördüğü ilk kareyi kapının dışında bırakırdı.
     */
    @Test
    fun importPreviewEmpty() = captureScreenshotMatrix("import_preview_empty") {
        ImportPreviewContent(
            state = ImportPreviewUiState(),
            onAction = {},
            onNavigateBack = {},
        )
    }

    @Test
    fun importPreviewLoaded() = captureScreenshotMatrix("import_preview_loaded") {
        ImportPreviewContent(
            state = ScreenshotFixtures.importPreview,
            onAction = {},
            onNavigateBack = {},
        )
    }

    /**
     * Hata hâli: sayfa okunabilir bir tarif yayımlamıyor. Kabul ölçütü
     * "uygulama çökmez, yerelleştirilmiş mesaj gösterir" diyor ve bir mesajın
     * gerçekten **çizildiğini** ancak görsel kapı gösterir.
     */
    @Test
    fun importPreviewError() = captureScreenshotMatrix("import_preview_error") {
        ImportPreviewContent(
            state = ImportPreviewUiState(
                url = "https://ornek-yemek-tarifleri.com/blog/mutfak-notlari",
                error = AppError.NoRecipeAtLink,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }

    // -- Tanıtım (issue #199) ----------------------------------------------

    @Test
    fun onboardingKitchen() = captureScreenshotMatrix("onboarding_kitchen") {
        OnboardingPages(
            state = ScreenshotFixtures.onboardingKitchen,
            onAction = {},
            initialPage = 3,
        )
    }

    // -- Tarif sahiplenme (issue #202) -------------------------------------

    @Test
    fun saveRecipeSheet() = captureScreenshotMatrix("save_recipe_sheet") {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            SaveRecipeSheetContent(
                title = ScreenshotFixtures.SAVE_SHEET_TITLE,
                note = ScreenshotFixtures.SAVE_SHEET_NOTE,
                onTitleChange = {},
                onNoteChange = {},
                onConfirm = {},
                onSkip = {},
            )
        }
    }

    @Test
    fun savedListPersonalized() = captureScreenshotMatrix("saved_list_personalized") {
        SavedRecipesContent(
            state = SavedRecipesUiState(
                isLoading = false,
                savedCount = ScreenshotFixtures.personalizedSavedRecipes.size,
            ),
            recipes = pagingItemsOf(ScreenshotFixtures.personalizedSavedRecipes),
            onAction = {},
            onOpenRecipe = {},
            onOpenHistoryRecipe = {},
        )
    }

    // -- Kota sınırı ve yükseltme (issue #204) -----------------------------

    @Test
    fun quotaLimitReady() = captureScreenshotMatrix("quota_limit_ready") {
        QuotaLimitContent(
            state = ScreenshotFixtures.quotaLimitReady,
            onAction = {},
            onNavigateBack = {},
        )
    }

    /**
     * Hazır hâlin tüm gövdesi (politika ve giriş notu dahil) tek karede:
     * `%200` yazı ölçeğinde katlama altında kalan metinleri kapıya alır.
     */
    @Test
    fun quotaLimitReadyFull() = captureFullHeightScreenshot("quota_limit_ready") {
        QuotaLimitContent(
            state = ScreenshotFixtures.quotaLimitReady,
            onAction = {},
            onNavigateBack = {},
        )
    }

    @Test
    fun quotaLimitUnavailable() = captureScreenshotMatrix("quota_limit_unavailable") {
        QuotaLimitContent(
            state = ScreenshotFixtures.quotaLimitUnavailable,
            onAction = {},
            onNavigateBack = {},
        )
    }

    // -- Kamera ve izin gerekçesi (issue #239) -------------------------------

    @Test
    fun cameraPermissionRationale() = captureScreenshotMatrix("camera_permission_rationale") {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            CameraPermissionRationaleContent(
                onGrantClick = {},
                onDismissClick = {},
            )
        }
    }

    /**
     * Robolectric JVM ortamında CameraX (`ProcessCameraProvider` / `PreviewView`)
     * çalışmadığı için canlı önizleme (`GRANTED`) durumu yakalanmaz; önizleme
     * dışı izin reddi durumu üç kapı paritesi için çizilir.
     */
    @Test
    fun cameraPermissionDenied() = captureScreenshotMatrix("camera_permission_denied") {
        CameraContent(
            state = ScreenshotFixtures.cameraPermissionDenied,
            onNavigateBack = {},
            onRequestPermission = {},
            onDismissRationale = {},
            onOpenSettings = {},
            onImageCaptureReady = {},
            onBindError = {},
            onCaptureClick = {},
        )
    }

    // -- AI içerik bildirimi (issue #235) ------------------------------------

    @Test
    fun reportRecipeSheet() = captureScreenshotMatrix("report_recipe_sheet") {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            ReportRecipeSheetContent(
                state = ScreenshotFixtures.reportRecipeSheetState,
                onSelectReason = {},
                onCommentChange = {},
                onSubmit = {},
                onDismiss = {},
                onHideRecipe = {},
            )
        }
    }

    // -- Zorunlu güncelleme ekranı (issue #237) ------------------------------

    @Test
    fun updateRequired() = captureScreenshotMatrix("update_required") {
        UpdateRequiredContent(
            state = UpdateRequiredUiState(),
            onAction = {},
        )
    }
}

