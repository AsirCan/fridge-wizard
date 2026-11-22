package com.fridgewizard.app.presentation.saved

import com.fridgewizard.app.core.model.RecipeHistoryEntry
import com.fridgewizard.app.core.model.RecipePersonalization
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Geçmişten açılan tarif detayının MVI sözleşmesi (Faz 6b F2). Ekran,
 * rotadaki kimlikle girişi [history] listesinden seçer; kaydetme mevcut
 * tarifi kalıcı kayıtlara devreder.
 */
data class HistoryRecipeDetailUiState(
    val isLoading: Boolean = true,
    val history: List<RecipeHistoryEntry> = emptyList(),
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    /** Kaydetme öncesi isteğe bağlı ad/not alt sayfası açık mı (issue #202). */
    val showSaveSheet: Boolean = false,
    /** Kullanıcının ayarlarda eklediği alerjenler; doluysa alerjen bölümü her tarifte çizilir (issue #233). */
    val userAllergens: List<String> = emptyList(),
) : UiState

sealed interface HistoryRecipeDetailAction : UiAction {
    /** Ad/not ekleme alt sayfasını açar (issue #202). */
    data object OpenSaveSheet : HistoryRecipeDetailAction

    /** Sahiplenme alt sayfasını kaydetmeden kapatır. */
    data object DismissSaveSheet : HistoryRecipeDetailAction

    data class SaveRecipe(
        val recipeId: String,
        val personalization: RecipePersonalization? = null,
    ) : HistoryRecipeDetailAction

    /** Onay sonrası tek bir geçmiş tarifini siler (issue #235). */
    data class DeleteRecipe(val recipeId: String) : HistoryRecipeDetailAction
}

sealed interface HistoryRecipeDetailEffect : UiEffect {
    data object RecipeSaved : HistoryRecipeDetailEffect
    data object SaveFailed : HistoryRecipeDetailEffect
    data object RecipeDeleted : HistoryRecipeDetailEffect
    data object DeleteFailed : HistoryRecipeDetailEffect
}
