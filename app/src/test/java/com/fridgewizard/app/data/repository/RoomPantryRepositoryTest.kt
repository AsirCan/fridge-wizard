package com.fridgewizard.app.data.repository

import com.fridgewizard.app.data.local.PantryDao
import com.fridgewizard.app.data.local.PantryItemEntity
import com.fridgewizard.app.domain.model.PantryItem
import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Room tabanlı kiler kalıcılığı (issue #21). */
class RoomPantryRepositoryTest {

    /** DAO sözleşmesinin bellek içi uygulaması; sıralama SQL ile aynı kuraldadır. */
    private class FakePantryDao : PantryDao {
        private val state = MutableStateFlow<List<PantryItemEntity>>(emptyList())

        override fun observeAll(): Flow<List<PantryItemEntity>> = state

        override suspend fun getAll(): List<PantryItemEntity> = state.value

        override suspend fun upsert(item: PantryItemEntity) {
            state.value = state.value.filterNot { it.id == item.id } + item
        }

        override suspend fun deleteById(id: String) {
            state.value = state.value.filterNot { it.id == id }
        }

        override suspend fun deleteAll() {
            state.value = emptyList()
        }
    }

    private val dao = FakePantryDao()
    private val repository = RoomPantryRepository(dao)

    private fun item(
        id: String,
        name: String,
        quantity: Double? = null,
        unit: MeasurementUnit? = null,
        expiryEpochDay: Long? = null,
    ) = PantryItem(
        id = id,
        name = name,
        quantity = quantity,
        unit = unit,
        expiryEpochDay = expiryEpochDay,
        addedAtEpochMillis = 1_000L,
    )

    @Test
    fun `eklenen kalem akista ve anlik okumada gorunur`() = runTest {
        val stored = item("a", "domates", 2.0, MeasurementUnit.PIECE, expiryEpochDay = 20_000L)

        repository.upsert(stored)

        assertEquals(listOf(stored), repository.observeItems().first())
        assertEquals(listOf(stored), repository.getItems())
    }

    @Test
    fun `ayni kimlikle upsert kalemi cogaltmaz`() = runTest {
        repository.upsert(item("a", "domates", 2.0, MeasurementUnit.PIECE))
        repository.upsert(item("a", "domates", 5.0, MeasurementUnit.PIECE))

        val items = repository.observeItems().first()
        assertEquals(1, items.size)
        assertEquals(5.0, items.single().quantity!!, 0.0)
    }

    @Test
    fun `silme yalnizca hedef kalemi kaldirir`() = runTest {
        repository.upsert(item("a", "domates"))
        repository.upsert(item("b", "biber"))

        repository.delete("a")

        assertEquals(listOf("biber"), repository.observeItems().first().map { it.name })
    }

    @Test
    fun `tum verileri sil kileri bosaltir`() = runTest {
        repository.upsert(item("a", "domates"))
        repository.upsert(item("b", "biber"))

        repository.clearAll()

        assertTrue(repository.observeItems().first().isEmpty())
        assertTrue(repository.getItems().isEmpty())
    }

    @Test
    fun `bilinmeyen saklanmis birim okumada null olur`() = runTest {
        dao.upsert(
            PantryItemEntity(
                id = "a",
                name = "un",
                quantity = 1.0,
                unit = "hatali-birim",
                expiryEpochDay = null,
                addedAtEpochMillis = 1_000L,
            ),
        )

        assertNull(repository.observeItems().first().single().unit)
    }
}
