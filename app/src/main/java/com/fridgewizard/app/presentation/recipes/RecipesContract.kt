package com.fridgewizard.app.presentation.recipes

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Faz 2 dikey dilimi: örnek tarif üretim ekranının MVI sözleşmesi.
 * Loading/content/error durumları tek state üzerinde temsil edilir.
 */
data class RecipesUiState(
    val isLoading: Boolean = false,
    val recipe: Recipe? = null,
    val error: AppError? = null,
) : UiState

sealed interface RecipesAction : UiAction {
    /** Demo amaçlı örnek malzemelerle tarif üretimini tetikler. */
    data object GenerateSampleRecipe : RecipesAction
}

sealed interface RecipesEffect : UiEffect
