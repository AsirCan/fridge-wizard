package com.fridgewizard.app.data.local

import com.fridgewizard.app.domain.model.PantryItem
import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Kiler satırı ↔ domain dönüşümü (issue #21). Birim kanonik adıyla saklanır;
 * bilinmeyen ad okurken null'a düşer — veri kaybı yerine "birim belirtilmemiş".
 */
class PantryItemMapperTest {

    private fun item(
        quantity: Double? = 2.0,
        unit: MeasurementUnit? = MeasurementUnit.PIECE,
        expiryEpochDay: Long? = 20_000L,
    ) = PantryItem(
        id = "pantry-1",
        name = "domates",
        quantity = quantity,
        unit = unit,
        expiryEpochDay = expiryEpochDay,
        addedAtEpochMillis = 1_700_000_000_000L,
    )

    @Test
    fun `gidis donus tum alanlari korur`() {
        val original = item()

        assertEquals(original, PantryItemMapper.toDomain(PantryItemMapper.toEntity(original)))
    }

    @Test
    fun `birim kanonik adiyla saklanir`() {
        val entity = PantryItemMapper.toEntity(item(unit = MeasurementUnit.KILOGRAM))

        assertEquals(MeasurementUnit.KILOGRAM.canonical, entity.unit)
    }

    @Test
    fun `istege bagli alanlar null olarak tasinir`() {
        val entity = PantryItemMapper.toEntity(item(quantity = null, unit = null, expiryEpochDay = null))

        assertNull(entity.quantity)
        assertNull(entity.unit)
        assertNull(entity.expiryEpochDay)

        val domain = PantryItemMapper.toDomain(entity)
        assertNull(domain.quantity)
        assertNull(domain.unit)
        assertNull(domain.expiryEpochDay)
    }

    @Test
    fun `bilinmeyen saklanmis birim tahmin edilmez`() {
        val entity = PantryItemEntity(
            id = "pantry-1",
            name = "un",
            quantity = 1.0,
            unit = "hatali-birim",
            expiryEpochDay = null,
            addedAtEpochMillis = 1_000L,
        )

        val domain = PantryItemMapper.toDomain(entity)

        assertNull(domain.unit)
        assertEquals(1.0, domain.quantity!!, 0.0)
        assertEquals("un", domain.name)
    }

    @Test
    fun `saklanmis serbest metin birim kanonige normalize edilir`() {
        val entity = PantryItemEntity(
            id = "pantry-1",
            name = "süt",
            quantity = 1.0,
            unit = "su bardağı",
            expiryEpochDay = null,
            addedAtEpochMillis = 1_000L,
        )

        assertEquals(MeasurementUnit.CUP, PantryItemMapper.toDomain(entity).unit)
    }
}
