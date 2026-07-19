package com.fridgewizard.app.presentation.saved

import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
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
        viewModelScope.launch(dispatchers.io) {
            try {
                savedRecipeRepository.setFavorite(recipeId, !current.isFavorite)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                sendEffect(SavedRecipesEffect.FavoriteFailed)
            }
        }
    }

    private fun delete(recipeId: String) {
        viewModelScope.launch(dispatchers.io) {
            try {
                savedRecipeRepository.delete(recipeId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                sendEffect(SavedRecipesEffect.DeleteFailed)
            }
        }
    }

    private fun clearHistory() {
        viewModelScope.launch(dispatchers.io) {
            try {
                historyRepository.clear()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                sendEffect(SavedRecipesEffect.ClearHistoryFailed)
            }
        }
    }
}
