package com.fridgewizard.app.presentation.common

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatQuantityTest {

    @Test
    fun `tam sayilar ondaliksiz gosterilir`() {
        assertEquals("2", formatQuantity(2.0, Locale.ENGLISH))
        assertEquals("2", formatQuantity(2.0, Locale.forLanguageTag("tr")))
        assertEquals("150", formatQuantity(150.0, Locale.forLanguageTag("tr")))
    }

    @Test
    fun `ondalik ayrac locale izler`() {
        assertEquals("1.5", formatQuantity(1.5, Locale.ENGLISH))
        assertEquals("1,5", formatQuantity(1.5, Locale.forLanguageTag("tr")))
        assertEquals("0.5", formatQuantity(0.5, Locale.ENGLISH))
        assertEquals("0,5", formatQuantity(0.5, Locale.forLanguageTag("tr")))
    }

    @Test
    fun `uzun ondaliklar en fazla iki basamaga yuvarlanir`() {
        assertEquals("1.33", formatQuantity(4.0 / 3.0, Locale.ENGLISH))
        assertEquals("1,33", formatQuantity(4.0 / 3.0, Locale.forLanguageTag("tr")))
        assertEquals("2.67", formatQuantity(8.0 / 3.0, Locale.ENGLISH))
    }
}
