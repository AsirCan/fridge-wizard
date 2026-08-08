package com.fridgewizard.app.data.repository

import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.testing.asSnapshot
import com.fridgewizard.app.core.common.SearchText
import com.fridgewizard.app.data.local.SavedRecipeDao
import com.fridgewizard.app.data.local.SavedRecipeEntity
import com.fridgewizard.app.data.local.SavedRecipeMapper
import com.fridgewizard.app.testing.sampleRecipe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fake DAO, gerçek arayüzün @Transaction'lı varsayılan
 * `upsertPreservingFavorite` gövdesini miras alır; böylece "yeniden
 * kayıt favoriyi ezmez" kuralının bileşimi de burada doğrulanır.
 *
 * Bu test repository'nin **sözleşmesini** doğrular. SQL filtresinin gerçek
 * davranışı (katlama paritesi, `LIKE` kaçışı, sıralama) `SavedRecipePagingDaoTest`
 * içinde gerçek Room üzerinde koşar — burada taklit edilmez.
 */
class RoomSavedRecipeRepositoryTest {

    private class FakeSavedRecipeDao : SavedRecipeDao {
        private val rows = MutableStateFlow<List<SavedRecipeEntity>>(emptyList())

        /** Repository'nin DAO'ya ilettiği ham desen; kaçış testi için tutulur. */
        var lastQuery: String? = null
            private set

        override suspend fun upsert(entity: SavedRecipeEntity) {
            rows.value = rows.value.filterNot { it.id == entity.id } + entity
        }

        override suspend fun getById(id: String): SavedRecipeEntity? =
            rows.value.firstOrNull { it.id == id }

        override suspend fun setFavorite(id: String, isFavorite: Boolean) {
            rows.value = rows.value.map { row ->
                if (row.id == id) row.copy(isFavorite = isFavorite) else row
            }
        }

        override fun pagingSource(
            query: String,
            favoritesOnly: Boolean,
        ): PagingSource<Int, SavedRecipeEntity> {
            lastQuery = query
            val snapshot = rows.value
                .filter { row -> !favoritesOnly || row.isFavorite }
                .filter { row -> query.isEmpty() || row.searchableText.contains(query) }
                .sortedByDescending { it.savedAtEpochMillis }
            return object : PagingSource<Int, SavedRecipeEntity>() {
                override suspend fun load(
                    params: LoadParams<Int>,
                ): LoadResult<Int, SavedRecipeEntity> =
                    LoadResult.Page(data = snapshot, prevKey = null, nextKey = null)

                override fun getRefreshKey(state: PagingState<Int, SavedRecipeEntity>): Int? = null
            }
        }

        override fun observeCount(): Flow<Int> = rows.map { it.size }

        override fun observeById(id: String): Flow<SavedRecipeEntity?> =
            rows.map { all -> all.firstOrNull { it.id == id } }

        override fun observeAll(): Flow<List<SavedRecipeEntity>> = rows

        override suspend fun deleteById(id: String) {
            rows.value = rows.value.filterNot { it.id == id }
        }

        override suspend fun deleteAll() {
            rows.value = emptyList()
        }
    }

    private val dao = FakeSavedRecipeDao()
    private var now = 0L
    private val repository = RoomSavedRecipeRepository(
        dao = dao,
        mapper = SavedRecipeMapper(),
        clock = { now },
    )

    private suspend fun savedRecipes(query: String = "", favoritesOnly: Boolean = false) =
        repository.pagedSavedRecipes(query, favoritesOnly).asSnapshot()

    @Test
    fun `save exposes the recipe as non favorite by default`() = runTest {
        repository.save(sampleRecipe(id = "rcp-1"))

        val saved = savedRecipes().single()
        assertEquals("rcp-1", saved.recipe.id)
        assertFalse(saved.isFavorite)
    }

    @Test
    fun `set favorite is reflected in the paged list`() = runTest {
        repository.save(sampleRecipe(id = "rcp-1"))
        repository.setFavorite("rcp-1", true)

        assertTrue(savedRecipes().single().isFavorite)
    }

    @Test
    fun `re-saving the same recipe keeps the favorite flag`() = runTest {
        repository.save(sampleRecipe(id = "rcp-1", title = "İlk sürüm"))
        repository.setFavorite("rcp-1", true)

        now = 99L
        repository.save(sampleRecipe(id = "rcp-1", title = "Güncel sürüm"))

        val saved = savedRecipes().single()
        assertEquals("Güncel sürüm", saved.recipe.title)
        assertTrue("favorite flag should survive re-save", saved.isFavorite)
    }

    @Test
    fun `delete removes the row`() = runTest {
        repository.save(sampleRecipe(id = "rcp-1"))
        repository.delete("rcp-1")

        assertTrue(savedRecipes().isEmpty())
    }

    @Test
    fun `count reflects stored rows`() = runTest {
        repository.save(sampleRecipe(id = "rcp-1"))
        repository.save(sampleRecipe(id = "rcp-2"))

        assertEquals(2, repository.observeSavedCount().first())
    }

    @Test
    fun `single recipe is observed by id and becomes null after delete`() = runTest {
        repository.save(sampleRecipe(id = "rcp-1", title = "Sütlaç"))

        assertEquals("Sütlaç", repository.observeSavedRecipe("rcp-1").first()?.recipe?.title)

        repository.delete("rcp-1")
        assertEquals(null, repository.observeSavedRecipe("rcp-1").first())
    }

    /**
     * Repository, ham metni DAO'ya iletmeden önce katlar ve `LIKE`
     * jokerlerini kaçırır. Kaçış olmasaydı kullanıcının yazdığı `%` tüm
     * listeyi döndürürdü.
     */
    @Test
    fun `query is folded and like wildcards are escaped before reaching the dao`() = runTest {
        repository.save(sampleRecipe(id = "rcp-1"))

        savedRecipes(query = "  Sütlaç  ")
        assertEquals(SearchText.fold("Sütlaç"), dao.lastQuery)

        savedRecipes(query = "50%")
        assertEquals("50\\%", dao.lastQuery)

        savedRecipes(query = "a_b")
        assertEquals("a\\_b", dao.lastQuery)
    }

    @Test
    fun `blank query means no filter`() = runTest {
        repository.save(sampleRecipe(id = "rcp-1"))

        savedRecipes(query = "   ")

        assertEquals("", dao.lastQuery)
    }
}
