package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.SavedRecipe
import kotlinx.coroutines.flow.Flow

/**
 * Kaydedilmiş tariflerin çevrimdışı kalıcılık sözleşmesi (ROADMAP 8.2.4).
 * Uygulaması data katmanında Room ile yapılır. Aynı tarif yeniden
 * kaydedildiğinde favori işareti korunur (Faz 6b F3).
 */
interface SavedRecipeRepository {
    fun observeSavedRecipes(): Flow<List<SavedRecipe>>
    suspend fun save(recipe: Recipe)
    suspend fun delete(recipeId: String)
    suspend fun setFavorite(recipeId: String, isFavorite: Boolean)

    /** Tüm kayıtlı tarifleri siler ("tüm verilerimi sil" akışı — issue #18). */
    suspend fun deleteAll()
}
