package com.fridgewizard.app.presentation.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gelen `ACTION_SEND` paylaşım niyeti ayrıştırıcı birim testleri
 * (issue #195, ADR-0014 Karar 7).
 *
 * Saf JVM'de koşar; Android `Intent` stub'larına bağımlılığı yoktur.
 * `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` koşulu cihaz testinde güvenilir
 * biçimde üretilemediği için birincil doğrulama kapısı burasıdır.
 */
class IncomingShareParserTest {

    @Test
    fun `SEND ve text plain ile adresli metin paylasiminda adresi dondurur`() {
        val result = IncomingShareParser.parse(
            action = IncomingShareParser.ACTION_SEND,
            mimeType = IncomingShareParser.MIME_TYPE_TEXT_PLAIN,
            sharedText = "Şu tarife bak https://ornek.com/tarif/mercimek — Afiyet olsun",
            flags = 0,
            isRestoredInstance = false,
        )

        assertNotNull(result)
        assertEquals("https://ornek.com/tarif/mercimek", result!!.sharedUrl)
        assertFalse(result.sharedWithoutUrl)
    }

    @Test
    fun `charset parametreli text plain mime turu kabul edilir`() {
        val acceptedMimes = listOf(
            "text/plain; charset=utf-8",
            "TEXT/PLAIN",
            "Text/Plain; charset=UTF-8",
            "  text/plain ; charset=utf-8 ",
            "text/plain;",
        )

        acceptedMimes.forEach { mime ->
            assertEquals(
                "Geçerli text/plain MIME türü kabul edilmeli: $mime",
                IncomingShare(sharedUrl = "https://ornek.com/tarif/1"),
                IncomingShareParser.parse(
                    action = IncomingShareParser.ACTION_SEND,
                    mimeType = mime,
                    sharedText = "https://ornek.com/tarif/1",
                    flags = 0,
                    isRestoredInstance = false,
                ),
            )
        }
    }

    @Test
    fun `adres icermeyen metin sharedWithoutUrl olarak doner`() {
        val result = IncomingShareParser.parse(
            action = IncomingShareParser.ACTION_SEND,
            mimeType = IncomingShareParser.MIME_TYPE_TEXT_PLAIN,
            sharedText = "Bu metinde hiçbir bağlantı yok",
            flags = 0,
            isRestoredInstance = false,
        )

        assertNotNull(result)
        assertNull(result!!.sharedUrl)
        assertTrue(result.sharedWithoutUrl)
    }

    @Test
    fun `null metin sharedWithoutUrl olarak doner`() {
        val result = IncomingShareParser.parse(
            action = IncomingShareParser.ACTION_SEND,
            mimeType = IncomingShareParser.MIME_TYPE_TEXT_PLAIN,
            sharedText = null,
            flags = 0,
            isRestoredInstance = false,
        )

        assertNotNull(result)
        assertNull(result!!.sharedUrl)
        assertTrue(result.sharedWithoutUrl)
    }

    @Test
    fun `bos veya yalniz bosluk iceren metin sharedWithoutUrl olarak doner`() {
        val result = IncomingShareParser.parse(
            action = IncomingShareParser.ACTION_SEND,
            mimeType = IncomingShareParser.MIME_TYPE_TEXT_PLAIN,
            sharedText = "   \n\t  ",
            flags = 0,
            isRestoredInstance = false,
        )

        assertNotNull(result)
        assertNull(result!!.sharedUrl)
        assertTrue(result.sharedWithoutUrl)
    }

    @Test
    fun `SEND disindaki action degerleri null doner`() {
        val unsupportedActions = listOf(
            null,
            "android.intent.action.MAIN",
            "android.intent.action.VIEW",
            "android.intent.action.SEND_MULTIPLE",
            "",
        )

        unsupportedActions.forEach { action ->
            assertNull(
                "Desteklenmeyen action yok sayılmalı: $action",
                IncomingShareParser.parse(
                    action = action,
                    mimeType = IncomingShareParser.MIME_TYPE_TEXT_PLAIN,
                    sharedText = "https://ornek.com/tarif/1",
                    flags = 0,
                    isRestoredInstance = false,
                ),
            )
        }
    }

    @Test
    fun `text plain disindaki mime turleri null doner`() {
        val unsupportedMimes = listOf(
            null,
            "text/html",
            "text/html; charset=utf-8",
            "text/plainx",
            "text/plainx; charset=utf-8",
            "text/plain/extra",
            "image/png",
            "text/*",
            "*/*",
            "",
            "   ",
        )

        unsupportedMimes.forEach { mime ->
            assertNull(
                "Desteklenmeyen MIME türü yok sayılmalı: $mime",
                IncomingShareParser.parse(
                    action = IncomingShareParser.ACTION_SEND,
                    mimeType = mime,
                    sharedText = "https://ornek.com/tarif/1",
                    flags = 0,
                    isRestoredInstance = false,
                ),
            )
        }
    }

    @Test
    fun `isRestoredInstance true iken paylasim yeniden islenmez`() {
        val result = IncomingShareParser.parse(
            action = IncomingShareParser.ACTION_SEND,
            mimeType = IncomingShareParser.MIME_TYPE_TEXT_PLAIN,
            sharedText = "https://ornek.com/tarif/1",
            flags = 0,
            isRestoredInstance = true,
        )

        assertNull(result)
    }

    @Test
    fun `LAUNCHED_FROM_HISTORY bayragi tek basina null doner`() {
        val result = IncomingShareParser.parse(
            action = IncomingShareParser.ACTION_SEND,
            mimeType = IncomingShareParser.MIME_TYPE_TEXT_PLAIN,
            sharedText = "https://ornek.com/tarif/1",
            flags = IncomingShareParser.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY,
            isRestoredInstance = false,
        )

        assertNull(result)
    }

    @Test
    fun `LAUNCHED_FROM_HISTORY bayragi baska bayrak bitleriyle birlikteyken de null doner`() {
        val flagNewTask = 0x10000000
        val flagBroughtToFront = 0x00400000
        val combinedFlags = flagNewTask or
            flagBroughtToFront or
            IncomingShareParser.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY

        val result = IncomingShareParser.parse(
            action = IncomingShareParser.ACTION_SEND,
            mimeType = IncomingShareParser.MIME_TYPE_TEXT_PLAIN,
            sharedText = "https://ornek.com/tarif/1",
            flags = combinedFlags,
            isRestoredInstance = false,
        )

        assertNull(result)
    }

    @Test
    fun `LAUNCHED_FROM_HISTORY icermeyen diger bayraklarla paylasim normal islenir`() {
        val flagNewTask = 0x10000000
        val flagGrantReadUri = 0x00000001

        val result = IncomingShareParser.parse(
            action = IncomingShareParser.ACTION_SEND,
            mimeType = IncomingShareParser.MIME_TYPE_TEXT_PLAIN,
            sharedText = "https://ornek.com/tarif/1",
            flags = flagNewTask or flagGrantReadUri,
            isRestoredInstance = false,
        )

        assertEquals(IncomingShare(sharedUrl = "https://ornek.com/tarif/1"), result)
    }
}
