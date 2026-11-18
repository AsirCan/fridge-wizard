package com.fridgewizard.app.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeShareTextTest {

    @Test
    fun `assembles title info description sections and footer with blank lines`() {
        val text = RecipeShareText.build(
            title = "Menemen",
            infoLine = "Porsiyon: 2 · Toplam süre: 25 dk",
            description = "Kahvaltının yıldızı.",
            sections = listOf(
                ShareSection("Elinizdekiler", listOf("• yumurta — 3 adet")),
                ShareSection("Adımlar", listOf("1. Doğrayın.", "2. Pişirin.")),
            ),
            footer = "Buzdolabı Sihirbazı'ndan paylaşıldı",
        )

        assertEquals(
            """
            Menemen
            Porsiyon: 2 · Toplam süre: 25 dk

            Kahvaltının yıldızı.

            Elinizdekiler
            • yumurta — 3 adet

            Adımlar
            1. Doğrayın.
            2. Pişirin.

            Buzdolabı Sihirbazı'ndan paylaşıldı
            """.trimIndent(),
            text,
        )
    }

    @Test
    fun `empty sections are omitted`() {
        val text = RecipeShareText.build(
            title = "Menemen",
            infoLine = "Porsiyon: 2",
            description = null,
            sections = listOf(
                ShareSection("Eksikler", emptyList()),
                ShareSection("Adımlar", listOf("1. Pişirin.")),
            ),
            footer = null,
        )

        assertFalse(text.contains("Eksikler"))
        assertEquals(
            """
            Menemen
            Porsiyon: 2

            Adımlar
            1. Pişirin.
            """.trimIndent(),
            text,
        )
    }

    @Test
    fun `blank description is omitted`() {
        val text = RecipeShareText.build(
            title = "Menemen",
            infoLine = "Porsiyon: 2",
            description = "   ",
            sections = emptyList(),
            footer = null,
        )

        assertEquals("Menemen\nPorsiyon: 2", text)
    }

    @Test
    fun `text never ends with trailing whitespace`() {
        val text = RecipeShareText.build(
            title = "Menemen",
            infoLine = "Porsiyon: 2",
            description = null,
            sections = listOf(ShareSection("Adımlar", listOf("1. Pişirin."))),
            footer = "Alt bilgi",
        )

        assertEquals(text, text.trimEnd())
    }

    @Test
    fun `shareableNote false iken null doner ve not paylasim metninde yer almaz`() {
        val note = shareableNote("Tuzu az, biberi unutma", includeNote = false)
        assertNull(note)

        val text = RecipeShareText.build(
            title = "Annemin mercimeği",
            infoLine = "Porsiyon: 4 · Toplam süre: 30 dk",
            description = null,
            sections = listOf(ShareSection("Adımlar", listOf("1. Pişirin."))),
            footer = "Buzdolabı Sihirbazı'ndan paylaşıldı",
            userNote = note,
            userNoteHeader = "Notun",
        )

        assertFalse(text.contains("Tuzu az"))
        assertFalse(text.contains("Notun"))
    }

    @Test
    fun `shareableNote true iken not footer oncesinde ayri bolum olarak eklenir`() {
        val note = shareableNote("Tuzu az, biberi unutma", includeNote = true)
        assertEquals("Tuzu az, biberi unutma", note)

        val text = RecipeShareText.build(
            title = "Annemin mercimeği",
            infoLine = "Porsiyon: 4 · Toplam süre: 30 dk",
            description = null,
            sections = listOf(ShareSection("Adımlar", listOf("1. Pişirin."))),
            footer = "Buzdolabı Sihirbazı'ndan paylaşıldı",
            userNote = note,
            userNoteHeader = "Notun",
        )

        assertTrue(text.contains("Notun\nTuzu az, biberi unutma"))
        assertEquals(
            """
            Annemin mercimeği
            Porsiyon: 4 · Toplam süre: 30 dk

            Adımlar
            1. Pişirin.

            Notun
            Tuzu az, biberi unutma

            Buzdolabı Sihirbazı'ndan paylaşıldı
            """.trimIndent(),
            text,
        )
    }

    @Test
    fun `bos veya yalniz bosluk not hic bolum uretmez`() {
        assertNull(shareableNote("   ", includeNote = true))
        assertNull(shareableNote("", includeNote = true))

        val withoutNote = RecipeShareText.build(
            title = "Menemen",
            infoLine = "Porsiyon: 2",
            description = null,
            sections = listOf(ShareSection("Adımlar", listOf("1. Pişirin."))),
            footer = "Alt bilgi",
            userNote = null,
            userNoteHeader = "Notun",
        )
        val withBlankNote = RecipeShareText.build(
            title = "Menemen",
            infoLine = "Porsiyon: 2",
            description = null,
            sections = listOf(ShareSection("Adımlar", listOf("1. Pişirin."))),
            footer = "Alt bilgi",
            userNote = "   \n  ",
            userNoteHeader = "Notun",
        )

        assertFalse(withBlankNote.contains("Notun"))
        assertEquals(withoutNote, withBlankNote)
    }
}
