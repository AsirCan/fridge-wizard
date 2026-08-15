package com.fridgewizard.app.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTextTest {

    @Test
    fun `folding lowercases and strips diacritics`() {
        assertEquals("sut", SearchText.fold("SÜT"))
        assertEquals("cikolatali", SearchText.fold("Çikolatalı"))
        assertEquals("igde", SearchText.fold("İğde"))
    }

    @Test
    fun `dotted and dotless i are treated the same`() {
        assertTrue(SearchText.matches("İncir Tatlısı", "incir"))
        assertTrue(SearchText.matches("Izgara Köfte", "izgara"))
        assertTrue(SearchText.matches("ızgara balık", "IZGARA"))
    }

    @Test
    fun `accent-insensitive matching works in both directions`() {
        assertTrue(SearchText.matches("Sütlaç", "sutlac"))
        assertTrue(SearchText.matches("Sutlac", "sütlaç"))
        assertTrue(SearchText.matches("Menemen", "MENEMEN"))
    }

    @Test
    fun `substring matching is supported`() {
        assertTrue(SearchText.matches("Fırında Sebzeli Tavuk", "sebze"))
        assertFalse(SearchText.matches("Fırında Sebzeli Tavuk", "balık"))
    }

    @Test
    fun `blank query matches everything`() {
        assertTrue(SearchText.matches("Herhangi bir tarif", ""))
    }
}
