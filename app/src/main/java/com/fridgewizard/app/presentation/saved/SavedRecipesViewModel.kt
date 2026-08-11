package com.fridgewizard.app.presentation.saved

import androidx.lifecycle.SavedStateHandle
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
 *
 * Arama metni, favori filtresi ve açık bölüm süreç ölümünden sağ çıkar
 * (issue #16, ADR-0014); liste ile sayaçlar zaten Room'dan yeniden akar.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class SavedRecipesViewModel @Inject constructor(
    private val savedRecipeRepository: SavedRecipeRepository,
    private val historyRepository: RecipeHistoryRepository,
    private val dispatchers: DispatcherProvider,
    private val savedState: SavedStateHandle,
) : MviViewModel<SavedRecipesUiState, SavedRecipesAction, SavedRecipesEffect>(
    savedState.restoredSavedRecipesState(),
) {

    // Pager'ı besleyen akışlar kayıtlı durumdan tohumlanır; aksi halde ekran
    // filtreyi işaretli gösterirken liste filtresiz gelirdi.
    private val searchQuery = MutableStateFlow(state.value.searchQuery)
    private val favoritesOnly = MutableStateFlow(state.value.favoritesOnly)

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

    override fun onStateChanged(state: SavedRecipesUiState) {
        savedState[KEY_SEARCH_QUERY] = state.searchQuery
        savedState[KEY_FAVORITES_ONLY] = state.favoritesOnly
        savedState[KEY_SECTION] = state.section.name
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

private const val KEY_SEARCH_QUERY = "search_query"
private const val KEY_FAVORITES_ONLY = "favorites_only"
private const val KEY_SECTION = "section"

private fun SavedStateHandle.restoredSavedRecipesState(): SavedRecipesUiState =
    SavedRecipesUiState(
        searchQuery = get<String>(KEY_SEARCH_QUERY).orEmpty(),
        favoritesOnly = get<Boolean>(KEY_FAVORITES_ONLY) ?: false,
        section = get<String>(KEY_SECTION)
            ?.let { saved -> SavedSection.entries.firstOrNull { it.name == saved } }
            ?: SavedSection.SAVED,
    )
