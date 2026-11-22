package com.fridgewizard.app.core.model

import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShoppingListMergerTest {

    private fun item(
        id: String,
        name: String,
        quantity: Double? = null,
        unit: MeasurementUnit? = null,
        isChecked: Boolean = false,
        sourceRecipeTitle: String? = null,
        addedAt: Long = 1_000L,
        aisleOverrideId: String? = null,
    ) = ShoppingListItem(
        id = id,
        name = name,
        quantity = quantity,
        unit = unit,
        isChecked = isChecked,
        sourceRecipeTitle = sourceRecipeTitle,
        addedAtEpochMillis = addedAt,
        aisleOverrideId = aisleOverrideId,
    )

    @Test
    fun `same name and unit quantities are summed`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "domates", 2.0, MeasurementUnit.PIECE)),
            incoming = listOf(item("b", "domates", 3.0, MeasurementUnit.PIECE)),
        )

        assertEquals(1, result.size)
        val merged = result.single()
        assertEquals("a", merged.id)
        assertEquals(5.0, merged.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.PIECE, merged.unit)
    }

    @Test
    fun `name matching is trimmed and case insensitive`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "Domates ")),
            incoming = listOf(item("b", " domates")),
        )

        assertEquals(1, result.size)
        assertEquals("Domates", result.single().name)
    }

    @Test
    fun `kilograms and grams merge into readable mass`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "un", 1.0, MeasurementUnit.KILOGRAM)),
            incoming = listOf(item("b", "un", 250.0, MeasurementUnit.GRAM)),
        )

        val merged = result.single()
        assertEquals(1.25, merged.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.KILOGRAM, merged.unit)
    }

    @Test
    fun `small mass sum stays in grams`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "un", 0.25, MeasurementUnit.KILOGRAM)),
            incoming = listOf(item("b", "un", 250.0, MeasurementUnit.GRAM)),
        )

        val merged = result.single()
        assertEquals(500.0, merged.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.GRAM, merged.unit)
    }

    @Test
    fun `liters and milliliters merge into readable volume`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "süt", 500.0, MeasurementUnit.MILLILITER)),
            incoming = listOf(item("b", "süt", 1.0, MeasurementUnit.LITER)),
        )

        val merged = result.single()
        assertEquals(1.5, merged.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.LITER, merged.unit)
    }

    @Test
    fun `different dimensions are never merged automatically`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "domates", 500.0, MeasurementUnit.GRAM)),
            incoming = listOf(item("b", "domates", 3.0, MeasurementUnit.PIECE)),
        )

        assertEquals(2, result.size)
    }

    @Test
    fun `spoon and cup units merge only with themselves`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "zeytinyağı", 2.0, MeasurementUnit.TABLESPOON)),
            incoming = listOf(
                item("b", "zeytinyağı", 1.0, MeasurementUnit.TABLESPOON),
                item("c", "zeytinyağı", 1.0, MeasurementUnit.TEASPOON),
            ),
        )

        assertEquals(2, result.size)
        val tablespoon = result.first { it.unit == MeasurementUnit.TABLESPOON }
        assertEquals(3.0, tablespoon.quantity!!, 0.0001)
    }

    @Test
    fun `unitless items merge only with unitless items`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "tuz", quantity = null, unit = null)),
            incoming = listOf(
                item("b", "tuz", quantity = null, unit = null),
                item("c", "tuz", 100.0, MeasurementUnit.GRAM),
            ),
        )

        assertEquals(2, result.size)
        val unitless = result.first { it.unit == null }
        assertNull(unitless.quantity)
        assertEquals("a", unitless.id)
    }

    @Test
    fun `null quantity does not erase a known quantity in the same group`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "yumurta", 6.0, MeasurementUnit.PIECE)),
            incoming = listOf(item("b", "yumurta", quantity = null, unit = MeasurementUnit.PIECE)),
        )

        val merged = result.single()
        assertEquals(6.0, merged.quantity!!, 0.0001)
    }

    @Test
    fun `checked items are preserved and never merged into`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "domates", 2.0, MeasurementUnit.PIECE, isChecked = true)),
            incoming = listOf(item("b", "domates", 3.0, MeasurementUnit.PIECE)),
        )

        assertEquals(2, result.size)
        val checked = result.first { it.isChecked }
        assertEquals("a", checked.id)
        assertEquals(2.0, checked.quantity!!, 0.0001)
        val unchecked = result.first { !it.isChecked }
        assertEquals(3.0, unchecked.quantity!!, 0.0001)
    }

    @Test
    fun `source recipe title from existing item wins`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "un", 1.0, MeasurementUnit.KILOGRAM, sourceRecipeTitle = "Kek")),
            incoming = listOf(item("b", "un", 500.0, MeasurementUnit.GRAM, sourceRecipeTitle = "Poğaça")),
        )

        assertEquals("Kek", result.single().sourceRecipeTitle)
    }

    @Test
    fun `incoming items with distinct names stay separate`() {
        val result = ShoppingListMerger.merge(
            existing = emptyList(),
            incoming = listOf(
                item("a", "domates", 2.0, MeasurementUnit.PIECE),
                item("b", "biber", 3.0, MeasurementUnit.PIECE),
            ),
        )

        assertEquals(2, result.size)
        assertTrue(result.none { it.isChecked })
    }

    @Test
    fun `merging within the incoming batch also applies`() {
        val result = ShoppingListMerger.merge(
            existing = emptyList(),
            incoming = listOf(
                item("a", "domates", 2.0, MeasurementUnit.PIECE),
                item("b", "Domates", 1.0, MeasurementUnit.PIECE),
            ),
        )

        assertEquals(1, result.size)
        assertEquals(3.0, result.single().quantity!!, 0.0001)
    }

    @Test
    fun `earliest added timestamp is kept for stable ordering`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "un", 1.0, MeasurementUnit.KILOGRAM, addedAt = 1_000L)),
            incoming = listOf(item("b", "un", 500.0, MeasurementUnit.GRAM, addedAt = 9_000L)),
        )

        assertEquals(1_000L, result.single().addedAtEpochMillis)
    }

    /**
     * Kullanıcının elle seçtiği reyon birleştirmede kaybolmaz (issue #151).
     *
     * Aynı malzeme bir tariften yeniden eklendiğinde kalemler birleşiyor;
     * geçersiz kılma düşseydi kullanıcının düzeltmesi sessizce geri alınır ve
     * kalem yanlış reyonuna dönerdi.
     */
    @Test
    fun `user chosen aisle survives merging`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(
                item("a", "domates", 2.0, MeasurementUnit.PIECE, aisleOverrideId = GroceryAisle.OTHER.name),
            ),
            incoming = listOf(item("b", "domates", 3.0, MeasurementUnit.PIECE)),
        )

        assertEquals(GroceryAisle.OTHER.name, result.single().aisleOverrideId)
        assertEquals(GroceryAisle.OTHER.name, result.single().rawAisleId)
    }

    /** Seçim yoksa birleşen kalem sözlüğe bağlı kalır — uydurma bir reyon üretilmez. */
    @Test
    fun `merged item without an override stays dictionary driven`() {
        val result = ShoppingListMerger.merge(
            existing = listOf(item("a", "domates", 2.0, MeasurementUnit.PIECE)),
            incoming = listOf(item("b", "domates", 3.0, MeasurementUnit.PIECE)),
        )

        assertNull(result.single().aisleOverrideId)
        assertEquals(GroceryAisle.PRODUCE.name, result.single().rawAisleId)
    }

    @Test
    fun `updateAndMerge merges renamed unchecked item into matching unchecked item`() {
        val result = ShoppingListMerger.updateAndMerge(
            existing = listOf(
                item("a", "Domates", 2.0, MeasurementUnit.PIECE),
                item("b", "Biber", 1.0, MeasurementUnit.PIECE, aisleOverrideId = GroceryAisle.OTHER.name),
            ),
            itemId = "b",
            name = "Domates",
            quantity = 1.0,
            unit = MeasurementUnit.PIECE,
        )

        assertEquals(1, result.size)
        val merged = result.single()
        assertEquals("a", merged.id)
        assertEquals("Domates", merged.name)
        assertEquals(3.0, merged.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.PIECE, merged.unit)
        assertFalse(merged.isChecked)
        assertEquals(GroceryAisle.OTHER.name, merged.aisleOverrideId)
    }

    @Test
    fun `updateAndMerge does not merge with checked item in either direction`() {
        // İşaretli Domates varken işaretsiz Biber'i Domates yapmak birleştirmez.
        val withCheckedTarget = ShoppingListMerger.updateAndMerge(
            existing = listOf(
                item("a", "Domates", 2.0, MeasurementUnit.PIECE, isChecked = true),
                item("b", "Biber", 1.0, MeasurementUnit.PIECE),
            ),
            itemId = "b",
            name = "Domates",
            quantity = 1.0,
            unit = MeasurementUnit.PIECE,
        )
        assertEquals(2, withCheckedTarget.size)

        // İşaretli Biber'i işaretsiz Domates adıyla güncellemek de birleştirmez;
        // işaretli durumu ve reyon geçersiz kılması korunur.
        val editingChecked = ShoppingListMerger.updateAndMerge(
            existing = listOf(
                item("a", "Domates", 2.0, MeasurementUnit.PIECE, isChecked = false),
                item(
                    "b",
                    "Biber",
                    1.0,
                    MeasurementUnit.PIECE,
                    isChecked = true,
                    aisleOverrideId = GroceryAisle.OTHER.name,
                ),
            ),
            itemId = "b",
            name = "Domates",
            quantity = 1.0,
            unit = MeasurementUnit.PIECE,
        )
        assertEquals(2, editingChecked.size)
        val editedChecked = editingChecked.single { it.id == "b" }
        assertTrue(editedChecked.isChecked)
        assertEquals("Domates", editedChecked.name)
        assertEquals(GroceryAisle.OTHER.name, editedChecked.aisleOverrideId)
    }
}
