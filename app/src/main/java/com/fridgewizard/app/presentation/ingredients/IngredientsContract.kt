package com.fridgewizard.app.presentation.ingredients

import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.core.model.ingredientNameKey
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Form seviyesindeki girdi hataları. API kontratındaki
 * [com.fridgewizard.shared.contract.ValidationCode] kurallarının
 * kullanıcı girişi anındaki karşılığıdır; metin eşlemesi UI'da yapılır.
 */
enum class IngredientInputError {
    NAME_REQUIRED,
    NAME_TOO_LONG,
    QUANTITY_INVALID,
    UNIT_UNKNOWN,
    DUPLICATE_INGREDIENT,
    TOO_MANY_INGREDIENTS,
    MAX_TIME_INVALID,
    EMPTY_INGREDIENTS,
}

/** Malzeme yönetim ekranının tek durum modeli. */
data class IngredientsUiState(
    val ingredients: List<Ingredient> = emptyList(),
    val draftName: String = "",
    val draftQuantity: String = "",
    val draftUnit: String = "",
    /** İlk değer yalnızca tercih akışı okunana kadar yer tutucudur (issue #199). */
    val servings: Int = UserPreferencesRepository.DEFAULT_SERVINGS,
    val maxTimeText: String = "",
    val inputError: IngredientInputError? = null,
    /**
     * Kilerdeki kalemler (issue #21). Listeye karıştırılmaz — kullanıcının
     * düzenlediği liste kendi kontrolünde kalır; kiler tarif isteği kurulurken
     * [com.fridgewizard.app.core.model.PantryMerger] ile katılır.
     *
     * Room'dan akar ve süreç ölümünde `SavedStateHandle`'da saklanmaz (ADR-0014).
     */
    val pantryItems: List<PantryItem> = emptyList(),
) : UiState {
    val canContinue: Boolean
        get() = ingredients.isNotEmpty() || pantryItems.isNotEmpty()

    /** Giriş kartında gösterilen kiler kalemi sayısı. */
    val pantryItemCount: Int
        get() = pantryItems.size

    /**
     * Malzeme listesi boşken hızlı ekleme çipi olarak sunulacak kiler adları (issue #199).
     *
     * Kaynak [pantryItems] Room'dan yeniden geldiği için süreç ölümünde saklanmaz.
     * Listede zaten bulunan adlar ([ingredientNameKey]) ve boş/mükerrer adlar elenir.
     */
    val pantrySuggestions: List<String>
        get() {
            if (pantryItems.isEmpty()) return emptyList()
            val existingKeys = ingredients.mapTo(HashSet(ingredients.size)) { ingredientNameKey(it.name) }
            return pantryItems.asSequence()
                .map { it.name.trim() }
                .filter { it.isNotEmpty() && ingredientNameKey(it) !in existingKeys }
                .distinctBy { ingredientNameKey(it) }
                .toList()
        }
}

sealed interface IngredientsAction : UiAction {
    data class UpdateDraftName(val value: String) : IngredientsAction
    data class UpdateDraftQuantity(val value: String) : IngredientsAction
    data class UpdateDraftUnit(val value: String) : IngredientsAction
    data object SubmitDraft : IngredientsAction
    data class AddFromPantry(val name: String) : IngredientsAction
    data class RemoveIngredient(val id: String) : IngredientsAction
    data object IncreaseServings : IngredientsAction
    data object DecreaseServings : IngredientsAction
    data class UpdateMaxTime(val value: String) : IngredientsAction
    data object ContinueToRecipes : IngredientsAction
}

sealed interface IngredientsEffect : UiEffect {
    data object NavigateToRecipes : IngredientsEffect
}
