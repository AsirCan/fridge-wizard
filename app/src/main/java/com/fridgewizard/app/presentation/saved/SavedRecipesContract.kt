package com.fridgewizard.app.presentation.saved

import com.fridgewizard.app.domain.model.RecipeHistoryEntry
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/** Kayıtlı sekmesindeki iki bölüm: kalıcı kayıtlar ve üretim geçmişi (Faz 6b F2). */
enum class SavedSection { SAVED, HISTORY }

/**
 * Kaydedilmiş tarifler + tarif geçmişi ekranının MVI sözleşmesi.
 *
 * Kayıtlı liste state'te **tutulmaz** (issue #34): pencerelenmiş
 * `PagingData` akışı ayrı bir alandan gelir, arama ve favori filtresi SQL'de
 * uygulanır. State yalnız filtre girdilerini ve listeden bağımsız bilgileri
 * taşır. Geçmiş 20 kayıtla sınırlı olduğu için (RecipeHistoryRepository)
 * pencereleme dışında bırakıldı.
 */
data class SavedRecipesUiState(
    val isLoading: Boolean = true,
    /**
     * Toplam kayıt sayısı. Liste pencerelendiğinden "hiç kayıt yok" ile
     * "aramaya sonuç yok" ayrımı tam listeden yapılamaz; bu sayaç kullanılır.
     */
    val savedCount: Int = 0,
    val searchQuery: String = "",
    val favoritesOnly: Boolean = false,
    val section: SavedSection = SavedSection.SAVED,
    val history: List<RecipeHistoryEntry> = emptyList(),
) : UiState

sealed interface SavedRecipesAction : UiAction {
    data class Delete(val recipeId: String) : SavedRecipesAction
    data class SelectSection(val section: SavedSection) : SavedRecipesAction
    data object ClearHistory : SavedRecipesAction
    data class UpdateSearchQuery(val query: String) : SavedRecipesAction
    data object ToggleFavoritesOnly : SavedRecipesAction

    /**
     * Favori işaretini ters çevirir. Mevcut değer [isFavorite] ile taşınır:
     * liste artık state'te olmadığı için ViewModel onu kendi başına okuyamaz,
     * ama kartı çizen UI değeri zaten elinde tutar.
     */
    data class ToggleFavorite(val recipeId: String, val isFavorite: Boolean) : SavedRecipesAction
}

sealed interface SavedRecipesEffect : UiEffect {
    data object DeleteFailed : SavedRecipesEffect
    data object ClearHistoryFailed : SavedRecipesEffect
    data object FavoriteFailed : SavedRecipesEffect
}
