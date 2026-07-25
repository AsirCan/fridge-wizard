package com.fridgewizard.app.data.repository

import com.fridgewizard.app.data.local.SavedRecipeDao
import com.fridgewizard.app.data.local.SavedRecipeEntity
import com.fridgewizard.app.data.local.SavedRecipeMapper
import com.fridgewizard.app.testing.sampleRecipe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fake DAO, gerçek arayüzün @Transaction'lı varsayılan
 * `upsertPreservingFavorite` gövdesini miras alır; böylece "yeniden
 * kayıt favoriyi ezmez" kuralının bileşimi de burada doğrulanır.
 */
class RoomSavedRecipeRepositoryTest {

    private class FakeSavedRecipeDao : SavedRecipeDao {
        private val rows = MutableStateFlow<List<SavedRecipeEntity>>(emptyList())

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

    @Test
    fun `save exposes the recipe as non favorite by default`() = runTest {
        repository.save(sampleRecipe(id = "rcp-1"))

        val saved = repository.observeSavedRecipes().first().single()
        assertEquals("rcp-1", saved.recipe.id)
        assertFalse(saved.isFavorite)
    }

    @Test
    fun `set favorite is reflected in the observed list`() = runTest {
        repository.save(sampleRecipe(id = "rcp-1"))
        repository.setFavorite("rcp-1", true)

        assertTrue(repository.observeSavedRecipes().first().single().isFavorite)
    }

    @Test
    fun `re-saving the same recipe keeps the favorite flag`() = runTest {
        repository.save(sampleRecipe(id = "rcp-1", title = "İlk sürüm"))
        repository.setFavorite("rcp-1", true)

        now = 99L
        repository.save(sampleRecipe(id = "rcp-1", title = "Güncel sürüm"))

        val saved = repository.observeSavedRecipes().first().single()
        assertEquals("Güncel sürüm", saved.recipe.title)
        assertTrue("favorite flag should survive re-save", saved.isFavorite)
    }

    @Test
    fun `delete removes the row`() = runTest {
        repository.save(sampleRecipe(id = "rcp-1"))
        repository.delete("rcp-1")

        assertTrue(repository.observeSavedRecipes().first().isEmpty())
    }
}
