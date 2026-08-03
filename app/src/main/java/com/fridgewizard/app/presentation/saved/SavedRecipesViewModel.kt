package com.fridgewizard.app.presentation.saved

import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Room destekli kayıtlı tarif listesi ile üretim geçmişini birlikte
 * gözlemler; silme/temizleme hatasında liste bozulmaz ve kullanıcı tek
 * seferlik etkiyle bilgilendirilir.
 */
@HiltViewModel
class SavedRecipesViewModel @Inject constructor(
    private val savedRecipeRepository: SavedRecipeRepository,
    private val historyRepository: RecipeHistoryRepository,
    private val dispatchers: DispatcherProvider,
) : MviViewModel<SavedRecipesUiState, SavedRecipesAction, SavedRecipesEffect>(SavedRecipesUiState()) {

    init {
        viewModelScope.launch(dispatchers.io) {
            combine(
                savedRecipeRepository.observeSavedRecipes(),
                historyRepository.observeHistory(),
            ) { recipes, history ->
                recipes to history
            }.collect { (recipes, history) ->
                setState { copy(isLoading = false, recipes = recipes, history = history) }
            }
        }
    }

    override fun onAction(action: SavedRecipesAction) {
        when (action) {
            is SavedRecipesAction.Delete -> delete(action.recipeId)
            is SavedRecipesAction.SelectSection -> setState { copy(section = action.section) }
            SavedRecipesAction.ClearHistory -> clearHistory()
            is SavedRecipesAction.UpdateSearchQuery -> setState { copy(searchQuery = action.query) }
            SavedRecipesAction.ToggleFavoritesOnly -> setState { copy(favoritesOnly = !favoritesOnly) }
            is SavedRecipesAction.ToggleFavorite -> toggleFavorite(action.recipeId)
        }
    }

    private fun toggleFavorite(recipeId: String) {
        val current = state.value.recipes.firstOrNull { it.recipe.id == recipeId } ?: return
        launchCatching(dispatchers.io, onError = { sendEffect(SavedRecipesEffect.FavoriteFailed) }) {
            savedRecipeRepository.setFavorite(recipeId, !current.isFavorite)
        }
    }

    private fun delete(recipeId: String) {
        launchCatching(dispatchers.io, onError = { sendEffect(SavedRecipesEffect.DeleteFailed) }) {
            savedRecipeRepository.delete(recipeId)
        }
    }

    private fun clearHistory() {
        launchCatching(dispatchers.io, onError = { sendEffect(SavedRecipesEffect.ClearHistoryFailed) }) {
            historyRepository.clear()
        }
    }
}
