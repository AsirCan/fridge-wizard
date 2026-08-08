package com.fridgewizard.shared.measurement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * QA bulgusu regresyonu (TestSprite koşusu №1): Türkçe ölçü birimleri
 * kanonik birimlere normalize edilmelidir.
 *
 * ADR-0006 Karar 3 ile bu test `:shared` modülüne taşındı: tablo artık hem
 * istemcinin hem üretim backend'inin sözleşmesi.
 */
class MeasurementUnitTest {

    @Test
    fun `turkish unit names normalize to canonical units`() {
        assertEquals(MeasurementUnit.CUP, MeasurementUnit.fromRaw("bardak"))
        assertEquals(MeasurementUnit.CUP, MeasurementUnit.fromRaw("su bardağı"))
        assertEquals(MeasurementUnit.TABLESPOON, MeasurementUnit.fromRaw("yemek kaşığı"))
        assertEquals(MeasurementUnit.TEASPOON, MeasurementUnit.fromRaw("çay kaşığı"))
        assertEquals(MeasurementUnit.CLOVE, MeasurementUnit.fromRaw("diş"))
        assertEquals(MeasurementUnit.SLICE, MeasurementUnit.fromRaw("dilim"))
        assertEquals(MeasurementUnit.BUNCH, MeasurementUnit.fromRaw("demet"))
        assertEquals(MeasurementUnit.PIECE, MeasurementUnit.fromRaw("adet"))
    }

    @Test
    fun `canonical names and casing variants resolve`() {
        assertEquals(MeasurementUnit.GRAM, MeasurementUnit.fromRaw("g"))
        assertEquals(MeasurementUnit.KILOGRAM, MeasurementUnit.fromRaw(" KG "))
        assertEquals(MeasurementUnit.CUP, MeasurementUnit.fromRaw("Bardak"))
    }

    @Test
    fun `unknown unit returns null instead of guessing`() {
        assertNull(MeasurementUnit.fromRaw("avuç dolusu"))
        assertNull(MeasurementUnit.fromRaw(""))
    }
}
