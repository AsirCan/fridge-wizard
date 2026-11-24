package com.fridgewizard.app.adaptive

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.presentation.account.AccountContent
import com.fridgewizard.app.presentation.account.AccountSignInError
import com.fridgewizard.app.presentation.account.AccountUiState
import com.fridgewizard.app.presentation.cooking.CookingModeContent
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewContent
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewUiState
import com.fridgewizard.app.presentation.aisles.AisleSettingsContent
import com.fridgewizard.app.presentation.aisles.AisleSettingsUiState
import com.fridgewizard.app.presentation.camera.CameraContent
import com.fridgewizard.app.presentation.camera.CameraPermissionRationaleContent
import com.fridgewizard.app.presentation.common.KitchenDefaultsOptions
import com.fridgewizard.app.presentation.common.SaveRecipeSheetContent
import com.fridgewizard.app.presentation.common.kitchenDefaultMaxTimeTagSuffix
import com.fridgewizard.app.presentation.ingredients.IngredientInputError
import com.fridgewizard.app.presentation.ingredients.IngredientsContent
import com.fridgewizard.app.presentation.ingredients.IngredientsUiState
import com.fridgewizard.app.presentation.onboarding.OnboardingPages
import com.fridgewizard.app.presentation.onboarding.PantryStaple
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
import com.fridgewizard.app.presentation.settings.SettingsContent
import com.fridgewizard.app.presentation.settings.SettingsUiState
import com.fridgewizard.app.presentation.shopping.ShoppingListContent
import com.fridgewizard.app.presentation.shopping.ShoppingListUiState
import com.fridgewizard.app.presentation.update.UpdateRequiredContent
import com.fridgewizard.app.presentation.update.UpdateRequiredUiState
import com.fridgewizard.app.presentation.upgrade.QuotaLimitContent
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.screenshot.pagingItemsOf
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Adaptif düzen kapısı — ekran başına denetim (issue #26, ADR-0015).
 *
 * Kapsanan ekranlar görsel kapı (`ScreenScreenshotTest`) ve erişilebilirlik
 * kapısıyla (`ScreenA11yTest`) **aynı** listedir ve aynı fikstürleri kullanır.
 * Üç kapının ekran listesi ayrışırsa biri diğerinin görmediği bir durumu
 * denetler hâle gelir ve hangisinin eksik olduğu belli olmaz.
 *
 * `@Config` yalnız dili ve SDK'yı sabitler; **ölçüler profil başına**
 * [AdaptiveMatrix] tarafından değiştirilir.
 *
 * `@GraphicsMode(NATIVE)` bu kapının da şartıdır. Kuralların tamamı genişlik
 * ölçer; varsayılan LEGACY modda Robolectric metni gerçekten dizmez ve her
 * glif sıfıra yakın ölçülür. O modda "hiçbir şey kırpılmadı" sonucu düzenin
 * sağlamlığını değil, metnin genişliğinin olmadığını gösterirdi. Kusur
 * erişilebilirlik kapısında bulundu (issue #15, 2 Eylül 2026); aynı körlük
 * burada da vardı. Mod açıldığında kapı yeşil kaldı — yani gerçek ölçülerle de
 * bir taşma yok, ama artık yeşil bir şey söylüyor.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdaptiveLayoutTest {

    // ── Malzemeler ──────────────────────────────────────────────────────────

    @Test
    fun ingredientsEmpty() = auditAdaptive(
        requiredTags = INGREDIENT_ACTIONS,
    ) {
        IngredientsContent(
            state = IngredientsUiState(),
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }.assertNoViolations("Malzemeler — boş")

    @Test
    fun ingredientsPantrySuggestions() = auditAdaptive(
        requiredTags = INGREDIENT_ACTIONS +
            listOf("ingredients_empty_pantry_prompt", "pantry_suggestions_row") +
            ScreenshotFixtures.pantrySuggestionItems.indices.map { "pantry_suggestion_chip_$it" },
    ) {
        IngredientsContent(
            state = ScreenshotFixtures.ingredientsPantrySuggestions,
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }.assertNoViolations("Malzemeler — kiler önerileri")

    @Test
    fun ingredientsFilled() = auditAdaptive(
        requiredTags = INGREDIENT_ACTIONS,
    ) {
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
    }.assertNoViolations("Malzemeler — dolu")

    @Test
    fun ingredientsInputError() = auditAdaptive(
        requiredTags = INGREDIENT_ACTIONS + "input_error_text",
    ) {
        IngredientsContent(
            state = IngredientsUiState(
                draftName = "  ",
                inputError = IngredientInputError.NAME_REQUIRED,
            ),
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }.assertNoViolations("Malzemeler — giriş hatası")

    @Test
    fun ingredientsReadinessMidway() = auditAdaptive(
        requiredTags = INGREDIENT_ACTIONS + READINESS_CARD_TAGS,
    ) {
        IngredientsContent(
            state = ScreenshotFixtures.ingredientsReadinessMidway,
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }.assertNoViolations("Malzemeler — hazırlık kartı (3/8)")

    @Test
    fun ingredientsReadinessFinalStretch() = auditAdaptive(
        requiredTags = INGREDIENT_ACTIONS + READINESS_CARD_TAGS,
    ) {
        IngredientsContent(
            state = ScreenshotFixtures.ingredientsReadinessFinalStretch,
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }.assertNoViolations("Malzemeler — hazırlık kartı (son düzlük 6/8)")

    @Test
    fun ingredientsQuotaIndicator() = auditAdaptive(
        requiredTags = INGREDIENT_ACTIONS + listOf(
            "quota_indicator",
            "quota_indicator_see_options",
        ),
    ) {
        IngredientsContent(
            state = ScreenshotFixtures.ingredientsQuotaIndicator,
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }.assertNoViolations("Malzemeler — kota göstergesi (30/30)")

    // ── Tarif ───────────────────────────────────────────────────────────────

    @Test
    fun recipeReady() = auditAdaptive(
        requiredTags = listOf(
            "back_button",
            "share_button",
            "save_button",
            "add_to_shopping_button",
            "start_cooking_button",
        ),
        topLevel = false,
    ) {
        RecipesContent(
            state = RecipesUiState(recipe = ScreenshotFixtures.recipe),
            onAction = {},
            onNavigateBack = {},
            onStartCooking = { _, _ -> },
        )
    }.assertNoViolations("Tarif — hazır")

    @Test
    fun recipeSaved() = auditAdaptive(
        requiredTags = listOf("back_button", "save_button", "start_cooking_button"),
        topLevel = false,
    ) {
        RecipesContent(
            state = RecipesUiState(recipe = ScreenshotFixtures.recipe, isSaved = true),
            onAction = {},
            onNavigateBack = {},
            onStartCooking = { _, _ -> },
        )
    }.assertNoViolations("Tarif — kaydedilmiş")

    @Test
    fun recipeLoadingStages() = auditAdaptive(
        requiredTags = listOf("recipe_loading_stages", "recipe_loading_cancel"),
        topLevel = false,
    ) {
        // Gerçek ekranla aynı kapsayıcı (Scaffold + boşluklar); iskelet eşiği
        // atlanır ki bekleme gövdesi ilk karede çizilsin.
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
    }.assertNoViolations("Tarif — aşamalı bekleme")

    @Test
    fun recipeLoadingTakingLong() = auditAdaptive(
        requiredTags = listOf("recipe_loading_stages", "recipe_loading_long_note", "recipe_loading_cancel"),
        topLevel = false,
    ) {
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
    }.assertNoViolations("Tarif — uzayan bekleme")

    @Test
    fun recipeError() = auditAdaptive(
        requiredTags = listOf("back_button", "error_text", "retry_button", "recipes_error_saved_cta"),
        topLevel = false,
    ) {
        RecipesContent(
            state = RecipesUiState(error = AppError.Network),
            onAction = {},
            onNavigateBack = {},
            onStartCooking = { _, _ -> },
        )
    }.assertNoViolations("Tarif — hata")

    // ── Kayıtlı ─────────────────────────────────────────────────────────────

    @Test
    fun savedList() = auditAdaptive(
        requiredTags = SAVED_SECTIONS + listOf("saved_search_field", "saved_favorites_filter"),
    ) {
        SavedRecipesContent(
            state = SavedRecipesUiState(isLoading = false, savedCount = 2),
            recipes = pagingItemsOf(ScreenshotFixtures.savedRecipes),
            onAction = {},
            onOpenRecipe = {},
            onOpenHistoryRecipe = {},
        )
    }.assertNoViolations("Kayıtlı — liste")

    @Test
    fun savedEmpty() = auditAdaptive(
        requiredTags = SAVED_SECTIONS + listOf("saved_empty", "saved_empty_cta"),
    ) {
        SavedRecipesContent(
            state = SavedRecipesUiState(isLoading = false, savedCount = 0),
            recipes = pagingItemsOf(emptyList()),
            onAction = {},
            onOpenRecipe = {},
            onOpenHistoryRecipe = {},
        )
    }.assertNoViolations("Kayıtlı — boş")

    @Test
    fun savedHistory() = auditAdaptive(
        requiredTags = SAVED_SECTIONS + "history_clear_button",
    ) {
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
    }.assertNoViolations("Kayıtlı — geçmiş")

    // ── Alışveriş ───────────────────────────────────────────────────────────

    @Test
    fun shoppingList() = auditAdaptive(
        requiredTags = listOf("clear_checked_button", "shopping_add_item_button"),
    ) {
        ShoppingListContent(
            state = ShoppingListUiState(isLoading = false, items = ScreenshotFixtures.shoppingItems),
            onAction = {},
        )
    }.assertNoViolations("Alışveriş — liste")

    @Test
    fun shoppingEmpty() = auditAdaptive(
        requiredTags = listOf("shopping_add_item_button", "shopping_empty", "shopping_empty_cta"),
    ) {
        ShoppingListContent(
            state = ShoppingListUiState(isLoading = false, items = emptyList()),
            onAction = {},
        )
    }.assertNoViolations("Alışveriş — boş")

    // ── Kiler ───────────────────────────────────────────────────────────────

    @Test
    fun pantryList() = auditAdaptive(
        requiredTags = listOf("back_button"),
        topLevel = false,
    ) {
        PantryContent(
            state = PantryUiState(isLoading = false, items = ScreenshotFixtures.pantryItems),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Kiler — liste")

    @Test
    fun pantrySeedNotice() = auditAdaptive(
        requiredTags = listOf(
            "back_button",
            "pantry_seed_notice",
            "pantry_seed_notice_dismiss",
        ),
        topLevel = false,
    ) {
        PantryContent(
            state = ScreenshotFixtures.pantrySeedNotice,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Kiler — başlangıç bilgi kartı")

    // ── Tanıma ──────────────────────────────────────────────────────────────

    /**
     * Üç kapı da artık aynı fikstürü çiziyor: `ScreenshotFixtures.recognitionState`
     * (issue #28). Bu kapı kendi durumunu ayrı kurduğu sürece "Seçilenleri ekle"
     * yalnız burada denetleniyordu; ayrışma giderildi.
     */
    @Test
    fun recognitionCandidates() = auditAdaptive(
        requiredTags = listOf("back_button", "take_photo_button", "pick_photo_button", "confirm_selection_button"),
        topLevel = false,
    ) {
        RecognitionContent(
            state = ScreenshotFixtures.recognitionState,
            onAction = {},
            onNavigateBack = {},
            onPickPhoto = {},
        )
    }.assertNoViolations("Tanıma — adaylar")

    // ── Ayarlar ─────────────────────────────────────────────────────────────

    @Test
    fun settings() = auditAdaptive(
        requiredTags = listOf(
            "allergen_input",
            "allergen_add_button",
            "kitchen_defaults_header",
            "kitchen_defaults_servings_2",
            "kitchen_defaults_time_30",
            "show_onboarding_button",
            "privacy_policy_button",
            "delete_all_data_button",
        ),
    ) {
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
    }.assertNoViolations("Ayarlar")

    // ── Reyon yönetimi (issue #154) ─────────────────────────────────────────

    @Test
    fun aisleSettings() = auditAdaptive(
        requiredTags = listOf("aisle_settings_back_button", "add_aisle_button"),
    ) {
        AisleSettingsContent(
            state = AisleSettingsUiState(isLoading = false, aisles = ScreenshotFixtures.aisles),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Reyon yönetimi")

    // ── Hesap (issue #103) ──────────────────────────────────────────────────

    @Test
    fun accountSignedOut() = auditAdaptive(
        requiredTags = listOf("back_button", "google_sign_in_button"),
        topLevel = false,
    ) {
        AccountContent(
            state = AccountUiState(isLoading = false),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Hesap — giriş yapılmamış")

    @Test
    fun accountSignedIn() = auditAdaptive(
        requiredTags = listOf("back_button", "sign_out_button", "account_email_text", "delete_account_button"),
        topLevel = false,
    ) {
        AccountContent(
            state = AccountUiState(isLoading = false, signedInEmail = "ornek@gmail.com"),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Hesap — giriş yapılmış")

    @Test
    fun accountSignInError() = auditAdaptive(
        requiredTags = listOf("back_button", "google_sign_in_button", "account_error_text"),
        topLevel = false,
    ) {
        AccountContent(
            state = AccountUiState(
                isLoading = false,
                signInError = AccountSignInError.NO_ACCOUNT,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Hesap — giriş hatası")

    // ── Pişirme modu (issue #149) ───────────────────────────────────────────

    @Test
    fun cookingModeStep() = auditAdaptive(
        requiredTags = COOKING_NAVIGATION + listOf("cooking_next_button", "cooking_step_text"),
        topLevel = false,
    ) {
        CookingModeContent(
            state = ScreenshotFixtures.cookingStep,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Pişirme — adım")

    @Test
    fun cookingModeTimerIdle() = auditAdaptive(
        requiredTags = COOKING_NAVIGATION + listOf("cooking_finish_button", "cooking_timer_start"),
        topLevel = false,
    ) {
        CookingModeContent(
            state = ScreenshotFixtures.cookingTimerIdle,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Pişirme — sayaç kurulmamış")

    @Test
    fun cookingModeTimerRunning() = auditAdaptive(
        requiredTags = COOKING_NAVIGATION + listOf(
            "cooking_finish_button",
            "cooking_timer_pause",
            "cooking_timer_dismiss",
            "cooking_timer_remaining",
        ),
        topLevel = false,
    ) {
        CookingModeContent(
            state = ScreenshotFixtures.cookingTimerRunning,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Pişirme — sayaç çalışıyor")

    /**
     * Tamamlanma paneli (issue #202). Adım gezinme çubuğu çizilmediği için
     * [COOKING_NAVIGATION] yerine panelin kendi çekirdeği isteniyor: çıkış,
     * panel ve tek eylem. Dar pencerede de bu üçü ayakta kalmalı.
     */
    @Test
    fun cookingModeCompleted() = auditAdaptive(
        requiredTags = listOf(
            "back_button",
            "cooking_completed_panel",
            "cooking_completed_close",
        ),
        topLevel = false,
    ) {
        CookingModeContent(
            state = ScreenshotFixtures.cookingCompleted,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Pişirme — tamamlandı paneli")


    // -- Bağlantıdan içe aktarma (issue #150) -------------------------------

    @Test
    fun importPreviewEmpty() = auditAdaptive(
        requiredTags = IMPORT_ENTRY,
        topLevel = false,
    ) {
        ImportPreviewContent(
            state = ImportPreviewUiState(),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("İçe aktarma — boş")

    /**
     * Dolu hâlde denetlenen şey satırın **iki parçası**: düzenlenebilir metin
     * alanı ve altındaki özet. Dar pencerede özet kesilirse kullanıcı, neyin
     * anlaşıldığını göremeden kaydeder — ekranın varlık sebebi kaybolur.
     */
    @Test
    fun importPreviewLoaded() = auditAdaptive(
        requiredTags = IMPORT_ENTRY + listOf(
            "import_title",
            "import_source_url",
            "import_review_hint",
            "import_line_field_0",
            "import_line_toggle_0",
            "import_line_summary_0",
            "import_save_button",
        ),
        topLevel = false,
    ) {
        ImportPreviewContent(
            state = ScreenshotFixtures.importPreview,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("İçe aktarma — önizleme")

    @Test
    fun importPreviewError() = auditAdaptive(
        requiredTags = IMPORT_ENTRY + "import_error",
        topLevel = false,
    ) {
        ImportPreviewContent(
            state = ImportPreviewUiState(
                url = "https://ornek-yemek-tarifleri.com/blog/mutfak-notlari",
                error = AppError.NoRecipeAtLink,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("İçe aktarma — hata")

    // ── Tanıtım (issue #199) ────────────────────────────────────────────────

    @Test
    fun onboardingKitchen() = auditAdaptive(
        requiredTags = listOf(
            "onboarding_skip_button",
            "onboarding_page_3",
            "onboarding_continue_defaults_button",
            "onboarding_choose_myself_button",
            "onboarding_back_button",
        ) + KitchenDefaultsOptions.SERVINGS.map { "onboarding_servings_$it" } +
            PantryStaple.entries.map { "onboarding_staple_${it.name.lowercase(Locale.ROOT)}" } +
            KitchenDefaultsOptions.MAX_TIME_MINUTES.map {
                "onboarding_time_${kitchenDefaultMaxTimeTagSuffix(it)}"
            },
        topLevel = false,
    ) {
        OnboardingPages(
            state = ScreenshotFixtures.onboardingKitchen,
            onAction = {},
            initialPage = 3,
        )
    }.assertNoViolations("Tanıtım — mutfak varsayılanları")

    // ── Tarif sahiplenme (issue #202) ───────────────────────────────────────

    @Test
    fun saveRecipeSheet() = auditAdaptive(
        requiredTags = listOf(
            "save_sheet",
            "save_sheet_title_field",
            "save_sheet_note_field",
            "save_sheet_confirm",
            "save_sheet_skip",
        ),
        topLevel = false,
    ) {
        SaveRecipeSheetContent(
            title = ScreenshotFixtures.SAVE_SHEET_TITLE,
            note = ScreenshotFixtures.SAVE_SHEET_NOTE,
            onTitleChange = {},
            onNoteChange = {},
            onConfirm = {},
            onSkip = {},
        )
    }.assertNoViolations("Tarif kaydetme sayfası")

    @Test
    fun savedListPersonalized() = auditAdaptive(
        requiredTags = SAVED_SECTIONS + listOf("saved_search_field", "saved_favorites_filter"),
    ) {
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
    }.assertNoViolations("Kayıtlı — sahiplenilmiş rozetli liste")

    // ── Kota sınırı ve yükseltme (issue #204) ───────────────────────────────

    @Test
    fun quotaLimitReady() = auditAdaptive(
        requiredTags = listOf(
            "quota_limit_close",
            "quota_limit_title",
            "quota_limit_anchor_description",
            "quota_limit_yearly_card",
            "quota_limit_monthly_card",
            "quota_limit_subscribe",
            "quota_limit_wait",
            "quota_limit_play_policy_note",
        ),
        topLevel = false,
    ) {
        QuotaLimitContent(
            state = ScreenshotFixtures.quotaLimitReady,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Kota sınırı — hazır")

    @Test
    fun quotaLimitUnavailable() = auditAdaptive(
        requiredTags = listOf(
            "quota_limit_close",
            "quota_limit_title",
            "quota_limit_anchor_description",
            "quota_limit_unavailable_reason",
            "quota_limit_retry",
            "quota_limit_wait",
        ),
        topLevel = false,
    ) {
        QuotaLimitContent(
            state = ScreenshotFixtures.quotaLimitUnavailable,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Kota sınırı — çevrimdışı")

    // -- Kamera ve izin gerekçesi (issue #239) -------------------------------

    @Test
    fun cameraPermissionRationale() = auditAdaptive(
        requiredTags = listOf(
            "camera_rationale_deny_button",
            "camera_rationale_grant_button",
        ),
        topLevel = false,
    ) {
        CameraPermissionRationaleContent(
            onGrantClick = {},
            onDismissClick = {},
        )
    }.assertNoViolations("Kamera — izin gerekçesi")

    /**
     * Robolectric JVM ortamında CameraX (`ProcessCameraProvider` / `PreviewView`)
     * çalışmadığı için canlı önizleme (`GRANTED`) durumu kapıya konmaz; önizleme
     * dışı izin reddi durumu denetlenir.
     */
    @Test
    fun cameraPermissionDenied() = auditAdaptive(
        requiredTags = listOf(
            "back_button",
            "open_settings_button",
        ),
        topLevel = false,
    ) {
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
    }.assertNoViolations("Kamera — kalıcı izin reddi")

    // -- AI içerik bildirimi (issue #235) ------------------------------------

    @Test
    fun reportRecipeSheet() = auditAdaptive(
        requiredTags = listOf(
            "report_sheet",
            "report_sheet_title",
            "report_reason_group",
            "report_reason_harmful",
            "report_reason_wrong_allergen",
            "report_reason_inappropriate",
            "report_reason_incorrect",
            "report_reason_other",
            "report_comment_field",
            "report_comment_counter",
            "report_submit_button",
            "report_cancel_button",
        ),
        topLevel = false,
    ) {
        ReportRecipeSheetContent(
            state = ScreenshotFixtures.reportRecipeSheetState,
            onSelectReason = {},
            onCommentChange = {},
            onSubmit = {},
            onDismiss = {},
            onHideRecipe = {},
        )
    }.assertNoViolations("AI içerik bildirimi sayfası")

    // -- Zorunlu güncelleme ekranı (issue #237) ------------------------------

    @Test
    fun updateRequired() = auditAdaptive(
        requiredTags = listOf(
            "update_required_title",
            "update_required_description",
            "update_required_offline_note",
            "update_required_update_button",
            "update_required_saved_button",
            "update_required_retry_button",
        ),
        topLevel = true,
    ) {
        UpdateRequiredContent(
            state = UpdateRequiredUiState(),
            onAction = {},
        )
    }.assertNoViolations("Zorunlu güncelleme ekranı")
}

/** Malzeme girişinin her pencerede ayakta kalması gereken çekirdeği. */
private val INGREDIENT_ACTIONS = listOf(
    "ingredient_name_input",
    "ingredient_quantity_input",
    "ingredient_unit_input",
    "add_ingredient_button",
    "scan_button",
    "servings_decrease_button",
    "servings_increase_button",
    "max_time_input",
    "continue_button",
    "pantry_entry_card",
)

private val READINESS_CARD_TAGS = listOf(
    "kitchen_readiness_card",
    "kitchen_readiness_primary_button",
    "kitchen_readiness_dismiss_button",
)

private val SAVED_SECTIONS = listOf("saved_section_saved", "saved_section_history")

/**
 * Pişirme modunun her pencerede ayakta kalması gereken çekirdeği: kullanıcı
 * ekrandan çıkabilmeli, kaçıncı adımda olduğunu görebilmeli ve geri
 * dönebilmeli (issue #149).
 */
private val COOKING_NAVIGATION = listOf(
    "back_button",
    "cooking_step_counter",
    "cooking_previous_button",
)

/**
 * İçe aktarma ekranının her pencerede ayakta kalması gereken çekirdeği:
 * kullanıcı çıkabilmeli, adres yazabilmeli ve getirebilmeli (issue #150).
 */
private val IMPORT_ENTRY = listOf(
    "back_button",
    "import_url_field",
    "import_button",
)
