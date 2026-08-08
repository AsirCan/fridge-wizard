package com.fridgewizard.app.presentation.saved

import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.domain.model.SavedRecipe
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

/**
 * Room destekli kayıtlı tarif listesi ile üretim geçmişini birlikte
 * gözlemler; silme/temizleme hatasında liste bozulmaz ve kullanıcı tek
 * seferlik etkiyle bilgilendirilir.
 *
 * Kayıtlı liste pencerelenir (issue #34): arama metni ve favori filtresi
 * değiştikçe Pager yeniden kurulur, sonuç `cachedIn` ile yapılandırma
 * değişikliklerine dayanacak şekilde önbelleklenir.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class SavedRecipesViewModel @Inject constructor(
    private val savedRecipeRepository: SavedRecipeRepository,
    private val historyRepository: RecipeHistoryRepository,
    private val dispatchers: DispatcherProvider,
) : MviViewModel<SavedRecipesUiState, SavedRecipesAction, SavedRecipesEffect>(SavedRecipesUiState()) {

    private val searchQuery = MutableStateFlow("")
    private val favoritesOnly = MutableStateFlow(false)

    /**
     * Pencerelenmiş kayıtlı tarifler. Her tuş vuruşunda yeni sorgu kurmamak
     * için arama metni [SEARCH_DEBOUNCE_MS] kadar geciktirilir; favori
     * filtresi anlık uygulanır.
     */
    val pagedRecipes: Flow<PagingData<SavedRecipe>> =
        combine(
            searchQuery.debounce(SEARCH_DEBOUNCE_MS).distinctUntilChanged(),
            favoritesOnly,
            ::Pair,
        ).flatMapLatest { (query, onlyFavorites) ->
            savedRecipeRepository.pagedSavedRecipes(query = query, favoritesOnly = onlyFavorites)
        }.cachedIn(viewModelScope)

    init {
        viewModelScope.launch(dispatchers.io) {
            combine(
                savedRecipeRepository.observeSavedCount(),
                historyRepository.observeHistory(),
            ) { savedCount, history ->
                savedCount to history
            }.collect { (savedCount, history) ->
                setState { copy(isLoading = false, savedCount = savedCount, history = history) }
            }
        }
    }

    override fun onAction(action: SavedRecipesAction) {
        when (action) {
            is SavedRecipesAction.Delete -> delete(action.recipeId)
            is SavedRecipesAction.SelectSection -> setState { copy(section = action.section) }
            SavedRecipesAction.ClearHistory -> clearHistory()
            is SavedRecipesAction.UpdateSearchQuery -> {
                searchQuery.value = action.query
                setState { copy(searchQuery = action.query) }
            }
            SavedRecipesAction.ToggleFavoritesOnly -> {
                val next = !state.value.favoritesOnly
                favoritesOnly.value = next
                setState { copy(favoritesOnly = next) }
            }
            is SavedRecipesAction.ToggleFavorite -> toggleFavorite(action.recipeId, action.isFavorite)
        }
    }

    private fun toggleFavorite(recipeId: String, isFavorite: Boolean) {
        launchCatching(dispatchers.io, onError = { sendEffect(SavedRecipesEffect.FavoriteFailed) }) {
            savedRecipeRepository.setFavorite(recipeId, !isFavorite)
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

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 250L
    }
}
