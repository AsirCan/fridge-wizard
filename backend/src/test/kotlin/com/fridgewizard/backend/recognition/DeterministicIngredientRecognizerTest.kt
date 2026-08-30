package com.fridgewizard.backend.recognition

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Fikstür tanıyıcı (issue #1'den devralındı, issue #3'te kataloğa bağlandı).
 *
 * Fikstür ile gerçek servis **aynı kanonik kimlikleri** üretmezse, istemcide
 * fikstürle çalışan bir kiler eşleştirmesi üretimde sessizce bozulur. Bu
 * testler o bağı koruyor.
 */
class DeterministicIngredientRecognizerTest {

    private val now: Instant = Instant.parse("2026-08-15T12:00:00Z")
    private val recognizer = DeterministicIngredientRecognizer { now }

    @Test
    fun `fikstur kanonik katalog kimliklerini uretir`() = runBlocking {
        val response = recognizer.recognize(RecognitionRequest("aGVsbG8=", "tr"))

        assertEquals(
            listOf("ing-tomato", "ing-egg", "ing-milk", "ing-parsley"),
            response.candidates.map { it.ingredientId },
        )
        assertTrue(
            "fikstur kimlikleri katalogda olmali",
            response.candidates.all { candidate ->
                IngredientCatalog.entries.any { it.id == candidate.ingredientId }
            },
        )
    }

    @Test
    fun `gorunen ad istenen dilde doner`() = runBlocking {
        assertEquals("domates", recognizer.recognize(RecognitionRequest("x", "tr")).candidates.first().displayName)
        assertEquals("tomato", recognizer.recognize(RecognitionRequest("x", "en")).candidates.first().displayName)
    }

    /**
     * Skorlar eşiğin iki yanına dağılmalı; aksi halde fikstür "düşük güvenli
     * sonuç seçili gelmez" kuralını hiç sınamaz (issue #28'in bulduğu kapı
     * körlüğüyle aynı tür sorun).
     */
    @Test
    fun `fikstur esigin iki yanini da kapsar`() = runBlocking {
        val candidates = recognizer.recognize(RecognitionRequest("x", "tr")).candidates

        assertTrue("en az bir dusuk guvenli aday olmali", candidates.any { it.lowConfidence })
        assertTrue("en az bir yuksek guvenli aday olmali", candidates.any { !it.lowConfidence })
    }

    @Test
    fun `saklama beyani ve sema surumu tasinir`() = runBlocking {
        val response = recognizer.recognize(RecognitionRequest("x", "tr"))

        assertEquals("not-stored", response.imageRetention)
        assertEquals(RecognitionSchema.SCHEMA_VERSION, response.schemaVersion)
        assertEquals("ok", response.outcome)
        assertEquals(now.toString(), response.generatedAt)
    }

    @Test
    fun `adaylar dogrulanmis gelmez`() = runBlocking {
        val response = recognizer.recognize(RecognitionRequest("x", "tr"))

        assertTrue(response.candidates.none { it.userVerified })
        assertTrue(response.candidates.all { it.source == "image" })
    }

    @Test
    fun `kategori bilgisi katalogdan gelir`() = runBlocking {
        val response = recognizer.recognize(RecognitionRequest("x", "tr"))

        assertEquals("vegetable", response.candidates[0].category)
        assertEquals("dairy-eggs", response.candidates[1].category)
        assertEquals("herb", response.candidates[3].category)
        assertFalse(response.candidates.any { it.category.isBlank() })
    }
}
