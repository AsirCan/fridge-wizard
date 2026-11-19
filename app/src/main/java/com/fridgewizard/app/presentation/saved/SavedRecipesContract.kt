package com.fridgewizard.app.presentation.saved

import com.fridgewizard.app.core.model.RecipeHistoryEntry
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/** Kayıtlı sekmesindeki iki bölüm: kalıcı kayıtlar ve üretim geçmişi (Faz 6b F2). */
enum class SavedSection { SAVED, HISTORY }

/**
 * Cihazda tutulan yerel veri sayıları; #104 bulut senkronu bayrağı açıkken
 * yedekleme çerçevesinde gösterilir (issue #203).
 */
data class CloudBackupSummary(
    val savedRecipeCount: Int = 0,
    val pantryItemCount: Int = 0,
    val shoppingItemCount: Int = 0,
)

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
    /**
     * #104 bulut senkronu özellik bayrağı; varsayılan `false`.
     * `false` iken yedekleme yüzeyi hiç oluşturulmaz.
     */
    val isCloudBackupEnabled: Boolean = false,
    /** Yedekleme çerçevesi alt sayfası görünür mü (#104 kapısı arkasında). */
    val showBackupFramingSheet: Boolean = false,
    val backupSummary: CloudBackupSummary = CloudBackupSummary(),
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

    /** #104 yedekleme çerçevesinde "Google ile yedekle" seçildi (issue #203). */
    data object AcceptBackupFraming : SavedRecipesAction

    /** #104 yedekleme çerçevesi kapatıldı veya ertelendi (issue #203). */
    data object DismissBackupFraming : SavedRecipesAction
}

sealed interface SavedRecipesEffect : UiEffect {
    data object DeleteFailed : SavedRecipesEffect
    data object ClearHistoryFailed : SavedRecipesEffect
    data object FavoriteFailed : SavedRecipesEffect

    /** Yedekleme için Hesap ekranına yönlendirir (#104 kapısı arkasında). */
    data object OpenAccount : SavedRecipesEffect
}
