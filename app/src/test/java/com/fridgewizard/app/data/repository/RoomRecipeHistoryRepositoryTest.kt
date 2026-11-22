package com.fridgewizard.app.data.repository

import com.fridgewizard.app.data.local.RecipeHistoryDao
import com.fridgewizard.app.data.local.RecipeHistoryEntity
import com.fridgewizard.app.data.local.RecipeHistoryMapper
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.testing.sampleRecipe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fake DAO, Room'un ürettiği sınıf yerine geçer; @Transaction'lı
 * varsayılan `recordAndPrune` gövdesi gerçek arayüzden miras alınır,
 * böylece upsert+prune bileşimi de bu testlerle doğrulanır.
 */
class RoomRecipeHistoryRepositoryTest {

    private class FakeRecipeHistoryDao : RecipeHistoryDao {
        private val rows = MutableStateFlow<List<RecipeHistoryEntity>>(emptyList())

        override suspend fun upsert(entity: RecipeHistoryEntity) {
            rows.value = rows.value.filterNot { it.id == entity.id } + entity
        }

        override suspend fun pruneToMostRecent(keep: Int) {
            rows.value = rows.value
                .sortedWith(compareByDescending<RecipeHistoryEntity> { it.generatedAtEpochMillis }.thenByDescending { it.id })
                .take(keep)
        }

        override fun observeAll(): Flow<List<RecipeHistoryEntity>> = rows

        override suspend fun deleteById(recipeId: String) {
            rows.value = rows.value.filterNot { it.id == recipeId }
        }

        override suspend fun clear() {
            rows.value = emptyList()
        }

        suspend fun insertRaw(entity: RecipeHistoryEntity) = upsert(entity)
    }

    private val dao = FakeRecipeHistoryDao()
    private var now = 0L
    private val repository = RoomRecipeHistoryRepository(
        dao = dao,
        mapper = RecipeHistoryMapper(),
        clock = { now },
    )

    @Test
    fun `record stores the recipe with the clock timestamp`() = runTest {
        now = 7_000L
        repository.record(sampleRecipe(id = "rcp-1"))

        val history = repository.observeHistory().first()
        assertEquals(1, history.size)
        assertEquals("rcp-1", history.single().recipe.id)
        assertEquals(7_000L, history.single().generatedAtEpochMillis)
    }

    @Test
    fun `history is capped at max entries and drops the oldest`() = runTest {
        repeat(RecipeHistoryRepository.MAX_ENTRIES + 1) { index ->
            now = index.toLong()
            repository.record(sampleRecipe(id = "rcp-$index"))
        }

        val history = repository.observeHistory().first()
        assertEquals(RecipeHistoryRepository.MAX_ENTRIES, history.size)
        // En eski giriş (rcp-0) düşer; en yeni giriş başta gelir.
        assertEquals("rcp-${RecipeHistoryRepository.MAX_ENTRIES}", history.first().recipe.id)
        assertTrue(history.none { it.recipe.id == "rcp-0" })
    }

    @Test
    fun `re-generating the same recipe id updates instead of duplicating`() = runTest {
        now = 1L
        repository.record(sampleRecipe(id = "rcp-1"))
        now = 2L
        repository.record(sampleRecipe(id = "rcp-1"))

        val history = repository.observeHistory().first()
        assertEquals(1, history.size)
        assertEquals(2L, history.single().generatedAtEpochMillis)
    }

    @Test
    fun `entries are ordered newest first`() = runTest {
        now = 10L
        repository.record(sampleRecipe(id = "rcp-old"))
        now = 20L
        repository.record(sampleRecipe(id = "rcp-new"))

        val ids = repository.observeHistory().first().map { it.recipe.id }
        assertEquals(listOf("rcp-new", "rcp-old"), ids)
    }

    @Test
    fun `corrupt rows are skipped instead of failing the whole flow`() = runTest {
        now = 1L
        repository.record(sampleRecipe(id = "rcp-ok"))
        dao.insertRaw(
            RecipeHistoryEntity(id = "rcp-bad", payloadJson = "{corrupt", generatedAtEpochMillis = 2L),
        )

        val history = repository.observeHistory().first()
        assertEquals(listOf("rcp-ok"), history.map { it.recipe.id })
    }

    @Test
    fun `delete removes only the targeted entry`() = runTest {
        now = 1L
        repository.record(sampleRecipe(id = "rcp-1"))
        now = 2L
        repository.record(sampleRecipe(id = "rcp-2"))

        repository.delete("rcp-1")

        assertEquals(listOf("rcp-2"), repository.observeHistory().first().map { it.recipe.id })
    }

    @Test
    fun `clear removes all entries`() = runTest {
        now = 1L
        repository.record(sampleRecipe(id = "rcp-1"))
        repository.clear()

        assertTrue(repository.observeHistory().first().isEmpty())
    }
}
