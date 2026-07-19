package com.fridgewizard.app.presentation.saved

import com.fridgewizard.app.domain.model.RecipeHistoryEntry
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
) : UiState

sealed interface HistoryRecipeDetailAction : UiAction {
    data class SaveRecipe(val recipeId: String) : HistoryRecipeDetailAction
}

sealed interface HistoryRecipeDetailEffect : UiEffect {
    data object RecipeSaved : HistoryRecipeDetailEffect
    data object SaveFailed : HistoryRecipeDetailEffect
}
