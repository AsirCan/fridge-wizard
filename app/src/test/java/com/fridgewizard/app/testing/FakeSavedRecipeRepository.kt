package com.fridgewizard.app.testing

import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.SavedRecipe
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Bellek içi kayıtlı tarif deposu; gerçek uygulama gibi yeniden kayıtta
 * favori işaretini korur. [failOnWrite] kalıcılık hatası simüle eder.
 */
class FakeSavedRecipeRepository : SavedRecipeRepository {

    var failOnWrite: Boolean = false

    private val _saved = MutableStateFlow<List<SavedRecipe>>(emptyList())
    val saved: List<SavedRecipe> get() = _saved.value
    val recipes: List<Recipe> get() = _saved.value.map { it.recipe }

    override fun observeSavedRecipes(): Flow<List<SavedRecipe>> = _saved

    override suspend fun save(recipe: Recipe) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        val existing = _saved.value.firstOrNull { it.recipe.id == recipe.id }
        _saved.value = _saved.value.filterNot { it.recipe.id == recipe.id } +
            SavedRecipe(recipe = recipe, isFavorite = existing?.isFavorite ?: false)
    }

    override suspend fun delete(recipeId: String) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _saved.value = _saved.value.filterNot { it.recipe.id == recipeId }
    }

    override suspend fun setFavorite(recipeId: String, isFavorite: Boolean) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _saved.value = _saved.value.map { entry ->
            if (entry.recipe.id == recipeId) entry.copy(isFavorite = isFavorite) else entry
        }
    }

    override suspend fun deleteAll() {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _saved.value = emptyList()
    }
}
