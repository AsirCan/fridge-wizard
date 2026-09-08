package com.fridgewizard.app.testing

import androidx.paging.PagingData
import com.fridgewizard.app.core.common.SearchText
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.SavedRecipe
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Bellek içi kayıtlı tarif deposu; gerçek uygulama gibi yeniden kayıtta
 * favori işaretini korur. [failOnWrite] kalıcılık hatası simüle eder.
 */
class FakeSavedRecipeRepository : SavedRecipeRepository {

    var failOnWrite: Boolean = false

    private val _saved = MutableStateFlow<List<SavedRecipe>>(emptyList())
    val saved: List<SavedRecipe> get() = _saved.value
    val recipes: List<Recipe> get() = _saved.value.map { it.recipe }

    /**
     * ViewModel'in hangi filtreyle liste istediğini kaydeder. ViewModel'in
     * sorumluluğu debounce + birleştirme + devretmedir; filtrenin kendisi
     * SQL'de koşar ve `SavedRecipePagingDaoTest` ile doğrulanır (issue #34).
     */
    data class PagingRequest(val query: String, val favoritesOnly: Boolean)

    private val _pagingRequests = mutableListOf<PagingRequest>()
    val pagingRequests: List<PagingRequest> get() = _pagingRequests.toList()

    /**
     * Gerçek uygulamada arama ve favori filtresi SQL'de koşar; burada aynı
     * davranış bellek içinde taklit edilir. `SearchText.matches` kullanılır ki
     * fake ile Room aynı katlama kurallarına uysun.
     */
    override fun pagedSavedRecipes(
        query: String,
        favoritesOnly: Boolean,
    ): Flow<PagingData<SavedRecipe>> {
        _pagingRequests += PagingRequest(query, favoritesOnly)
        return _saved.map { all ->
            PagingData.from(
                all.filter { saved ->
                    (!favoritesOnly || saved.isFavorite) &&
                        (query.isBlank() || SearchText.matches(saved.recipe.title, query))
                },
            )
        }
    }

    /** [pagingRequests] üzerinden okunan, son istenen filtre. */
    val lastPagingRequest: PagingRequest? get() = _pagingRequests.lastOrNull()

    /** Fake'in o anki filtreye göre döndüreceği kayıtlar (doğrudan liste). */
    fun filtered(query: String, favoritesOnly: Boolean): List<SavedRecipe> =
        _saved.value.filter { saved ->
            (!favoritesOnly || saved.isFavorite) &&
                (query.isBlank() || SearchText.matches(saved.recipe.title, query))
        }

    override fun observeSavedCount(): Flow<Int> = _saved.map { it.size }

    override fun observeSavedRecipe(recipeId: String): Flow<SavedRecipe?> =
        _saved.map { all -> all.firstOrNull { it.recipe.id == recipeId } }

    override suspend fun save(recipe: Recipe, sourceUrl: String?) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        val existing = _saved.value.firstOrNull { it.recipe.id == recipe.id }
        _saved.value = _saved.value.filterNot { it.recipe.id == recipe.id } +
            SavedRecipe(
                recipe = recipe,
                isFavorite = existing?.isFavorite ?: false,
                sourceUrl = sourceUrl,
            )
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
