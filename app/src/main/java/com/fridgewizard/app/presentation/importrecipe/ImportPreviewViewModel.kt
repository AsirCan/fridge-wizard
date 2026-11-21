package com.fridgewizard.app.presentation.importrecipe

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.onFailure
import com.fridgewizard.app.core.common.onSuccess
import com.fridgewizard.app.core.model.ImportedIngredientParser
import com.fridgewizard.app.core.model.ImportedRecipe
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeStep
import com.fridgewizard.app.domain.repository.RecipeImportRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.common.RecipeLanguageProvider
import com.fridgewizard.app.presentation.mvi.MviViewModel
import com.fridgewizard.app.presentation.navigation.ImportPreviewRoute
import com.fridgewizard.shared.allergen.AllergenMatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Bağlantıdan içe aktarma önizlemesi (issue #150, #195, ADR-0023).
 *
 * Akış: adres → sunucu ayrıştırır → **kullanıcı düzeltir** → kaydedilir.
 * Ortadaki adım ADR-0023'ün kararı ve bu ViewModel'in varlık sebebi.
 *
 * ## Başlangıç adresi ve otomatik getirme yasağı
 *
 * Başlangıç adresi `savedState[KEY_URL] ?: route.sharedUrl ?: ""` önceliğiyle
 * belirlenir: [SavedStateHandle] içindeki kullanıcı düzenlemesi rota
 * argümanına ([ImportPreviewRoute.sharedUrl]) **baskındır**; süreç ölümünden
 * dönüldüğünde kullanıcının düzelttiği adres ilk paylaşılan adrese geri dönmez.
 *
 * **Otomatik getirme bilinçli olarak yapılmaz (ADR-0014 Karar 7, ADR-0018,
 * ADR-0023 Karar 4):** Paylaş menüsünden (`ACTION_SEND`) dolu bir adresle
 * gelindiğinde bile `init`'te [RecipeImportRepository.import] çağrılmaz; alan
 * dolu açılır ve getirme yalnız kullanıcı "Getir"e bastığında başlar:
 * - **Gizlilik (ADR-0023 Karar 4):** Başka bir uygulamadan paylaşılan metindeki
 *   bağlantı, kullanıcı ekranda görüp onaylamadan sunucuya gönderilmez.
 * - **Kota (ADR-0018):** İçe aktarma uç noktası sunucu kotasına tabidir;
 *   ekranın her açılışında ya da süreç ölümünden dönüşte kendiliğinden istek
 *   atmak kullanıcının kotasını habersiz tüketir.
 * - **Süreç ölümü (ADR-0014 Karar 7):** Süreç ölümünden dönüldüğünde yalnız
 *   adres geri yüklenir, ağ isteği kendiliğinden yeniden başlatılmaz.
 */
@HiltViewModel
class ImportPreviewViewModel @Inject constructor(
    private val importRepository: RecipeImportRepository,
    private val savedRecipeRepository: SavedRecipeRepository,
    private val userPreferences: UserPreferencesRepository,
    private val languageProvider: RecipeLanguageProvider,
    private val dispatchers: DispatcherProvider,
    private val savedState: SavedStateHandle,
) : MviViewModel<ImportPreviewUiState, ImportPreviewAction, ImportPreviewEffect>(
    initialState(savedState),
) {

    @Volatile
    private var currentAllergens: List<String> = emptyList()

    @Volatile
    private var preferredLanguage: RecipeLanguage? = null

    /** Ana iş parçacığı dışında çalışan aktif alerjen tarama görevi. */
    private var scanJob: Job? = null
    private val scanGeneration = AtomicLong(0L)

    /**
     * Değişmeyen tarif alanlarının (başlık, açıklama, adımlar) önceden
     * normalize edilmiş ifade parçaları; satır düzenlerken tekrar normalize
     * edilmez.
     */
    private val clausesCacheLock = Any()
    private var cachedStaticRecipe: ImportedRecipe? = null
    private var cachedStaticClauses: List<String> = emptyList()
    private val lineClausesCache = ConcurrentHashMap<String, List<String>>()

    init {
        viewModelScope.launch(dispatchers.io) {
            userPreferences.allergens
                .catch { /* DataStore okuma hatası içe aktarmayı bozmaz. */ }
                .collect { allergens ->
                    currentAllergens = allergens
                    recomputeAllergenWarnings()
                }
        }
        viewModelScope.launch(dispatchers.io) {
            userPreferences.preferredRecipeLanguage
                .catch { /* DataStore okuma hatası içe aktarmayı bozmaz. */ }
                .collect { language ->
                    preferredLanguage = language
                    recomputeAllergenWarnings()
                }
        }
    }

    /**
     * Süreç ölümünde korunan alanlar adres ([KEY_URL]) ve paylaşılan metin
     * uyarısının kapatılma bayrağıdır ([KEY_SHARED_WITHOUT_URL_NOTICE_DISMISSED])
     * (issue #16, #195, ADR-0014 Karar 1).
     *
     * Bilinçli olarak **korunmayanlar** ve gerekçeleri:
     *
     * - [ImportPreviewUiState.recipe] ve [ImportPreviewUiState.ingredientLines]:
     *   Yabancı bir sayfadan gelen başlık, açıklama ve adımların uzunluğuna
     *   dair hiçbir üst sınırımız yok — `MAX_INGREDIENTS` gibi bir tavanı olan
     *   Malzemeler ekranından farkı bu. Bundle'a serileştirmek, ADR-0014
     *   Karar 3'ün ~1 MB'lık Binder bütçesini **sınırı bilinmeyen** bir veriye
     *   açmak olurdu; taşma yalnız uzun tarifli bir sayfayı içe aktaran
     *   kullanıcıda, `TransactionTooLargeException` olarak görünürdü.
     *
     *   Kaybın telafisi ucuz ve **belirleyici**: adres duruyor, tek dokunuşla
     *   yeniden getirilir ve sayfa değişmediyse aynı tarif gelir. ADR-0014
     *   Karar 4'ün üretilmiş tarif için yeniden istemeyi reddetme gerekçesi
     *   burada geçerli değil — orada model aynı girdiye **başka** bir tarif
     *   dönebiliyordu; bir web sayfası dönmez.
     *
     *   Kaybolan şey kullanıcının satır düzeltmeleri ve bu bedel gerçek. Ama
     *   düzeltmeler zaten getirilen tarife bağlı: tarifi taşımadan onları
     *   taşımanın anlamı yok, tarifi taşımanın bedeli ise sınırsız.
     * - [ImportPreviewUiState.isImporting] / [ImportPreviewUiState.isSaving] ve
     *   [ImportPreviewUiState.error]: ADR-0014 Karar 2 — süreçle birlikte uçan
     *   iş öldü, geçmiş bir denemenin hatası dönüşte kullanıcının **yapmadığı**
     *   bir hata gibi görünürdü.
     */
    override fun onStateChanged(state: ImportPreviewUiState) {
        savedState[KEY_URL] = state.url
    }

    override fun onAction(action: ImportPreviewAction) {
        when (action) {
            is ImportPreviewAction.UrlChanged -> {
                savedState[KEY_SHARED_WITHOUT_URL_NOTICE_DISMISSED] = true
                setState {
                    copy(
                        url = action.url,
                        showSharedWithoutUrlNotice = false,
                        error = null,
                    )
                }
            }
            ImportPreviewAction.ImportClicked -> import()
            is ImportPreviewAction.LineEdited -> editLine(action.index, action.text)
            is ImportPreviewAction.LineToggled -> toggleLine(action.index)
            ImportPreviewAction.SaveClicked -> save()
        }
    }

    private fun import() {
        if (!state.value.canImport) return
        setState { copy(isImporting = true, error = null) }

        // `launchCatching`: repository sıradan hataları `AppResult.Failure`
        // olarak döndürüyor ama ağ yığınından beklenmedik bir istisna (ör.
        // ayrıştırıcının yutmadığı bir runtime hatası) hâlâ kaçabilir ve
        // yakalanmazsa uygulamayı çökertirdi.
        launchCatching(
            dispatchers.io,
            onError = { setState { copy(isImporting = false, error = AppError.Unknown()) } },
        ) {
            val allergens = runCatching { userPreferences.allergens.first() }.getOrElse { currentAllergens }
            val language = runCatching { userPreferences.preferredRecipeLanguage.first() }.getOrNull()
                ?: languageProvider.current()
            currentAllergens = allergens
            importRepository.import(state.value.url)
                .onSuccess { imported ->
                    val lines = imported.ingredients.map { it.toEditableLine() }
                    scanJob?.cancel()
                    scanGeneration.incrementAndGet()
                    val scan = withContext(dispatchers.default) {
                        computeAllergenScan(imported, lines, allergens, language)
                    }
                    setState {
                        copy(
                            isImporting = false,
                            recipe = imported,
                            ingredientLines = lines,
                            allergenWarnings = scan.warnings,
                            userAllergens = allergens,
                            unmatchedAllergens = scan.unmatchedAllergens,
                        )
                    }
                }
                .onFailure { error ->
                    // Önceki önizleme **silinmiyor**: kullanıcı ikinci bir
                    // adresi denerken ilkinin sonucunu kaybederse, yazdığı
                    // düzeltmeler de gider.
                    setState { copy(isImporting = false, error = error) }
                }
        }
    }

    private fun editLine(index: Int, text: String) {
        setState {
            val updatedLines = ingredientLines.mapIndexed { i, line ->
                // Her tuş vuruşunda yalnız tek satır ayrıştırılır; alerjen
                // taraması ana iş parçacığı dışında ve debounce ile koşar.
                if (i == index) line.copy(raw = text, parsed = ImportedIngredientParser.parse(text)) else line
            }
            copy(ingredientLines = updatedLines)
        }
        scheduleAllergenScan(debounceMillis = LINE_EDIT_SCAN_DEBOUNCE_MILLIS)
    }

    private fun toggleLine(index: Int) {
        setState {
            val updatedLines = ingredientLines.mapIndexed { i, line ->
                if (i == index) line.copy(isIncluded = !line.isIncluded) else line
            }
            copy(ingredientLines = updatedLines)
        }
        scheduleAllergenScan(debounceMillis = 0L)
    }

    private fun recomputeAllergenWarnings() {
        if (state.value.recipe == null) {
            setState { copy(userAllergens = currentAllergens, unmatchedAllergens = emptyList()) }
            return
        }
        scheduleAllergenScan(debounceMillis = 0L)
    }

    /**
     * Alerjen taramasını ana iş parçacığı dışında ([DispatcherProvider.default])
     * çalıştırır; satır düzenlemelerinde hızlı yazma sırasında gereksiz taramaları
     * önlemek için [debounceMillis] kadar bekler ve önceki işi iptal eder.
     */
    private fun scheduleAllergenScan(debounceMillis: Long) {
        val generation = scanGeneration.incrementAndGet()
        scanJob?.cancel()
        scanJob = viewModelScope.launch(dispatchers.default) {
            if (debounceMillis > 0L) {
                delay(debounceMillis)
            }
            val snapshot = state.value
            val targetRecipe = snapshot.recipe ?: return@launch
            val allergens = currentAllergens
            val language = preferredLanguage ?: languageProvider.current()
            val scan = computeAllergenScan(
                recipe = targetRecipe,
                lines = snapshot.ingredientLines,
                allergens = allergens,
                language = language,
            )
            if (scanGeneration.get() == generation &&
                state.value.recipe === targetRecipe &&
                state.value.ingredientLines == snapshot.ingredientLines
            ) {
                setState {
                    copy(
                        allergenWarnings = scan.warnings,
                        userAllergens = allergens,
                        unmatchedAllergens = scan.unmatchedAllergens,
                    )
                }
            }
        }
    }

    private data class ImportAllergenScan(
        val warnings: List<String>,
        val unmatchedAllergens: List<String>,
    )

    /**
     * İçe aktarılan tarifi kullanıcının seçili alerjenleriyle deterministik
     * olarak tarar (issue #233, ADR-0024). Yalnızca kaydedilecek satırlar
     * ([EditableIngredientLine.isSavable]) taranır; başlık, açıklama ve adımların
     * normalize edilmiş parçaları tarif başına bir kez hesaplanıp önbelleklenir.
     */
    private fun computeAllergenScan(
        recipe: ImportedRecipe?,
        lines: List<EditableIngredientLine>,
        allergens: List<String>,
        language: RecipeLanguage,
    ): ImportAllergenScan {
        val cleanAllergens = allergens.map(String::trim).filter(String::isNotEmpty)
        if (recipe == null || cleanAllergens.isEmpty()) {
            return ImportAllergenScan(warnings = emptyList(), unmatchedAllergens = emptyList())
        }
        val staticClauses = staticClausesFor(recipe)
        val savable = lines.filter { it.isSavable }
        val allClauses = buildList(staticClauses.size + savable.size * 2) {
            addAll(staticClauses)
            for (line in savable) {
                addAll(clausesForLineText(line.parsed.name))
                if (line.raw != line.parsed.name) {
                    addAll(clausesForLineText(line.raw))
                }
            }
        }
        val matches = AllergenMatcher.findMatchesInClauses(
            allergens = cleanAllergens,
            clauses = allClauses,
        )
        val warnings = AllergenMatcher.mergeWarnings(
            existingWarnings = emptyList(),
            matches = matches,
            language = language.code,
        )
        val matchedKeys = matches.mapTo(HashSet()) { AllergenMatcher.normalize(it.userAllergen) }
        val unmatched = cleanAllergens.filterNot { allergen ->
            AllergenMatcher.normalize(allergen) in matchedKeys
        }
        return ImportAllergenScan(warnings = warnings, unmatchedAllergens = unmatched)
    }

    private fun staticClausesFor(recipe: ImportedRecipe): List<String> = synchronized(clausesCacheLock) {
        if (cachedStaticRecipe === recipe) {
            return@synchronized cachedStaticClauses
        }
        val computed = buildList {
            addAll(AllergenMatcher.normalizeToClauses(recipe.title))
            addAll(AllergenMatcher.normalizeToClauses(recipe.description.orEmpty()))
            for (step in recipe.steps) {
                addAll(AllergenMatcher.normalizeToClauses(step))
            }
        }
        cachedStaticRecipe = recipe
        cachedStaticClauses = computed
        lineClausesCache.clear()
        computed
    }

    private fun clausesForLineText(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        lineClausesCache[text]?.let { return it }
        val computed = AllergenMatcher.normalizeToClauses(text)
        if (lineClausesCache.size >= MAX_LINE_CLAUSE_CACHE_SIZE) {
            lineClausesCache.clear()
        }
        lineClausesCache.putIfAbsent(text, computed)
        return computed
    }

    /**
     * Tarifi kaydeder.
     *
     * `launchCatching` şart, çıplak `viewModelScope.launch` değil: Room yazması
     * başarısız olabilir (disk dolu, veritabanı kilitli) ve yakalanmayan bir
     * istisna `viewModelScope`'ta **uygulamayı çökertir**. Kullanıcının o ana
     * kadar düzelttiği bütün satırlar da onunla gider — hem çökme hem veri
     * kaybı. Depodaki her yazma yolu bu yüzden `launchCatching` kullanıyor
     * (bkz. `RecipesViewModel.save`, `SavedRecipesViewModel.delete`).
     *
     * Hata hâlinde ekran **kapanmıyor**: satırlar durumda duruyor ve kullanıcı
     * yeniden deneyebiliyor. `isSaving` sıfırlanıyor, yoksa düğme kalıcı olarak
     * kilitli kalırdı.
     */
    private fun save() {
        val imported = state.value.recipe ?: return
        if (!state.value.canSave) return
        setState { copy(isSaving = true, error = null) }

        launchCatching(
            dispatchers.io,
            onError = {
                setState { copy(isSaving = false) }
                sendEffect(ImportPreviewEffect.SaveFailed)
            },
        ) {
            val allergens = runCatching { userPreferences.allergens.first() }.getOrElse { currentAllergens }
            val language = runCatching { userPreferences.preferredRecipeLanguage.first() }.getOrNull()
                ?: languageProvider.current()
            val savable = state.value.savableLines
            val warnings = withContext(dispatchers.default) {
                computeAllergenScan(imported, savable, allergens, language).warnings
            }
            savedRecipeRepository.save(
                recipe = imported.toRecipe(savable, language, warnings),
                sourceUrl = imported.sourceUrl,
            )
            setState { copy(isSaving = false) }
            sendEffect(ImportPreviewEffect.Saved)
        }
    }

    private fun String.toEditableLine() = EditableIngredientLine(
        raw = this,
        parsed = ImportedIngredientParser.parse(this),
    )

    /**
     * İçe aktarılan tarifi kaydedilebilir [Recipe]'e çevirir.
     *
     * **Eksik alanlar uydurulmuyor.** Sayfada porsiyon yazmıyorsa
     * [DEFAULT_SERVINGS] kullanılır ve bu bir tahmin değil, bir **taban**:
     * `servings` alanı `Int` ve porsiyon ölçekleyici sıfıra bölemez.
     * `difficulty` ve `cuisine` boş kalıyor çünkü sayfadan gelmiyorlar ve
     * doldurmak, model üretimi ile içe aktarmayı ayırt edilemez kılardı.
     *
     * **Diyet etiketi ve güvenlik notu bilerek boş.** Bunlar yabancı bir
     * sayfadan doğrulanmadan uydurulmaz. [Recipe.allergenWarnings] ise
     * kullanıcının ayarladığı alerjenlere karşı [AllergenMatcher] ile
     * deterministik olarak taranır (issue #233, ADR-0024); eşleşme yoksa
     * boş kalır.
     *
     * Malzemelerin tamamı [Recipe.usedIngredients]'a yazılıyor:
     * "elde var / eksik" ayrımı kullanıcının kilerine göre yapılan bir
     * hesap ve içe aktarma anında böyle bir hesap yapılmadı.
     */
    private fun ImportedRecipe.toRecipe(
        lines: List<EditableIngredientLine>,
        language: RecipeLanguage,
        allergenWarnings: List<String>,
    ): Recipe {
        // Süzme çağırandan geliyor (`savableLines`): `canSave` ile kaydın aynı
        // ölçütü kullanması şart, yoksa düğme açıkken kaydedilecek satır
        // olmayabilirdi.
        return Recipe(
            id = "import-${sourceUrl.hashCode()}-${title.hashCode()}",
            title = title,
            description = description.orEmpty(),
            language = language,
            servings = servings ?: DEFAULT_SERVINGS,
            prepTimeMinutes = prepTimeMinutes ?: 0,
            // Sayfa yalnız toplam süre veriyorsa (schema.org'da yaygın) tamamı
            // pişirmeye yazılır: hazırlık/pişirme ayrımını uydurmak, pişirme
            // modundaki sayaçları yanlış kurardı.
            cookTimeMinutes = cookTimeMinutes
                ?: totalTimeMinutes?.minus(prepTimeMinutes ?: 0)?.coerceAtLeast(0)
                ?: 0,
            usedIngredients = lines.mapIndexed { index, line ->
                RecipeIngredient(
                    id = "import-ing-$index",
                    name = line.parsed.name,
                    quantity = line.parsed.quantity,
                    unit = line.parsed.unit,
                )
            },
            missingIngredients = emptyList(),
            steps = steps.mapIndexed { index, text -> RecipeStep(order = index + 1, text = text) },
            difficulty = "",
            cuisine = "",
            dietTags = emptyList(),
            allergenWarnings = allergenWarnings,
            safetyNotes = emptyList(),
        )
    }

    private companion object {
        /** Porsiyon yazmayan sayfalar için taban; ölçekleyici sıfıra bölemez. */
        const val DEFAULT_SERVINGS = 4

        /** Satır düzenlerken tuş vuruşlarını birleştirmek için bekleme süresi. */
        const val LINE_EDIT_SCAN_DEBOUNCE_MILLIS = 150L

        /** Satır metni parça önbelleği üst sınırı. */
        const val MAX_LINE_CLAUSE_CACHE_SIZE = 512

        fun initialState(savedState: SavedStateHandle): ImportPreviewUiState {
            val route: ImportPreviewRoute = savedState.toRoute()
            val isNoticeDismissed: Boolean =
                savedState[KEY_SHARED_WITHOUT_URL_NOTICE_DISMISSED] ?: false
            return ImportPreviewUiState(
                url = savedState[KEY_URL] ?: route.sharedUrl ?: "",
                showSharedWithoutUrlNotice = route.sharedWithoutUrl && !isNoticeDismissed,
            )
        }
    }
}

/**
 * Süreç ölümünde korunan adres anahtarı; rota argümanı adlarıyla
 * (`sharedUrl`, `sharedWithoutUrl`) çakışmaz ve kullanıcı düzenlemesi rota
 * argümanına baskındır (issue #16, #195).
 */
private const val KEY_URL = "import_url"

/**
 * Paylaşılan metinde bağlantı bulunamadığında gösterilen uyarının kullanıcı
 * adres alanını değiştirdiğinde kapatıldığını tutar; döndürme ve süreç
 * ölümünde uyarının geri gelmesini önler (issue #195).
 */
private const val KEY_SHARED_WITHOUT_URL_NOTICE_DISMISSED =
    "import_shared_without_url_notice_dismissed"
