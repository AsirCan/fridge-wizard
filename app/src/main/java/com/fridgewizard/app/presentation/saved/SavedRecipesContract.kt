package com.fridgewizard.app.presentation.saved

import com.fridgewizard.app.core.common.SearchText
import com.fridgewizard.app.domain.model.RecipeHistoryEntry
import com.fridgewizard.app.domain.model.SavedRecipe
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/** Kayıtlı sekmesindeki iki bölüm: kalıcı kayıtlar ve üretim geçmişi (Faz 6b F2). */
enum class SavedSection { SAVED, HISTORY }

/**
 * Kaydedilmiş tarifler + tarif geçmişi ekranının MVI sözleşmesi.
 * Arama ve favori filtresi yalnız görünümü daraltır; [recipes] her zaman
 * depodaki tam listedir (Faz 6b F3).
 */
data class SavedRecipesUiState(
    val isLoading: Boolean = true,
    val recipes: List<SavedRecipe> = emptyList(),
    val searchQuery: String = "",
    val favoritesOnly: Boolean = false,
    val section: SavedSection = SavedSection.SAVED,
    val history: List<RecipeHistoryEntry> = emptyList(),
) : UiState {

    /** Aksan/İ-ı duyarsız arama + favori filtresi uygulanmış görünür liste. */
    val visibleRecipes: List<SavedRecipe>
        get() = recipes.filter { saved ->
            (!favoritesOnly || saved.isFavorite) &&
                (searchQuery.isBlank() || SearchText.matches(saved.recipe.title, searchQuery))
        }
}

sealed interface SavedRecipesAction : UiAction {
    data class Delete(val recipeId: String) : SavedRecipesAction
    data class SelectSection(val section: SavedSection) : SavedRecipesAction
    data object ClearHistory : SavedRecipesAction
    data class UpdateSearchQuery(val query: String) : SavedRecipesAction
    data object ToggleFavoritesOnly : SavedRecipesAction
    data class ToggleFavorite(val recipeId: String) : SavedRecipesAction
}

sealed interface SavedRecipesEffect : UiEffect {
    data object DeleteFailed : SavedRecipesEffect
    data object ClearHistoryFailed : SavedRecipesEffect
    data object FavoriteFailed : SavedRecipesEffect
}
