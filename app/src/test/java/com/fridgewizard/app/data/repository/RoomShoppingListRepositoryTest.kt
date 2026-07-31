package com.fridgewizard.app.data.repository

import com.fridgewizard.app.data.local.ShoppingListDao
import com.fridgewizard.app.data.local.ShoppingListItemEntity
import com.fridgewizard.app.data.local.ShoppingListItemMapper
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.domain.model.ShoppingListItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomShoppingListRepositoryTest {

    /** DAO sözleşmesinin bellek içi uygulaması; SQL davranışını taklit eder. */
    private class FakeShoppingListDao : ShoppingListDao {
        private val state = MutableStateFlow<List<ShoppingListItemEntity>>(emptyList())

        override fun observeAll(): Flow<List<ShoppingListItemEntity>> = state

        override suspend fun getAll(): List<ShoppingListItemEntity> = state.value

        override suspend fun deleteAll() {
            state.value = emptyList()
        }

        override suspend fun insertAll(items: List<ShoppingListItemEntity>) {
            val incomingIds = items.map { it.id }.toSet()
            state.value = state.value.filterNot { it.id in incomingIds } + items
        }

        override suspend fun setChecked(id: String, checked: Boolean) {
            state.value = state.value.map { if (it.id == id) it.copy(isChecked = checked) else it }
        }

        override suspend fun deleteById(id: String) {
            state.value = state.value.filterNot { it.id == id }
        }

        override suspend fun deleteChecked() {
            state.value = state.value.filterNot { it.isChecked }
        }
    }

    private val dao = FakeShoppingListDao()
    private val repository = RoomShoppingListRepository(dao, ShoppingListItemMapper())

    private fun item(
        id: String,
        name: String,
        quantity: Double? = null,
        unit: MeasurementUnit? = null,
    ) = ShoppingListItem(
        id = id,
        name = name,
        quantity = quantity,
        unit = unit,
        addedAtEpochMillis = 1_000L,
    )

    @Test
    fun `adding merges same ingredient across mass units`() = runTest {
        repository.addItemsMerging(listOf(item("a", "un", 1.0, MeasurementUnit.KILOGRAM)))
        repository.addItemsMerging(listOf(item("b", "un", 250.0, MeasurementUnit.GRAM)))

        val items = repository.observeItems().first()
        assertEquals(1, items.size)
        assertEquals(1.25, items.single().quantity!!, 0.0001)
        assertEquals(MeasurementUnit.KILOGRAM, items.single().unit)
    }

    @Test
    fun `set checked and clear checked round trip`() = runTest {
        repository.addItemsMerging(listOf(item("a", "domates", 2.0, MeasurementUnit.PIECE)))

        repository.setChecked("a", checked = true)
        assertTrue(repository.observeItems().first().single().isChecked)

        repository.clearChecked()
        assertTrue(repository.observeItems().first().isEmpty())
    }

    @Test
    fun `delete removes only the target item`() = runTest {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "biber")))

        repository.delete("a")

        assertEquals(listOf("biber"), repository.observeItems().first().map { it.name })
    }

    @Test
    fun `mapper drops unknown stored unit instead of guessing`() {
        val mapper = ShoppingListItemMapper()
        val entity = ShoppingListItemEntity(
            id = "a",
            name = "un",
            quantity = 1.0,
            unit = "hatali-birim",
            isChecked = false,
            sourceRecipeTitle = null,
            addedAtEpochMillis = 1_000L,
        )

        assertNull(mapper.toDomain(entity).unit)
    }

    @Test
    fun `mapper round trip preserves all fields`() {
        val mapper = ShoppingListItemMapper()
        val original = ShoppingListItem(
            id = "a",
            name = "zeytinyağı",
            quantity = 2.0,
            unit = MeasurementUnit.TABLESPOON,
            isChecked = true,
            sourceRecipeTitle = "Pratik Tava",
            addedAtEpochMillis = 5_000L,
        )

        assertEquals(original, mapper.toDomain(mapper.toEntity(original)))
    }
}
