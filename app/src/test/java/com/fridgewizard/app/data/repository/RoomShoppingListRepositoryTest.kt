package com.fridgewizard.app.data.repository

import com.fridgewizard.app.data.local.ShoppingListDao
import com.fridgewizard.app.data.local.ShoppingListItemEntity
import com.fridgewizard.app.data.local.ShoppingListItemMapper
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.core.model.resolveAisleId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

        override suspend fun setAisleOverride(id: String, aisle: String?) {
            state.value = state.value.map { if (it.id == id) it.copy(aisleOverride = aisle) else it }
        }

        override suspend fun updateItem(id: String, name: String, quantity: Double?, unit: String?) {
            state.value = state.value.map {
                if (it.id == id) it.copy(name = name, quantity = quantity, unit = unit) else it
            }
        }

        override suspend fun deleteChecked() {
            state.value = state.value.filterNot { it.isChecked }
        }
    }

    private val dao = FakeShoppingListDao()
    private val repository = RoomShoppingListRepository(dao, ShoppingListItemMapper())

    /** Kullanıcı hiç reyon eklemediğinde geçerli olan kimlikler. */
    private val builtInIds = GroceryAisle.entries.map { it.name }.toSet()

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
            aisleOverrideId = GroceryAisle.DRY_GOODS.name,
        )

        assertEquals(original, mapper.toDomain(mapper.toEntity(original)))
    }

    /**
     * Eşleyici saklanan reyon kimliğini **olduğu gibi** taşır (issue #154).
     *
     * #151'de burada bir enum çözümlemesi vardı ve tanınmayan ad `null`'a
     * düşüyordu. Artık kimlik kullanıcının kendi reyonunu da gösterebiliyor;
     * hangi kimliklerin geçerli olduğunu bilen liste ise veri katmanının bu
     * noktasında yok. Bu yüzden doğrulama aşağı değil **yukarı** taşındı:
     * yetim kimlik `resolveAisleId` ile ekranda sözlüğe geri düşürülüyor.
     */
    @Test
    fun `mapper keeps the stored aisle id and resolves orphans upstream`() {
        val mapper = ShoppingListItemMapper()
        val entity = ShoppingListItemEntity(
            id = "a",
            name = "domates",
            quantity = null,
            unit = null,
            isChecked = false,
            sourceRecipeTitle = null,
            addedAtEpochMillis = 1_000L,
            aisleOverride = "KALDIRILMIS_REYON",
        )

        val domain = mapper.toDomain(entity)
        assertEquals("KALDIRILMIS_REYON", domain.aisleOverrideId)
        assertEquals(GroceryAisle.PRODUCE.name, domain.resolveAisleId(builtInIds))
    }

    @Test
    fun `aisle override round trips through the dao`() = runTest {
        repository.addItemsMerging(listOf(item("a", "domates")))

        repository.setAisleOverride("a", GroceryAisle.OTHER.name)
        assertEquals(GroceryAisle.OTHER.name, repository.observeItems().first().single().rawAisleId)

        repository.setAisleOverride("a", null)
        assertEquals(GroceryAisle.PRODUCE.name, repository.observeItems().first().single().rawAisleId)
    }

    @Test
    fun `updateItem preserves checked state aisle override recipe source and timestamp`() = runTest {
        val original = ShoppingListItem(
            id = "a",
            name = "domates",
            quantity = 2.0,
            unit = MeasurementUnit.PIECE,
            isChecked = true,
            sourceRecipeTitle = "Menemen",
            addedAtEpochMillis = 5_000L,
            aisleOverrideId = GroceryAisle.OTHER.name,
        )
        val untouched = item("b", "ekmek", 1.0, MeasurementUnit.PIECE)
        repository.addItemsMerging(listOf(original, untouched))

        repository.updateItem(
            itemId = "a",
            name = "  çeri domates  ",
            quantity = 500.0,
            unit = MeasurementUnit.GRAM,
        )

        val items = repository.observeItems().first().associateBy { it.id }
        val updated = items.getValue("a")
        assertEquals("çeri domates", updated.name)
        assertEquals(500.0, updated.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.GRAM, updated.unit)
        assertTrue(updated.isChecked)
        assertEquals(GroceryAisle.OTHER.name, updated.aisleOverrideId)
        assertEquals("Menemen", updated.sourceRecipeTitle)
        assertEquals(5_000L, updated.addedAtEpochMillis)
        assertEquals(untouched, items.getValue("b"))
    }

    @Test
    fun `updateItem can clear optional quantity and unit while preserving checked and aisle`() = runTest {
        val original = ShoppingListItem(
            id = "a",
            name = "ekmek",
            quantity = 2.0,
            unit = MeasurementUnit.PIECE,
            isChecked = true,
            addedAtEpochMillis = 2_000L,
            aisleOverrideId = GroceryAisle.BAKERY.name,
        )
        repository.addItemsMerging(listOf(original))

        repository.updateItem(
            itemId = "a",
            name = "tam buğday ekmek",
            quantity = null,
            unit = null,
        )

        val updated = repository.observeItems().first().single()
        assertEquals("tam buğday ekmek", updated.name)
        assertNull(updated.quantity)
        assertNull(updated.unit)
        assertTrue(updated.isChecked)
        assertEquals(GroceryAisle.BAKERY.name, updated.aisleOverrideId)
    }

    @Test
    fun `updateItem merges renamed unchecked item into existing unchecked item`() = runTest {
        repository.addItemsMerging(
            listOf(
                item("a", "Domates", 2.0, MeasurementUnit.PIECE),
                ShoppingListItem(
                    id = "b",
                    name = "Biber",
                    quantity = 1.0,
                    unit = MeasurementUnit.PIECE,
                    addedAtEpochMillis = 2_000L,
                    aisleOverrideId = GroceryAisle.OTHER.name,
                ),
            ),
        )

        repository.updateItem(
            itemId = "b",
            name = "Domates",
            quantity = 1.0,
            unit = MeasurementUnit.PIECE,
        )

        val items = repository.observeItems().first()
        assertEquals(1, items.size)
        val merged = items.single()
        assertEquals("Domates", merged.name)
        assertEquals(3.0, merged.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.PIECE, merged.unit)
        assertFalse(merged.isChecked)
        assertEquals(GroceryAisle.OTHER.name, merged.aisleOverrideId)
    }

    @Test
    fun `updateItem does not merge when colliding item is checked`() = runTest {
        repository.addItemsMerging(
            listOf(
                ShoppingListItem(
                    id = "a",
                    name = "Domates",
                    quantity = 2.0,
                    unit = MeasurementUnit.PIECE,
                    isChecked = true,
                    addedAtEpochMillis = 1_000L,
                ),
                item("b", "Biber", 1.0, MeasurementUnit.PIECE),
            ),
        )

        repository.updateItem(
            itemId = "b",
            name = "Domates",
            quantity = 1.0,
            unit = MeasurementUnit.PIECE,
        )

        val items = repository.observeItems().first()
        assertEquals(2, items.size)
        val checked = items.single { it.isChecked }
        val unchecked = items.single { !it.isChecked }
        assertEquals(2.0, checked.quantity!!, 0.0001)
        assertEquals(1.0, unchecked.quantity!!, 0.0001)
    }
}
