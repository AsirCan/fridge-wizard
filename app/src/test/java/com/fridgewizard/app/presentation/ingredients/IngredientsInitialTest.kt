package com.fridgewizard.app.presentation.ingredients

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Malzeme rozeti ilk harfinin yerel ayara ve vekil çiftine dayanıklılığı. */
class IngredientsInitialTest {

    private val turkce = Locale.forLanguageTag("tr-TR")
    private val ingilizce = Locale.forLanguageTag("en-US")

    @Test
    fun `incir Turkce yerelde İ Ingilizce yerelde I olur`() {
        assertEquals("İ", ingredientInitial("incir", turkce))
        assertEquals("I", ingredientInitial("incir", ingilizce))
    }

    @Test
    fun `Turkce ozellikli kucuk harfler dogru buyur`() {
        assertEquals("I", ingredientInitial("ılık", turkce))
        assertEquals("Ş", ingredientInitial("şeker", turkce))
    }

    @Test
    fun `bos veya sadece bosluklu ad rozet uretmez`() {
        assertNull(ingredientInitial("", turkce))
        assertNull(ingredientInitial("   ", turkce))
    }

    @Test
    fun `emoji ile baslayan ad vekil ciftini bozmaz`() {
        val emoji = "🧄"
        assertEquals(emoji, ingredientInitial("$emoji sarımsak", turkce))
    }
}
