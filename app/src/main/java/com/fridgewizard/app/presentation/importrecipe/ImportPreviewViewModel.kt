package com.fridgewizard.app.presentation.importrecipe

import androidx.lifecycle.SavedStateHandle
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
import com.fridgewizard.app.presentation.common.RecipeLanguageProvider
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * Bağlantıdan içe aktarma önizlemesi (issue #150, ADR-0023).
 *
 * Akış: adres → sunucu ayrıştırır → **kullanıcı düzeltir** → kaydedilir.
 * Ortadaki adım ADR-0023'ün kararı ve bu ViewModel'in varlık sebebi.
 */
@HiltViewModel
class ImportPreviewViewModel @Inject constructor(
    private val importRepository: RecipeImportRepository,
    private val savedRecipeRepository: SavedRecipeRepository,
    private val languageProvider: RecipeLanguageProvider,
    private val dispatchers: DispatcherProvider,
    private val savedState: SavedStateHandle,
) : MviViewModel<ImportPreviewUiState, ImportPreviewAction, ImportPreviewEffect>(
    ImportPreviewUiState(url = savedState[KEY_URL] ?: ""),
) {

    /**
     * Süreç ölümünde korunan **tek** alan adres (issue #16, ADR-0014 Karar 1).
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
            is ImportPreviewAction.UrlChanged -> setState { copy(url = action.url, error = null) }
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
            importRepository.import(state.value.url)
                .onSuccess { imported ->
                    setState {
                        copy(
                            isImporting = false,
                            recipe = imported,
                            ingredientLines = imported.ingredients.map { it.toEditableLine() },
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

    private fun editLine(index: Int, text: String) = setState {
        copy(
            ingredientLines = ingredientLines.mapIndexed { i, line ->
                // Her tuş vuruşunda yeniden ayrıştırılıyor: kullanıcı yazdıkça
                // ne anlaşıldığını görmeli. Ayrıştırıcı saf ve ucuz
                // (`ImportedIngredientParser`), bir kaydetme adımı beklemenin
                // kazancı yok.
                if (i == index) line.copy(raw = text, parsed = ImportedIngredientParser.parse(text)) else line
            },
        )
    }

    private fun toggleLine(index: Int) = setState {
        copy(
            ingredientLines = ingredientLines.mapIndexed { i, line ->
                if (i == index) line.copy(isIncluded = !line.isIncluded) else line
            },
        )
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
            val language = languageProvider.current()
            savedRecipeRepository.save(
                recipe = imported.toRecipe(state.value.savableLines, language),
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
     * **Diyet etiketi, alerjen uyarısı ve güvenlik notu bilerek boş.** Bunlar
     * üretim hattında modelin ürettiği ve ürünün *"uyarı üretmeye çalışırız"*
     * vaadine bağlı alanlar. Yabancı bir sayfadan gelen tarife bu alanları
     * doldurmak, yapmadığımız bir denetimi yapmış gibi görünmek olurdu —
     * alerjen söz konusu olduğunda bu, mağaza metnindeki feragat cümlesini
     * yalancı çıkarır.
     *
     * Malzemelerin tamamı [Recipe.usedIngredients]'a yazılıyor:
     * "elde var / eksik" ayrımı kullanıcının kilerine göre yapılan bir
     * hesap ve içe aktarma anında böyle bir hesap yapılmadı.
     */
    private fun ImportedRecipe.toRecipe(
        lines: List<EditableIngredientLine>,
        language: RecipeLanguage,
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
            allergenWarnings = emptyList(),
            safetyNotes = emptyList(),
        )
    }

    private companion object {
        /** Porsiyon yazmayan sayfalar için taban; ölçekleyici sıfıra bölemez. */
        const val DEFAULT_SERVINGS = 4
    }
}

/** Süreç ölümünde korunan tek alan; gerekçesi [ImportPreviewViewModel.onStateChanged]'de. */
private const val KEY_URL = "import_url"
