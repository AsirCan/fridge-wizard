package com.fridgewizard.app.presentation.saved

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.model.SavedRecipe
import com.fridgewizard.app.domain.repository.AccountRepository
import com.fridgewizard.app.domain.repository.FeatureFlagRepository
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.account.GoogleSignInAvailability
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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
 * (issue #16, ADR-0014); liste, sayaçlar ve özellik bayrağına bağlı yedekleme
 * çerçevesi zaten Room/DataStore akışlarından yeniden türetilir.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class SavedRecipesViewModel @Inject constructor(
    private val savedRecipeRepository: SavedRecipeRepository,
    private val historyRepository: RecipeHistoryRepository,
    private val pantryRepository: PantryRepository,
    private val shoppingListRepository: ShoppingListRepository,
    private val featureFlags: FeatureFlagRepository,
    private val userPreferences: UserPreferencesRepository,
    private val accountRepository: AccountRepository,
    private val signInAvailability: GoogleSignInAvailability,
    private val dispatchers: DispatcherProvider,
    private val savedState: SavedStateHandle,
) : MviViewModel<SavedRecipesUiState, SavedRecipesAction, SavedRecipesEffect>(
    savedState.restoredSavedRecipesState(),
) {

    private data class BackupUiProjection(
        val enabled: Boolean = false,
        val showSheet: Boolean = false,
        val summary: CloudBackupSummary = CloudBackupSummary(),
    )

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

    /**
     * Geçmişteki hangi tariflerin kalıcı kayıtlarda da bulunduğu (issue #203).
     *
     * Geçmiş en fazla [RecipeHistoryRepository.MAX_ENTRIES] kayıt tutar; her
     * kimlik için tek satırlık akış birleştirilir. Silme rozeti yalnız
     * kaydedilmemiş tariflerde anlamlıdır: kayıtlı bir tarif geçmişten düşse
     * bile kullanıcının kütüphanesinde kalır. Okuma hatasında rozet gösterilir
     * (boş küme), ekran çökmez.
     */
    val savedRecipeIds: Flow<Set<String>> =
        historyRepository.observeHistory()
            .flatMapLatest { history ->
                if (history.isEmpty()) {
                    flowOf(emptySet())
                } else {
                    combine(
                        history.map { entry ->
                            savedRecipeRepository.observeSavedRecipe(entry.recipe.id)
                                .map { saved -> saved != null }
                                .catch { emit(false) }
                        },
                    ) { savedFlags ->
                        history.filterIndexed { index, _ -> savedFlags[index] }
                            .map { it.recipe.id }
                            .toSet()
                    }
                }
            }
            .distinctUntilChanged()
            .catch { emit(emptySet()) }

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

        // #104 bulut senkronu bayrağı kapalıyken yerel kiler/alışveriş sayımları
        // hiç sorgulanmaz ve yedekleme yüzeyi hiç açılmaz (issue #203).
        // Çerçeve yalnız giriş yapılmamışken ve giriş bu sürümde
        // kullanılabiliyorken açılır: girişli kullanıcının yedeği zaten var,
        // girişi olmayan sürümde ise öneri tıklanınca çıkmaza götürürdü.
        viewModelScope.launch(dispatchers.io) {
            featureFlags.isCloudBackupEnabled
                .catch { emit(false) }
                .flatMapLatest { enabled ->
                    if (!enabled) {
                        flowOf(BackupUiProjection(enabled = false))
                    } else {
                        accountRepository.session
                            .catch { emit(null) }
                            .flatMapLatest { session ->
                                if (session != null || !signInAvailability()) {
                                    flowOf(BackupUiProjection(enabled = true))
                                } else {
                                    combine(
                                        savedRecipeRepository.observeSavedCount(),
                                        pantryRepository.observeItems(),
                                        shoppingListRepository.observeItems(),
                                        userPreferences.isBackupPromptDismissed,
                                    ) { savedCount, pantryItems, shoppingItems, dismissed ->
                                        BackupUiProjection(
                                            enabled = true,
                                            showSheet = savedCount > 0 && !dismissed,
                                            summary = CloudBackupSummary(
                                                savedRecipeCount = savedCount,
                                                pantryItemCount = pantryItems.size,
                                                shoppingItemCount = shoppingItems.size,
                                            ),
                                        )
                                    }.catch { emit(BackupUiProjection(enabled = true)) }
                                }
                            }
                    }
                }
                .collect { projection ->
                    setState {
                        copy(
                            isCloudBackupEnabled = projection.enabled,
                            showBackupFramingSheet = projection.showSheet,
                            backupSummary = projection.summary,
                        )
                    }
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
            SavedRecipesAction.AcceptBackupFraming -> {
                dismissBackupFraming()
                sendEffect(SavedRecipesEffect.OpenAccount)
            }
            SavedRecipesAction.DismissBackupFraming -> dismissBackupFraming()
        }
    }

    private fun dismissBackupFraming() {
        setState { copy(showBackupFramingSheet = false) }
        launchCatching(
            dispatchers.io,
            onError = { /* Kalıcılaştırma hatası kayıtlı ekranını bozmaz. */ },
        ) {
            userPreferences.markBackupPromptDismissed()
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
