package com.fridgewizard.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Gerçek SQLite üzerinde geçmiş prune/upsert SQL'ini doğrular (Faz 6b F2). */
@RunWith(AndroidJUnit4::class)
class RecipeHistoryDaoTest {

    private lateinit var database: FridgeWizardDatabase
    private lateinit var dao: RecipeHistoryDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FridgeWizardDatabase::class.java,
        ).build()
        dao = database.recipeHistoryDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun entity(id: String, generatedAt: Long) = RecipeHistoryEntity(
        id = id,
        payloadJson = """{"id":"$id"}""",
        generatedAtEpochMillis = generatedAt,
    )

    @Test
    fun recordAndPrune_capsAtLimitAndDropsOldest() = runBlocking {
        repeat(21) { index ->
            dao.recordAndPrune(entity("rcp-$index", generatedAt = index.toLong()), keep = 20)
        }

        val rows = dao.observeAll().first()
        assertEquals(20, rows.size)
        assertEquals("rcp-20", rows.first().id)
        assertEquals(0, rows.count { it.id == "rcp-0" })
    }

    @Test
    fun recordAndPrune_upsertsSameIdWithoutDuplicating() = runBlocking {
        dao.recordAndPrune(entity("rcp-1", generatedAt = 1L), keep = 20)
        dao.recordAndPrune(entity("rcp-1", generatedAt = 2L), keep = 20)

        val rows = dao.observeAll().first()
        assertEquals(1, rows.size)
        assertEquals(2L, rows.single().generatedAtEpochMillis)
    }

    @Test
    fun observeAll_ordersNewestFirst() = runBlocking {
        dao.recordAndPrune(entity("rcp-a", generatedAt = 10L), keep = 20)
        dao.recordAndPrune(entity("rcp-b", generatedAt = 30L), keep = 20)
        dao.recordAndPrune(entity("rcp-c", generatedAt = 20L), keep = 20)

        assertEquals(listOf("rcp-b", "rcp-c", "rcp-a"), dao.observeAll().first().map { it.id })
    }

    @Test
    fun clear_removesEverything() = runBlocking {
        dao.recordAndPrune(entity("rcp-1", generatedAt = 1L), keep = 20)
        dao.clear()

        assertEquals(0, dao.observeAll().first().size)
    }
}
