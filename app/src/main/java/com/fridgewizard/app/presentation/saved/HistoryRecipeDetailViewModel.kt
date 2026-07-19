package com.fridgewizard.app.presentation.saved

import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Geçmiş girişini gözlemler ve istenirse kalıcı kayıtlara devreder. */
@HiltViewModel
class HistoryRecipeDetailViewModel @Inject constructor(
    private val historyRepository: RecipeHistoryRepository,
    private val savedRecipeRepository: SavedRecipeRepository,
    private val dispatchers: DispatcherProvider,
) : MviViewModel<HistoryRecipeDetailUiState, HistoryRecipeDetailAction, HistoryRecipeDetailEffect>(
    HistoryRecipeDetailUiState(),
) {

    init {
        viewModelScope.launch(dispatchers.io) {
            historyRepository.observeHistory().collect { history ->
                setState { copy(isLoading = false, history = history) }
            }
        }
    }

    override fun onAction(action: HistoryRecipeDetailAction) {
        when (action) {
            is HistoryRecipeDetailAction.SaveRecipe -> save(action.recipeId)
        }
    }

    private fun save(recipeId: String) {
        val recipe = state.value.history.firstOrNull { it.recipe.id == recipeId }?.recipe ?: return
        if (state.value.isSaving || state.value.isSaved) return
        setState { copy(isSaving = true) }
        viewModelScope.launch(dispatchers.io) {
            try {
                savedRecipeRepository.save(recipe)
                setState { copy(isSaving = false, isSaved = true) }
                sendEffect(HistoryRecipeDetailEffect.RecipeSaved)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                setState { copy(isSaving = false) }
                sendEffect(HistoryRecipeDetailEffect.SaveFailed)
            }
        }
    }
}
