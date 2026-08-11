package com.fridgewizard.app.presentation.ingredients

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.app.domain.model.Ingredient
import com.fridgewizard.shared.contract.RecipeRequestLimits
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.domain.model.PantryMerger
import com.fridgewizard.app.domain.model.PendingRecipeInput
import com.fridgewizard.app.domain.model.RecipeRequest
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.RecipeSessionRepository
import com.fridgewizard.app.domain.repository.RecognitionSessionRepository
import com.fridgewizard.app.presentation.common.SavedStateCodec
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * Malzeme yönetimi: kullanıcı malzeme ekler/siler, porsiyon ve süre
 * sınırı belirler. Tüm girişler API kontratıyla aynı kurallarla
 * yerelde doğrulanır; bilinen birim adları kanonik birime normalize
 * edilir, bilinmeyen birimlerde tahmin yapılmaz. Tanıma ekranında
 * doğrulanan adaylar oturum köprüsünden devralınır.
 *
 * Form süreç ölümünden sağ çıkar (issue #16, ADR-0014): kullanıcının tek tek
 * yazdığı malzeme listesi bu uygulamadaki en pahalı el emeğidir ve arka planda
 * öldürülen bir süreçte sessizce yok oluyordu.
 */
@HiltViewModel
class IngredientsViewModel @Inject constructor(
    private val session: RecipeSessionRepository,
    private val recognitionSession: RecognitionSessionRepository,
    private val idGenerator: IdGenerator,
    private val pantryRepository: PantryRepository,
    private val savedState: SavedStateHandle,
) : MviViewModel<IngredientsUiState, IngredientsAction, IngredientsEffect>(
    savedState.restoredIngredientsState(),
) {

    /**
     * En son kaydedilen liste. Listeyi her durum değişiminde yeniden
     * serileştirmemek için tutulur: kiler akışı ve her tuş vuruşu da bir durum
     * değişimidir, ama listeye dokunan yalnız ekleme/silmedir.
     */
    private var persistedIngredients: List<Ingredient> = state.value.ingredients

    init {
        viewModelScope.launch {
            // Kiler yalnız gösterim ve istek kurulumu için izlenir; kullanıcının
            // düzenlediği listeye karıştırılmaz (issue #21).
            pantryRepository.observeItems().collect { items ->
                setState { copy(pantryItems = items) }
            }
        }
        viewModelScope.launch {
            recognitionSession.recognizedIngredients.collect { incoming ->
                if (incoming.isNotEmpty()) {
                    mergeRecognized(recognitionSession.consume())
                }
            }
        }
    }

    /** Tanınan malzemeleri ada göre mükerrersiz ve kontrat sınırını aşmadan ekler. */
    private fun mergeRecognized(incoming: List<Ingredient>) {
        setState {
            val existingNames = ingredients.mapTo(mutableSetOf()) { it.name.trim().lowercase() }
            val additions = incoming
                .filter { candidate ->
                    val key = candidate.name.trim().lowercase()
                    key.isNotEmpty() && existingNames.add(key)
                }
                .take((RecipeRequestLimits.MAX_INGREDIENTS - ingredients.size).coerceAtLeast(0))
            copy(ingredients = ingredients + additions)
        }
    }

    /**
     * Korunan alanlar tek noktadan yazılır (bkz. [MviViewModel.onStateChanged]).
     *
     * Bilinçli olarak **korunmayanlar**:
     * - [IngredientsUiState.inputError]: anlık geri bildirimdir. Kullanıcı
     *   uygulamaya döndüğünde "bu malzeme zaten ekli" uyarısını yeniden görmek,
     *   yapmadığı bir hatanın kalıntısını görmek olurdu.
     * - [IngredientsUiState.pantryItems]: Room'dan gelir, açılışta yeniden
     *   akar. Bundle'da ikinci bir kopyasını taşımak boşuna yer kaplardı.
     */
    override fun onStateChanged(state: IngredientsUiState) {
        savedState[KEY_DRAFT_NAME] = state.draftName
        savedState[KEY_DRAFT_QUANTITY] = state.draftQuantity
        savedState[KEY_DRAFT_UNIT] = state.draftUnit
        savedState[KEY_MAX_TIME] = state.maxTimeText
        savedState[KEY_SERVINGS] = state.servings
        if (state.ingredients != persistedIngredients) {
            persistedIngredients = state.ingredients
            savedState[KEY_INGREDIENTS] = SavedStateCodec.encodeIngredients(state.ingredients)
        }
    }

    override fun onAction(action: IngredientsAction) {
        when (action) {
            is IngredientsAction.UpdateDraftName ->
                setState { copy(draftName = action.value, inputError = null) }
            is IngredientsAction.UpdateDraftQuantity ->
                setState { copy(draftQuantity = action.value, inputError = null) }
            is IngredientsAction.UpdateDraftUnit ->
                setState { copy(draftUnit = action.value, inputError = null) }
            IngredientsAction.SubmitDraft -> submitDraft()
            is IngredientsAction.RemoveIngredient ->
                setState { copy(ingredients = ingredients.filterNot { it.id == action.id }) }
            IngredientsAction.IncreaseServings ->
                setState { copy(servings = (servings + 1).coerceAtMost(RecipeRequestLimits.SERVINGS_RANGE.last)) }
            IngredientsAction.DecreaseServings ->
                setState { copy(servings = (servings - 1).coerceAtLeast(RecipeRequestLimits.SERVINGS_RANGE.first)) }
            is IngredientsAction.UpdateMaxTime ->
                setState { copy(maxTimeText = action.value, inputError = null) }
            IngredientsAction.ContinueToRecipes -> continueToRecipes()
        }
    }

    private fun submitDraft() {
        val current = state.value
        val name = current.draftName.trim()

        val error = validateDraft(current, name)
        if (error != null) {
            setState { copy(inputError = error) }
            return
        }

        val ingredient = Ingredient(
            id = idGenerator.newId(),
            name = name,
            quantity = parseQuantity(current.draftQuantity),
            unit = MeasurementUnit.fromRaw(current.draftUnit),
        )
        setState {
            copy(
                ingredients = ingredients + ingredient,
                draftName = "",
                draftQuantity = "",
                draftUnit = "",
                inputError = null,
            )
        }
    }

    private fun validateDraft(current: IngredientsUiState, name: String): IngredientInputError? {
        val quantity = parseQuantity(current.draftQuantity)
        return when {
            current.ingredients.size >= RecipeRequestLimits.MAX_INGREDIENTS ->
                IngredientInputError.TOO_MANY_INGREDIENTS
            name.isEmpty() -> IngredientInputError.NAME_REQUIRED
            name.length > RecipeRequestLimits.MAX_INGREDIENT_NAME_LENGTH -> IngredientInputError.NAME_TOO_LONG
            current.draftQuantity.isNotBlank() && (quantity == null || !quantity.isFinite() || quantity <= 0.0) ->
                IngredientInputError.QUANTITY_INVALID
            current.draftUnit.isNotBlank() && MeasurementUnit.fromRaw(current.draftUnit) == null ->
                IngredientInputError.UNIT_UNKNOWN
            current.ingredients.any { it.name.lowercase() == name.lowercase() } ->
                IngredientInputError.DUPLICATE_INGREDIENT
            else -> null
        }
    }

    /** TR ondalık ayracı virgül olabildiği için nokta karşılığına çevrilir. */
    private fun parseQuantity(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()

    private fun continueToRecipes() {
        val current = state.value
        // Kiler burada katılır: kullanıcının ekranda düzenlediği liste her zaman
        // kazanır, kilerden ikinci kopya eklenmez (issue #21).
        val ingredients = PantryMerger.merge(current.ingredients, current.pantryItems)
        // Muhafız birleştirilmiş liste üzerinden çalışır; aksi halde kileri dolu
        // ama listesi boş kullanıcı, açık bir düğmeye basıp hata görürdü.
        if (ingredients.isEmpty()) {
            setState { copy(inputError = IngredientInputError.EMPTY_INGREDIENTS) }
            return
        }

        val maxTimeMinutes: Int?
        val maxTimeInput = current.maxTimeText.trim()
        if (maxTimeInput.isEmpty()) {
            maxTimeMinutes = null
        } else {
            val parsed = maxTimeInput.toIntOrNull()
            if (parsed == null || parsed !in RecipeRequestLimits.MAX_TIME_RANGE) {
                setState { copy(inputError = IngredientInputError.MAX_TIME_INVALID) }
                return
            }
            maxTimeMinutes = parsed
        }

        session.setPendingInput(
            PendingRecipeInput(
                ingredients = ingredients,
                servings = current.servings,
                maxTimeMinutes = maxTimeMinutes,
            ),
        )
        sendEffect(IngredientsEffect.NavigateToRecipes)
    }
}

private const val KEY_INGREDIENTS = "ingredients"
private const val KEY_DRAFT_NAME = "draft_name"
private const val KEY_DRAFT_QUANTITY = "draft_quantity"
private const val KEY_DRAFT_UNIT = "draft_unit"
private const val KEY_MAX_TIME = "max_time"
private const val KEY_SERVINGS = "servings"

/**
 * Kayıtlı durumdan başlangıç durumunu kurar; kayıt yoksa varsayılanlara düşer.
 * Süreç ölmediyse handle boştur ve bu, sıradan bir `IngredientsUiState()`'tir.
 */
private fun SavedStateHandle.restoredIngredientsState(): IngredientsUiState = IngredientsUiState(
    ingredients = SavedStateCodec.decodeIngredients(get(KEY_INGREDIENTS)),
    draftName = get<String>(KEY_DRAFT_NAME).orEmpty(),
    draftQuantity = get<String>(KEY_DRAFT_QUANTITY).orEmpty(),
    draftUnit = get<String>(KEY_DRAFT_UNIT).orEmpty(),
    maxTimeText = get<String>(KEY_MAX_TIME).orEmpty(),
    servings = get<Int>(KEY_SERVINGS) ?: IngredientsUiState.DEFAULT_SERVINGS,
)
