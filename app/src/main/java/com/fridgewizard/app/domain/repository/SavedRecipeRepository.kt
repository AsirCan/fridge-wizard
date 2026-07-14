package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.domain.model.Recipe
import kotlinx.coroutines.flow.Flow

/**
 * Kaydedilmiş tariflerin çevrimdışı kalıcılık sözleşmesi (ROADMAP 8.2.4).
 * Uygulaması data katmanında Room ile yapılır.
 */
interface SavedRecipeRepository {
    fun observeSavedRecipes(): Flow<List<Recipe>>
    suspend fun save(recipe: Recipe)
    suspend fun delete(recipeId: String)
}
