package com.fridgewizard.app.screenshot

import androidx.compose.runtime.Composable
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.fridgewizard.app.core.model.ImportedIngredientParser
import com.fridgewizard.app.core.model.ImportedRecipe
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.core.model.KitchenReadiness
import com.fridgewizard.app.core.model.KitchenReadinessStep
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeHistoryEntry
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeStep
import com.fridgewizard.app.core.model.SavedRecipe
import com.fridgewizard.app.core.model.ShoppingAisle
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.domain.model.BillingPeriod
import com.fridgewizard.app.domain.model.RecipeQuota
import com.fridgewizard.app.domain.model.SubscriptionPlan
import com.fridgewizard.app.domain.model.UpgradeOffer
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.domain.usecase.CalculateUpgradeOfferUseCase
import com.fridgewizard.app.presentation.camera.CameraPermissionState
import com.fridgewizard.app.presentation.camera.CameraUiState
import com.fridgewizard.app.presentation.cooking.CookingModeUiState
import com.fridgewizard.app.presentation.cooking.CookingTimerState
import com.fridgewizard.app.presentation.importrecipe.EditableIngredientLine
import com.fridgewizard.app.presentation.importrecipe.ImportPreviewUiState
import com.fridgewizard.app.presentation.ingredients.IngredientsUiState
import com.fridgewizard.app.presentation.onboarding.OnboardingUiState
import com.fridgewizard.app.presentation.onboarding.PantryStaple
import com.fridgewizard.app.presentation.pantry.PantryUiState
import com.fridgewizard.app.presentation.recognition.RecognitionUiState
import com.fridgewizard.app.presentation.report.RecipeReportUiState
import com.fridgewizard.app.presentation.upgrade.CatalogUnavailableReason
import com.fridgewizard.app.presentation.upgrade.QuotaLimitUiState
import com.fridgewizard.shared.contract.ReportReason
import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlinx.coroutines.flow.flowOf

/**
 * Ekran görüntüsü verisi (issue #14).
 *
 * İki kural var:
 *
 * 1. **Sabit.** Hiçbir alan `System.currentTimeMillis()` gibi akan bir
 *    kaynaktan gelmez; aksi halde altın görüntüler her koşuda değişirdi.
 *    Zaman damgaları sabit bir ana çakılıdır.
 * 2. **Zorlayıcı.** Adlar bilinçli olarak uzun ve Türkçe karakterli seçildi:
 *    taşma ve kırpılma hataları ancak gerçekçi uzunluktaki metinle görünür.
 *    Kısa "test" dizeleriyle %200 yazı ölçeğinde hiçbir şey bozulmazdı.
 */
internal object ScreenshotFixtures {

    /** 1 Mart 2026 12:00 UTC — sabit; göreli tarihler bundan türer. */
    const val FIXED_NOW_MILLIS = 1_772_366_400_000L

    val ingredients = listOf(
        Ingredient(id = "ing-1", name = "Domates", quantity = 3.0, unit = MeasurementUnit.PIECE),
        Ingredient(id = "ing-2", name = "Kaşar peyniri", quantity = 200.0, unit = MeasurementUnit.GRAM),
        Ingredient(id = "ing-3", name = "Sızma zeytinyağı", quantity = 2.0, unit = MeasurementUnit.TABLESPOON),
    )

    val recognitionCandidates = listOf(
        Ingredient(
            id = "cand-1",
            name = "Domates",
            source = com.fridgewizard.app.core.model.IngredientSource.IMAGE,
            confidence = 0.94,
        ),
        Ingredient(
            id = "cand-2",
            name = "Kırmızı biber",
            source = com.fridgewizard.app.core.model.IngredientSource.IMAGE,
            confidence = 0.71,
        ),
        // Düşük güven rozetinin göründüğü hâl de matrise girsin.
        Ingredient(
            id = "cand-3",
            name = "Patlıcan",
            source = com.fridgewizard.app.core.model.IngredientSource.IMAGE,
            confidence = 0.28,
        ),
    )

    /**
     * Tanıma ekranının **üç kapının da** çizdiği hâli (issue #28).
     *
     * Kritik alan `hasResult`: bayrak `false` iken ekranın asıl eylemi
     * ("Seçilenleri ekle") hiç bestelenmez. Görsel ve erişilebilirlik kapıları
     * uzun süre bayraksız bir durum verdiği için düğme **hiçbir kapıda**
     * denetlenmiyordu; 11 Ağustos 2026'da adaptif kapı kendi fikstürünü
     * ayırınca ortaya çıktı. Durum burada tek kaynağa alındı ki üç kapı
     * ayrışmasın — ayrıştığı anda hangisinin neyi görmediği belirsizleşiyor
     * (CONTRIBUTING.md § kapılar).
     */
    val recognitionState = RecognitionUiState(
        candidates = recognitionCandidates,
        selectedIds = setOf("cand-1", "cand-2"),
        isCameraAvailable = true,
        hasResult = true,
    )

    val recipe: Recipe = Recipe(
        id = "rcp-screenshot",
        title = "Fırında sebzeli kaşarlı güveç",
        description = "Elinizdeki sebzelerle hazırlanan, tek kapta pişen doyurucu bir güveç.",
        language = RecipeLanguage.TURKISH,
        servings = 4,
        prepTimeMinutes = 15,
        cookTimeMinutes = 35,
        usedIngredients = listOf(
            RecipeIngredient(id = "ing-1", name = "Domates", quantity = 3.0, unit = MeasurementUnit.PIECE),
            RecipeIngredient(id = "ing-2", name = "Kaşar peyniri", quantity = 200.0, unit = MeasurementUnit.GRAM),
        ),
        missingIngredients = listOf(
            RecipeIngredient(id = "ing-9", name = "Kekik", quantity = 1.0, unit = MeasurementUnit.TEASPOON),
        ),
        steps = listOf(
            RecipeStep(order = 1, text = "Sebzeleri iri iri doğrayın ve güveç kabına alın."),
            RecipeStep(order = 2, text = "Zeytinyağı, tuz ve kekiği ekleyip harmanlayın."),
            RecipeStep(order = 3, text = "Önceden ısıtılmış 200 derece fırında 35 dakika pişirin."),
        ),
        difficulty = "easy",
        cuisine = "Türk mutfağı",
        dietTags = listOf("vegetarian"),
        allergenWarnings = listOf("Süt ürünü içerir"),
        safetyNotes = listOf("Fırından çıkarırken eldiven kullanın."),
    )

    val savedRecipes = listOf(
        SavedRecipe(recipe = recipe, isFavorite = true),
        SavedRecipe(recipe = recipe.copy(id = "rcp-2", title = "Mercimek çorbası"), isFavorite = false),
    )

    val history = listOf(
        RecipeHistoryEntry(recipe = recipe, generatedAtEpochMillis = FIXED_NOW_MILLIS - 3_600_000L),
        RecipeHistoryEntry(
            recipe = recipe.copy(id = "rcp-3", title = "Zeytinyağlı taze fasulye"),
            generatedAtEpochMillis = FIXED_NOW_MILLIS - 86_400_000L,
        ),
    )

    val shoppingItems = listOf(
        ShoppingListItem(
            id = "shp-1",
            name = "Kekik",
            quantity = 1.0,
            unit = MeasurementUnit.TEASPOON,
            sourceRecipeTitle = "Fırında sebzeli kaşarlı güveç",
            addedAtEpochMillis = FIXED_NOW_MILLIS,
        ),
        // İşaretli kalem: üstü çizili ve sönük varyantı da altına girsin.
        ShoppingListItem(
            id = "shp-2",
            name = "Kaşar peyniri",
            quantity = 200.0,
            unit = MeasurementUnit.GRAM,
            isChecked = true,
            addedAtEpochMillis = FIXED_NOW_MILLIS,
        ),
    )

    /**
     * Reyon yönetimi fikstürü (issue #154): yerleşiklerin yanında **bir de**
     * kullanıcının eklediği reyon var. Yalnız yerleşiklerle çizilseydi kapılar
     * silme ve birleştirme düğmelerini hiç görmezdi — onlar yalnız kullanıcının
     * eklediği reyonda çiziliyor.
     */
    val aisles: List<ShoppingAisle> = ShoppingAisle.defaults() + ShoppingAisle(
        id = ShoppingAisle.CUSTOM_ID_PREFIX + "dondurulmus",
        builtIn = null,
        customName = "Dondurulmuş",
        ordering = 99,
    )

    val pantryItems = listOf(
        PantryItem(
            id = "pnt-1",
            name = "Zeytinyağı",
            quantity = 1.0,
            unit = MeasurementUnit.LITER,
            addedAtEpochMillis = FIXED_NOW_MILLIS,
        ),
        PantryItem(
            id = "pnt-2",
            name = "Un",
            quantity = 2.0,
            unit = MeasurementUnit.KILOGRAM,
            addedAtEpochMillis = FIXED_NOW_MILLIS,
        ),
    )

    /**
     * Pişirme modunun üç hâli (issue #149). Üç kapı da bunları çiziyor;
     * fikstür burada tekilleşiyor ki listeler ayrışmasın (CONTRIBUTING § kapılar).
     *
     * Adım seçimleri fikstür tarifinin kendi metinlerine bağlı, rastgele değil:
     * 2. adımda ("kekiği ekleyip") malzeme rozeti çıkıyor ama süre yok; 3. adımda
     * ("35 dakika pişirin") süre var ve adım sonuncusu — yani "Sonraki adım"
     * yerine "Tamamla" çiziliyor. İkisi birlikte ekranın bütün eylemlerini
     * kapıya sokuyor.
     */
    val cookingStep = CookingModeUiState(
        isLoading = false,
        recipe = recipe,
        currentStepIndex = 1,
    )

    val cookingTimerIdle = CookingModeUiState(
        isLoading = false,
        recipe = recipe,
        currentStepIndex = 2,
    )

    val cookingTimerRunning = cookingTimerIdle.copy(
        timer = CookingTimerState(
            stepIndex = 2,
            totalSeconds = 35 * 60,
            remainingSeconds = 20 * 60 + 12,
            isRunning = true,
        ),
    )

    /**
     * Tamamlanma paneli (issue #202): "Tamamla" sonrası adım gövdesi ve alt
     * gezinme çubuğu çizilmez, yerine tek eylemli panel gelir.
     *
     * Sayaç kurulmamış hâlin üzerine kuruluyor çünkü panel görünürken sayaç
     * zaten yok sayılıyor; üç kapı da böylece aynı fikstürü çiziyor ve panelin
     * ekrandaki tek içerik olduğu doğrulanıyor.
     */
    val cookingCompleted = cookingTimerIdle.copy(completedCookCount = 3)

    /**
     * Bağlantıdan içe aktarma önizlemesi (issue #150, ADR-0023).
     *
     * Satırlar bilinçli olarak **karışık**: ikisi eksiksiz ayrıştırılıyor, biri
     * ayrıştırılamıyor ("bir tutam tuz" — `tutam` kanonik birim değil) ve biri
     * kullanıcı tarafından listeden çıkarılmış. Ekranın anlattığı şey tam da bu
     * ayrım; hepsi başarıyla ayrıştırılmış bir fikstür, ekranın **varlık
     * sebebi** olan "gözden geçir" durumunu hiç çizmezdi.
     *
     * Uzun ve Türkçe karakterli kaynak adresi de kasıtlı: adres kartta tek
     * satıra sığmıyor ve kırpma davranışı ancak sığmayan bir adresle görünür.
     */
    val importPreview: ImportPreviewUiState = ImportPreviewUiState(
        url = "https://ornek-yemek-tarifleri.com/tarifler/firinda-kabak-mucveri",
        recipe = ImportedRecipe(
            title = "Fırında Kabak Mücveri",
            sourceUrl = "https://ornek-yemek-tarifleri.com/tarifler/firinda-kabak-mucveri",
            description = "Kızartmadan, fırında pişen hafif bir mücver tarifi.",
            servings = 4,
            prepTimeMinutes = 20,
            cookTimeMinutes = 30,
            ingredients = emptyList(),
            steps = listOf(
                "Kabakları rendeleyip suyunu iyice sıkın.",
                "Yumurta, un ve baharatlarla karıştırıp harç hazırlayın.",
                "Yağlı kâğıt serili tepsiye kaşıkla dökün.",
                "Önceden ısıtılmış 190 derece fırında 30 dakika pişirin.",
            ),
        ),
        ingredientLines = listOf(
            "3 adet kabak",
            "2 yemek kaşığı un",
            "bir tutam tuz",
            "1 demet taze dereotu",
        ).map { line ->
            EditableIngredientLine(
                raw = line,
                parsed = ImportedIngredientParser.parse(line),
                isIncluded = line != "1 demet taze dereotu",
            )
        },
    )

    /**
     * Tanıtımın 4. sayfası "Mutfağını tanıyalım" fikstürü (issue #199).
     *
     * Varsayılan seçimler: 2 kişi, ilk 6 kiler adayı ve 30 dk.
     */
    val onboardingKitchen = OnboardingUiState(
        servings = UserPreferencesRepository.DEFAULT_SERVINGS,
        selectedStaples = PantryStaple.DEFAULT_SELECTED,
        maxTimeMinutes = UserPreferencesRepository.DEFAULT_MAX_TIME_MINUTES,
    )

    /**
     * Malzemeler boş durumunda kiler öneri çipleri için 6 kalemlik fikstür
     * (issue #199).
     *
     * Mevcut [pantryItems] fikstürü `pantryList` altınlarını sabit tutmak
     * için 2 kalemde bırakılır; burada 6 Türkçe ad (`FlowRow` çok satırlı
     * sarılma, `plurals` çoğul dalı ve Türkçe karakterler) ile öneri şeridi
     * sınanır.
     */
    val pantrySuggestionItems = listOf(
        PantryItem(id = "pnt-sugg-1", name = "Tuz", addedAtEpochMillis = FIXED_NOW_MILLIS),
        PantryItem(id = "pnt-sugg-2", name = "Zeytinyağı", addedAtEpochMillis = FIXED_NOW_MILLIS),
        PantryItem(id = "pnt-sugg-3", name = "Un", addedAtEpochMillis = FIXED_NOW_MILLIS),
        PantryItem(id = "pnt-sugg-4", name = "Yumurta", addedAtEpochMillis = FIXED_NOW_MILLIS),
        PantryItem(id = "pnt-sugg-5", name = "Soğan", addedAtEpochMillis = FIXED_NOW_MILLIS),
        PantryItem(id = "pnt-sugg-6", name = "Domates salçası", addedAtEpochMillis = FIXED_NOW_MILLIS),
    )

    val ingredientsPantrySuggestions = IngredientsUiState(
        pantryItems = pantrySuggestionItems,
    )

    /**
     * Malzemeler + "Mutfağın hazırlığı" kartının orta ilerleme hâli: 3/8 (%37)
     * (issue #200).
     */
    val ingredientsReadinessMidway = IngredientsUiState(
        pantryItems = pantrySuggestionItems,
        kitchenReadiness = KitchenReadiness(
            setOf(
                KitchenReadinessStep.ONBOARDING,
                KitchenReadinessStep.PANTRY,
                KitchenReadinessStep.SERVINGS,
            ),
        ),
    )

    /**
     * Malzemeler + "Mutfağın hazırlığı" kartının son düzlük hâli: 6/8 (%75)
     * (issue #200). Vurgulu kalın ilerleme çubuğu ve plurals başlık bu durumda
     * devreye girer.
     */
    val ingredientsReadinessFinalStretch = IngredientsUiState(
        ingredients = ingredients,
        servings = 4,
        maxTimeText = "45",
        kitchenReadiness = KitchenReadiness(
            setOf(
                KitchenReadinessStep.ONBOARDING,
                KitchenReadinessStep.PANTRY,
                KitchenReadinessStep.SERVINGS,
                KitchenReadinessStep.FIRST_RECIPE,
                KitchenReadinessStep.FIRST_SAVE,
                KitchenReadinessStep.DIET_PREFERENCES,
            ),
        ),
    )

    /**
     * Kiler ekranının tek seferlik başlangıç bilgi kartı hâli (issue #199).
     *
     * Mevcut [pantryItems] ile kurulup `isSeedNoticePending = true` açılır;
     * `pantryList` testinde bayrak kapalı kalır.
     */
    val pantrySeedNotice = PantryUiState(
        isLoading = false,
        items = pantryItems,
        isSeedNoticePending = true,
    )

    /**
     * Sahiplenme alt sayfasının ekran görüntüsü ve erişilebilirlik fikstürü
     * (issue #202): dolu ad ve çok satırlı not içerir ki iki alanın da
     * `label` semantiği ve sarılması sınansın.
     */
    const val SAVE_SHEET_TITLE = "Annemin usulü sebzeli kaşarlı güveç"
    const val SAVE_SHEET_NOTE = "Tuzu biraz az koy, son 5 dakikada kaşarı üzerine ekle."

    /**
     * Sahiplenilmiş ve pişirilmiş kayıtlı tarif listesi (issue #202):
     * üç rozet durumunu ("Senin sürümün · N kez pişirdin", yalnız
     * "Senin sürümün" ve yalnız "N kez pişirdin") tek karede toplar.
     */
    val personalizedSavedRecipes = listOf(
        SavedRecipe(
            recipe = recipe,
            isFavorite = true,
            userTitle = "Annemin usulü sebzeli kaşarlı güveç",
            userNote = "Tuzu az koy, son 5 dakikada kaşarı ekle.",
            cookCount = 3,
            lastCookedAtEpochMillis = FIXED_NOW_MILLIS - 3_600_000L,
        ),
        SavedRecipe(
            recipe = recipe.copy(id = "rcp-2", title = "Mercimek çorbası"),
            isFavorite = false,
            userTitle = "Kışlık kremalı mercimek çorbası",
            cookCount = 0,
        ),
        SavedRecipe(
            recipe = recipe.copy(id = "rcp-3", title = "Zeytinyağlı taze fasulye"),
            isFavorite = false,
            cookCount = 2,
            lastCookedAtEpochMillis = FIXED_NOW_MILLIS - 86_400_000L,
        ),
    )

    /**
     * Kota yenilenme anı (issue #204): [FIXED_NOW_MILLIS] (1 Mart 2026 12:00 UTC)
     * değerinden 31 gün sonrası — 1 Nisan 2026 12:00 UTC ("1 Nisan" / "April 1").
     * Öğle UTC saati saat dilimi farklarında gün kaymasını engeller.
     */
    const val QUOTA_RESETS_AT_MILLIS = FIXED_NOW_MILLIS + 31L * 86_400_000L

    val exhaustedQuota = RecipeQuota(
        used = 30,
        limit = 30,
        resetsAtEpochMillis = QUOTA_RESETS_AT_MILLIS,
    )

    val upgradeOffer: UpgradeOffer = requireNotNull(
        CalculateUpgradeOfferUseCase()(
            plans = listOf(
                SubscriptionPlan(
                    productId = "quota_yearly",
                    period = BillingPeriod.YEARLY,
                    priceAmountMicros = 299_990_000L,
                    currencyCode = "TRY",
                ),
                SubscriptionPlan(
                    productId = "quota_monthly",
                    period = BillingPeriod.MONTHLY,
                    priceAmountMicros = 41_990_000L,
                    currencyCode = "TRY",
                ),
            ),
            monthlyRecipeLimit = exhaustedQuota.limit,
        ),
    )

    val quotaLimitReady = QuotaLimitUiState.Ready(
        quota = exhaustedQuota,
        offer = upgradeOffer,
        selectedPeriod = BillingPeriod.YEARLY,
        isSignedIn = false,
    )

    val quotaLimitUnavailable = QuotaLimitUiState.Unavailable(
        quota = exhaustedQuota,
        reason = CatalogUnavailableReason.Offline,
    )

    val ingredientsQuotaIndicator = IngredientsUiState(
        ingredients = ingredients,
        servings = 4,
        maxTimeText = "45",
        quota = exhaustedQuota,
    )

    /**
     * Kamera kalıcı izin reddi durumu (issue #239).
     *
     * CameraX önizlemesi Robolectric JVM ortamında çalışmadığından üç ekran
     * kapısı kameranın önizleme dışı durumunu ve izin gerekçesini bu fikstürle
     * tek kaynaktan çizer.
     */
    val cameraPermissionDenied = CameraUiState(
        isCameraAvailable = true,
        permissionState = CameraPermissionState.PERMANENTLY_DENIED,
    )

    /**
     * AI içerik bildirimi alt sayfası fikstürü (issue #235, ADR-0025):
     * seçili neden ve dolu yorum alanı içerir ki radyo satırları, karakter
     * sayacı ve etkin Gönder düğmesi üç ekran kapısında birden denetlensin.
     */
    val reportRecipeSheetState = RecipeReportUiState(
        isSheetOpen = true,
        selectedReason = ReportReason.WRONG_ALLERGEN,
        comment = "Tarifte süt ürünü var ancak alerjen uyarısında eksik görünüyor.",
    )
}

/**
 * Sabit bir sayfayı `LazyPagingItems`'a çevirir: kayıtlı listesi Paging üzerinden
 * çiziliyor, ekranı test için çizmeye Room gerekmiyor.
 *
 * Görsel kapı (`ScreenScreenshotTest`) ve erişilebilirlik kapısı
 * (`ScreenA11yTest`) aynı ekranları aynı veriyle çizsin diye burada paylaşılıyor.
 */
@Composable
internal fun pagingItemsOf(items: List<SavedRecipe>): LazyPagingItems<SavedRecipe> =
    flowOf(PagingData.from(items)).collectAsLazyPagingItems()
