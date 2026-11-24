package com.fridgewizard.app.accessibility

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.domain.model.BillingPeriod
import com.fridgewizard.app.presentation.account.AccountContent
import com.fridgewizard.app.presentation.account.AccountSignInError
import com.fridgewizard.app.presentation.account.AccountUiState
import com.fridgewizard.app.presentation.aisles.AisleSettingsContent
import com.fridgewizard.app.presentation.aisles.AisleSettingsUiState
import com.fridgewizard.app.presentation.camera.CameraContent
import com.fridgewizard.app.presentation.camera.CameraPermissionRationaleContent
import com.fridgewizard.app.presentation.common.KitchenDefaultsOptions
import com.fridgewizard.app.presentation.common.SaveRecipeSheetContent
import com.fridgewizard.app.presentation.common.kitchenDefaultMaxTimeTagSuffix
import com.fridgewizard.app.presentation.cooking.CookingModeContent
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewContent
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewUiState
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
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.shared.contract.ReportReason
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Erişilebilirlik kapısı — ekran başına denetim (issue #15, ADR-0013).
 *
 * Kapsanan ekranlar görsel kapıyla (`ScreenScreenshotTest`) **aynı** listedir ve
 * aynı fikstürleri kullanır: iki kapı ayrışırsa biri diğerinin görmediği bir
 * durumu denetler hâle gelir ve hangisinin eksik olduğu belli olmaz.
 *
 * Fikstür metinleri bilinçli olarak uzun ve Türkçe: kısa "test" dizeleriyle
 * %200 yazı ölçeğinde hiçbir hedef sıkışmazdı.
 *
 * `qualifiers`: gerçek bir telefon yüzeyi (411×891dp, xhdpi) — görsel kapıyla
 * aynı cihaz. `sdk = [34]` Robolectric'in çizim yaptığı sürümü sabitler.
 *
 * `@GraphicsMode(NATIVE)` **kapının doğru ölçtüğünün şartıdır.** Varsayılan
 * LEGACY modda Robolectric metni gerçekten dizmez: her glif sıfıra yakın
 * genişlikte ölçülür ve "Domates" 411dp'lik bir telefonda 4dp yer kaplar.
 * Kapı bu modda 14 ekranı yeşil geçiyordu, çünkü ölçtüğü genişlikler
 * uydurmaydı — %200 yazı ölçeğinde hiçbir şey sıkışmıyordu, zira metnin
 * genişliği yoktu. Görsel kapı (`ScreenScreenshotTest`) baştan beri NATIVE
 * modda koşuyor; ikisi aynı ekranı aynı fikstürle çizdiği hâlde farklı bir
 * metin motoru kullanıyordu ve fark tam olarak burada, %200 ölçekte açığa
 * çıktı (issue #15, 2 Eylül 2026 bulguları).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenA11yTest {

    // ── Malzemeler ──────────────────────────────────────────────────────────

    @Test
    fun ingredientsEmpty() = auditScreen {
        IngredientsContent(
            state = IngredientsUiState(),
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }.assertNoViolations("Malzemeler — boş")

    @Test
    fun ingredientsPantrySuggestions() = auditScreen {
        IngredientsContent(
            state = ScreenshotFixtures.ingredientsPantrySuggestions,
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }.assertNoViolations("Malzemeler — kiler önerileri")

    @Test
    fun ingredientsFilled() = auditScreen {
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
    fun ingredientsInputError() = auditScreen {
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
    fun ingredientsReadinessMidway() = auditScreen {
        IngredientsContent(
            state = ScreenshotFixtures.ingredientsReadinessMidway,
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }.assertNoViolations("Malzemeler — hazırlık kartı (3/8)")

    @Test
    fun ingredientsReadinessFinalStretch() = auditScreen {
        IngredientsContent(
            state = ScreenshotFixtures.ingredientsReadinessFinalStretch,
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }.assertNoViolations("Malzemeler — hazırlık kartı (son düzlük 6/8)")

    @Test
    fun ingredientsQuotaIndicator() = auditScreen {
        IngredientsContent(
            state = ScreenshotFixtures.ingredientsQuotaIndicator,
            onAction = {},
            onNavigateToRecognition = {},
            onNavigateToPantry = {},
        )
    }.assertNoViolations("Malzemeler — kota göstergesi (30/30)")

    // ── Tarif ───────────────────────────────────────────────────────────────

    @Test
    fun recipeReady() = auditScreen {
        RecipesContent(
            state = RecipesUiState(recipe = ScreenshotFixtures.recipe),
            onAction = {},
            onNavigateBack = {},
            onStartCooking = { _, _ -> },
        )
    }.assertNoViolations("Tarif — hazır")

    @Test
    fun recipeSaved() = auditScreen {
        RecipesContent(
            state = RecipesUiState(recipe = ScreenshotFixtures.recipe, isSaved = true),
            onAction = {},
            onNavigateBack = {},
            onStartCooking = { _, _ -> },
        )
    }.assertNoViolations("Tarif — kaydedilmiş")

    @Test
    fun recipeLoadingStages() = auditScreen {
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
    fun recipeLoadingTakingLong() = auditScreen {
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
    fun recipeError() = auditScreen {
        RecipesContent(
            state = RecipesUiState(error = AppError.Network),
            onAction = {},
            onNavigateBack = {},
            onStartCooking = { _, _ -> },
        )
    }.assertNoViolations("Tarif — hata")

    // ── Kayıtlı ─────────────────────────────────────────────────────────────

    @Test
    fun savedList() = auditScreen {
        SavedRecipesContent(
            state = SavedRecipesUiState(isLoading = false, savedCount = 2),
            recipes = pagingItemsOf(ScreenshotFixtures.savedRecipes),
            onAction = {},
            onOpenRecipe = {},
            onOpenHistoryRecipe = {},
        )
    }.assertNoViolations("Kayıtlı — liste")

    @Test
    fun savedEmpty() = auditScreen {
        SavedRecipesContent(
            state = SavedRecipesUiState(isLoading = false, savedCount = 0),
            recipes = pagingItemsOf(emptyList()),
            onAction = {},
            onOpenRecipe = {},
            onOpenHistoryRecipe = {},
        )
    }.assertNoViolations("Kayıtlı — boş")

    @Test
    fun savedHistory() = auditScreen {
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
    fun shoppingList() = auditScreen {
        ShoppingListContent(
            state = ShoppingListUiState(isLoading = false, items = ScreenshotFixtures.shoppingItems),
            onAction = {},
        )
    }.assertNoViolations("Alışveriş — liste")

    @Test
    fun shoppingEmpty() = auditScreen {
        ShoppingListContent(
            state = ShoppingListUiState(isLoading = false, items = emptyList()),
            onAction = {},
        )
    }.assertNoViolations("Alışveriş — boş")

    // ── Kiler ───────────────────────────────────────────────────────────────

    @Test
    fun pantryList() = auditScreen {
        PantryContent(
            state = PantryUiState(isLoading = false, items = ScreenshotFixtures.pantryItems),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Kiler — liste")

    @Test
    fun pantrySeedNotice() = auditScreen {
        PantryContent(
            state = ScreenshotFixtures.pantrySeedNotice,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Kiler — başlangıç bilgi kartı")

    // ── Tanıma ──────────────────────────────────────────────────────────────

    @Test
    fun recognitionCandidates() = auditScreen {
        RecognitionContent(
            state = ScreenshotFixtures.recognitionState,
            onAction = {},
            onNavigateBack = {},
            onPickPhoto = {},
        )
    }.assertNoViolations("Tanıma — adaylar")

    // ── Ayarlar ─────────────────────────────────────────────────────────────

    @Test
    fun settings() {
        val state = SettingsUiState(
            dietTags = setOf("vegetarian", "gluten_free"),
            allergens = listOf("fındık"),
            // Adres yapılandırılmış hâl: bağlantı satırı kapılara girsin (issue #9).
            privacyPolicyUrl = "https://buzdolabisihirbazi.example/gizlilik",
        )
        auditScreen {
            SettingsContent(
                state = state,
                onAction = {},
                onNavigateToOnboarding = {},
                onNavigateToOssLicenses = {},
                onOpenPrivacyPolicy = {},
                onNavigateToAisleSettings = {},
                onNavigateToAccount = {},
            )
        }.assertNoViolations("Ayarlar")

        assertSelectionSemantics(
            expectedSelections = KitchenDefaultsOptions.SERVINGS.map { servings ->
                "kitchen_defaults_servings_$servings" to (state.defaultServings == servings)
            } + KitchenDefaultsOptions.MAX_TIME_MINUTES.map { minutes ->
                "kitchen_defaults_time_${kitchenDefaultMaxTimeTagSuffix(minutes)}" to
                    (state.defaultMaxTimeMinutes == minutes)
            },
        ) {
            SettingsContent(
                state = state,
                onAction = {},
                onNavigateToOnboarding = {},
                onNavigateToOssLicenses = {},
                onOpenPrivacyPolicy = {},
                onNavigateToAisleSettings = {},
                onNavigateToAccount = {},
            )
        }
    }

    // -- Reyon yönetimi (issue #154) ---------------------------------------

    @Test
    fun aisleSettings() = auditScreen {
        AisleSettingsContent(
            state = AisleSettingsUiState(isLoading = false, aisles = ScreenshotFixtures.aisles),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Reyon yönetimi")

    // -- Hesap (issue #103) ------------------------------------------------

    @Test
    fun accountSignedOut() = auditScreen {
        AccountContent(
            state = AccountUiState(isLoading = false),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Hesap -- giris yapilmamis")

    @Test
    fun accountSignedIn() = auditScreen {
        AccountContent(
            state = AccountUiState(isLoading = false, signedInEmail = "ornek@gmail.com"),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Hesap -- giris yapilmis")

    @Test
    fun accountSignInError() = auditScreen {
        AccountContent(
            state = AccountUiState(
                isLoading = false,
                signInError = AccountSignInError.NO_ACCOUNT,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Hesap -- giris hatasi")


    // -- Pişirme modu (issue #149) -----------------------------------------

    @Test
    fun cookingModeStep() = auditScreen {
        CookingModeContent(
            state = ScreenshotFixtures.cookingStep,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Pişirme — adım")

    @Test
    fun cookingModeTimerIdle() = auditScreen {
        CookingModeContent(
            state = ScreenshotFixtures.cookingTimerIdle,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Pişirme — sayaç kurulmamış")

    @Test
    fun cookingModeTimerRunning() = auditScreen {
        CookingModeContent(
            state = ScreenshotFixtures.cookingTimerRunning,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Pişirme — sayaç çalışıyor")


    @Test
    fun cookingModeCompleted() = auditScreen {
        CookingModeContent(
            state = ScreenshotFixtures.cookingCompleted,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Pişirme — tamamlandı paneli")


    // -- Bağlantıdan içe aktarma (issue #150) -------------------------------

    @Test
    fun importPreviewEmpty() = auditScreen {
        ImportPreviewContent(
            state = ImportPreviewUiState(),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("İçe aktarma — boş")

    /**
     * Dolu hâl denetimin asıl konusu: ekranın her satırında bir onay kutusu,
     * bir metin alanı ve bir özet var. Dokunma hedefi ve kontrast kusurları
     * ancak bu yoğunlukta ortaya çıkar.
     */
    @Test
    fun importPreviewLoaded() = auditScreen {
        ImportPreviewContent(
            state = ScreenshotFixtures.importPreview,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("İçe aktarma — önizleme")

    @Test
    fun importPreviewError() = auditScreen {
        ImportPreviewContent(
            state = ImportPreviewUiState(
                url = "https://ornek-yemek-tarifleri.com/blog/mutfak-notlari",
                error = AppError.NoRecipeAtLink,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("İçe aktarma — hata")

    // -- Tanıtım (issue #199) ----------------------------------------------

    @Test
    fun onboardingKitchen() {
        val state = ScreenshotFixtures.onboardingKitchen
        auditScreen {
            OnboardingPages(
                state = state,
                onAction = {},
                initialPage = 3,
            )
        }.assertNoViolations("Tanıtım — mutfak varsayılanları")

        // TalkBack seçili/seçisiz durumunu okuyabilsin diye çiplerin ve
        // segmentlerin SemanticsProperties.Selected taşıdığı doğrulanır.
        assertSelectionSemantics(
            expectedSelections = KitchenDefaultsOptions.SERVINGS.map { servings ->
                "onboarding_servings_$servings" to (state.servings == servings)
            } + PantryStaple.entries.map { staple ->
                "onboarding_staple_${staple.name.lowercase(Locale.ROOT)}" to
                    (staple in state.selectedStaples)
            } + KitchenDefaultsOptions.MAX_TIME_MINUTES.map { minutes ->
                "onboarding_time_${kitchenDefaultMaxTimeTagSuffix(minutes)}" to
                    (state.maxTimeMinutes == minutes)
            },
        ) {
            OnboardingPages(
                state = state,
                onAction = {},
                initialPage = 3,
            )
        }
    }

    // -- Tarif sahiplenme (issue #202) -------------------------------------

    @Test
    fun saveRecipeSheet() = auditScreen {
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
    fun savedListPersonalized() = auditScreen {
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

    // -- Kota sınırı ve yükseltme (issue #204) -----------------------------

    @Test
    fun quotaLimitReady() {
        val state = ScreenshotFixtures.quotaLimitReady
        auditScreen {
            QuotaLimitContent(
                state = state,
                onAction = {},
                onNavigateBack = {},
            )
        }.assertNoViolations("Kota sınırı — hazır")

        // TalkBack hangi planın seçili olduğunu okuyabilsin diye iki kartın
        // da her iki durumda Selected semantiği taşıdığı doğrulanır.
        assertSelectionSemantics(
            expectedSelections = listOf(
                "quota_limit_yearly_card" to (state.selectedPeriod == BillingPeriod.YEARLY),
                "quota_limit_monthly_card" to (state.selectedPeriod == BillingPeriod.MONTHLY),
            ),
        ) {
            QuotaLimitContent(
                state = state,
                onAction = {},
                onNavigateBack = {},
            )
        }

        assertSelectionSemantics(
            expectedSelections = listOf(
                "quota_limit_yearly_card" to false,
                "quota_limit_monthly_card" to true,
            ),
        ) {
            QuotaLimitContent(
                state = state.copy(selectedPeriod = BillingPeriod.MONTHLY),
                onAction = {},
                onNavigateBack = {},
            )
        }
    }

    @Test
    fun quotaLimitUnavailable() = auditScreen {
        QuotaLimitContent(
            state = ScreenshotFixtures.quotaLimitUnavailable,
            onAction = {},
            onNavigateBack = {},
        )
    }.assertNoViolations("Kota sınırı — çevrimdışı")

    // -- Kamera ve izin gerekçesi (issue #239) -------------------------------

    @Test
    fun cameraPermissionRationale() = auditScreen {
        CameraPermissionRationaleContent(
            onGrantClick = {},
            onDismissClick = {},
        )
    }.assertNoViolations("Kamera — izin gerekçesi")

    /**
     * Robolectric JVM ortamında CameraX (`ProcessCameraProvider` / `PreviewView`)
     * ve gerçek kamera donanımı çalışmadığı için canlı önizleme (`GRANTED`)
     * durumu burada test edilmez; önizleme yalnızca cihaz/emülatör testlerinde
     * doğrulanır.
     */
    @Test
    fun cameraPermissionDenied() = auditScreen {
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
    fun reportRecipeSheet() {
        val state = ScreenshotFixtures.reportRecipeSheetState
        auditScreen {
            ReportRecipeSheetContent(
                state = state,
                onSelectReason = {},
                onCommentChange = {},
                onSubmit = {},
                onDismiss = {},
                onHideRecipe = {},
            )
        }.assertNoViolations("AI içerik bildirimi sayfası")

        assertSelectionSemantics(
            expectedSelections = ReportReason.entries.map { reason ->
                "report_reason_${reason.name.lowercase(Locale.ROOT)}" to (state.selectedReason == reason)
            },
        ) {
            ReportRecipeSheetContent(
                state = state,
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
    fun updateRequired() = auditScreen {
        UpdateRequiredContent(
            state = UpdateRequiredUiState(),
            onAction = {},
        )
    }.assertNoViolations("Zorunlu güncelleme ekranı")

    @OptIn(ExperimentalTestApi::class)
    private fun assertSelectionSemantics(
        expectedSelections: List<Pair<String, Boolean>>,
        content: @Composable () -> Unit,
    ) {
        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        content()
                    }
                }
            }

            expectedSelections.forEach { (tag, expected) ->
                val node = onNodeWithTag(tag).fetchSemanticsNode()
                assertEquals(
                    "$tag düğmesi Selected semantiği taşımalı",
                    expected,
                    node.config.getOrNull(SemanticsProperties.Selected),
                )
            }
        }
    }
}
