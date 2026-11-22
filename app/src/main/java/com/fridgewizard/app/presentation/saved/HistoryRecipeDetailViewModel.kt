package com.fridgewizard.app.presentation.saved

import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.model.RecipePersonalization
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** Geçmiş girişini gözlemler ve istenirse kalıcı kayıtlara devreder. */
@HiltViewModel
class HistoryRecipeDetailViewModel @Inject constructor(
    private val historyRepository: RecipeHistoryRepository,
    private val savedRecipeRepository: SavedRecipeRepository,
    private val userPreferences: UserPreferencesRepository,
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
        viewModelScope.launch(dispatchers.io) {
            userPreferences.allergens
                .catch { /* DataStore okuma hatası tarif detayını bozmaz. */ }
                .collect { allergens ->
                    setState { copy(userAllergens = allergens) }
                }
        }
    }

    override fun onAction(action: HistoryRecipeDetailAction) {
        when (action) {
            HistoryRecipeDetailAction.OpenSaveSheet -> openSaveSheet()
            HistoryRecipeDetailAction.DismissSaveSheet -> setState { copy(showSaveSheet = false) }
            is HistoryRecipeDetailAction.SaveRecipe -> save(action.recipeId, action.personalization)
            is HistoryRecipeDetailAction.DeleteRecipe -> delete(action.recipeId)
        }
    }

    private fun delete(recipeId: String) {
        launchCatching(
            dispatchers.io,
            onError = { sendEffect(HistoryRecipeDetailEffect.DeleteFailed) },
        ) {
            historyRepository.delete(recipeId)
            sendEffect(HistoryRecipeDetailEffect.RecipeDeleted)
        }
    }

    private fun openSaveSheet() {
        val current = state.value
        if (current.isLoading || current.isSaving || current.isSaved) return
        setState { copy(showSaveSheet = true) }
    }

    private fun save(recipeId: String, personalization: RecipePersonalization?) {
        val recipe = state.value.history.firstOrNull { it.recipe.id == recipeId }?.recipe ?: return
        if (state.value.isSaving || state.value.isSaved) return
        setState { copy(isSaving = true, showSaveSheet = false) }
        launchCatching(
            dispatchers.io,
            onError = {
                setState { copy(isSaving = false) }
                sendEffect(HistoryRecipeDetailEffect.SaveFailed)
            },
        ) {
            savedRecipeRepository.save(recipe, personalization = personalization)
            setState { copy(isSaving = false, isSaved = true) }
            sendEffect(HistoryRecipeDetailEffect.RecipeSaved)
        }
    }
}
