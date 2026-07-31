package com.fridgewizard.app.domain.model

import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kilerin tarif akışına katılma kuralları (issue #21). */
class PantryMergerTest {

    private fun pantry(
        id: String,
        name: String,
        quantity: Double? = null,
        unit: MeasurementUnit? = null,
    ) = PantryItem(id = id, name = name, quantity = quantity, unit = unit, addedAtEpochMillis = 0)

    private fun ingredient(name: String, quantity: Double? = null) =
        Ingredient(id = "user-$name", name = name, quantity = quantity)

    @Test
    fun `kiler bos ise liste aynen doner`() {
        val ingredients = listOf(ingredient("domates"))
        assertSame(ingredients, PantryMerger.merge(ingredients, emptyList()))
    }

    @Test
    fun `kilerdeki malzemeler PANTRY kaynagiyla eklenir`() {
        val merged = PantryMerger.merge(
            ingredients = listOf(ingredient("domates")),
            pantryItems = listOf(pantry("p1", "tuz"), pantry("p2", "un", 1.0, MeasurementUnit.KILOGRAM)),
        )

        assertEquals(3, merged.size)
        val fromPantry = merged.filter { it.source == IngredientSource.PANTRY }
        assertEquals(listOf("tuz", "un"), fromPantry.map { it.name })
        assertTrue("kiler kaydi kullanicinin kendi girdisidir", fromPantry.all { it.userVerified })
    }

    @Test
    fun `kullanicinin girdigi malzeme kazanir - kilerden kopya eklenmez`() {
        val userItem = ingredient("domates", quantity = 2.0)
        val merged = PantryMerger.merge(
            ingredients = listOf(userItem),
            pantryItems = listOf(pantry("p1", "domates", 99.0, MeasurementUnit.KILOGRAM)),
        )

        assertEquals(1, merged.size)
        assertEquals(2.0, merged.single().quantity!!, 0.001)
        assertEquals(IngredientSource.USER, merged.single().source)
    }

    @Test
    fun `ad eslesmesi buyuk-kucuk harf ve bosluk duyarsizdir`() {
        val merged = PantryMerger.merge(
            ingredients = listOf(ingredient("Domates")),
            pantryItems = listOf(pantry("p1", "  domates  ")),
        )
        assertEquals(1, merged.size)
    }

    @Test
    fun `kilerin kendi icindeki mukerrerler tek kez eklenir`() {
        val merged = PantryMerger.merge(
            ingredients = emptyList(),
            // Farkli SKT'li iki "un" kaydi olabilir.
            pantryItems = listOf(pantry("p1", "un"), pantry("p2", "UN")),
        )
        assertEquals(1, merged.size)
    }

    @Test
    fun `kilerden gelenler sona eklenir - kullanici sirasi bozulmaz`() {
        val merged = PantryMerger.merge(
            ingredients = listOf(ingredient("domates"), ingredient("yumurta")),
            pantryItems = listOf(pantry("p1", "tuz")),
        )
        assertEquals(listOf("domates", "yumurta", "tuz"), merged.map { it.name })
    }
}
