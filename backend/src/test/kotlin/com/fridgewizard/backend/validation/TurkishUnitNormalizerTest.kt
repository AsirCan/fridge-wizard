package com.fridgewizard.backend.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TurkishUnitNormalizerTest {

    @Test
    fun `normalizes turkish units to canonical strings`() {
        assertEquals("cup", TurkishUnitNormalizer.normalize("su bardağı"))
        assertEquals("tbsp", TurkishUnitNormalizer.normalize("yemek kaşığı"))
        assertEquals("tsp", TurkishUnitNormalizer.normalize("çay kaşığı"))
        assertEquals("clove", TurkishUnitNormalizer.normalize("diş"))
        assertEquals("piece", TurkishUnitNormalizer.normalize("adet"))
        assertEquals("piece", TurkishUnitNormalizer.normalize("tane"))
        assertEquals("g", TurkishUnitNormalizer.normalize("gram"))
        assertEquals("kg", TurkishUnitNormalizer.normalize("kilogram"))
        assertEquals("ml", TurkishUnitNormalizer.normalize("mililitre"))
        assertEquals("l", TurkishUnitNormalizer.normalize("litre"))
    }

    @Test
    fun `returns null for null or blank inputs`() {
        assertNull(TurkishUnitNormalizer.normalize(null))
        assertNull(TurkishUnitNormalizer.normalize("   "))
    }

    @Test
    fun `preserves unknown raw units in lowercase`() {
        assertEquals("tutam", TurkishUnitNormalizer.normalize("tutam"))
    }
}
