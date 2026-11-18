package com.fridgewizard.app.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.fridgewizard.app.core.common.SearchText
import com.fridgewizard.app.data.local.SavedRecipeDao
import com.fridgewizard.app.data.local.SavedRecipeMapper
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipePersonalization
import com.fridgewizard.app.core.model.SavedRecipe
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomSavedRecipeRepository(
    private val dao: SavedRecipeDao,
    private val mapper: SavedRecipeMapper,
    private val clock: () -> Long = System::currentTimeMillis,
) : SavedRecipeRepository {

    override fun pagedSavedRecipes(
        query: String,
        favoritesOnly: Boolean,
    ): Flow<PagingData<SavedRecipe>> = Pager(
        config = PagingConfig(
            pageSize = PAGE_SIZE,
            // Yer tutucu yok: toplam sayıyı bilmek için ek COUNT sorgusu
            // gerekirdi ve liste kartları sabit yükseklikte değil.
            enablePlaceholders = false,
        ),
        pagingSourceFactory = {
            dao.pagingSource(
                query = query.toSqlPattern(),
                favoritesOnly = favoritesOnly,
            )
        },
    ).flow.map { paging -> paging.map(mapper::toDomain) }

    override fun observeSavedCount(): Flow<Int> = dao.observeCount()

    override fun observeSavedRecipe(recipeId: String): Flow<SavedRecipe?> =
        dao.observeById(recipeId).map { entity -> entity?.let(mapper::toDomain) }

    override suspend fun save(
        recipe: Recipe,
        sourceUrl: String?,
        personalization: RecipePersonalization?,
    ) {
        dao.upsertPreservingFavorite(
            mapper.toEntity(
                recipe = recipe,
                savedAtEpochMillis = clock(),
                sourceUrl = sourceUrl,
                userTitle = personalization?.userTitle,
                userNote = personalization?.userNote,
            ),
        )
    }

    override suspend fun recordCooked(recipeId: String): Int? =
        dao.recordCook(recipeId, atEpochMillis = clock())

    override suspend fun delete(recipeId: String) {
        dao.deleteById(recipeId)
    }

    override suspend fun setFavorite(recipeId: String, isFavorite: Boolean) {
        dao.setFavorite(recipeId, isFavorite)
    }

    override suspend fun deleteAll() {
        dao.deleteAll()
    }

    /**
     * Ham arama metnini DAO'nun beklediği biçime çevirir: `searchableText`
     * kolonuyla aynı katlama, ardından `LIKE` jokerlerinin kaçırılması.
     * Boş/boşluk metin filtresiz demektir (DAO `:query = ''` dalını kullanır).
     */
    private fun String.toSqlPattern(): String =
        if (isBlank()) "" else SearchText.escapeLike(SearchText.fold(trim()))

    private companion object {
        /** Bir ekran ~8 kart gösterir; üç ekranlık pencere akıcı kaydırma verir. */
        const val PAGE_SIZE = 30
    }
}
