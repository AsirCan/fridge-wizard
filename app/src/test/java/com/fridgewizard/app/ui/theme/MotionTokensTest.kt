package com.fridgewizard.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hareket sözlüğünün saf kuralları (issue #25).
 *
 * Asıl korunan davranış azaltılmış hareket: bu bir erişilebilirlik gereğidir,
 * cihaz koşusuna bırakılmaz — CI yalnız unit test koşuyor (CLAUDE.md).
 */
class MotionTokensTest {
    @Test
    fun reducedMotionZeroesEveryDuration() {
        val tokens = listOf(
            MotionTokens.DURATION_SHORT_MILLIS,
            MotionTokens.DURATION_MEDIUM_MILLIS,
            MotionTokens.DURATION_SCREEN_MILLIS,
            MotionTokens.DURATION_SCREEN_FADE_OUT_MILLIS,
        )

        tokens.forEach { token ->
            assertEquals(0, MotionTokens.durationMillis(token, reduceMotion = true))
        }
    }

    @Test
    fun normalMotionKeepsTheTokenDuration() {
        assertEquals(
            MotionTokens.DURATION_MEDIUM_MILLIS,
            MotionTokens.durationMillis(MotionTokens.DURATION_MEDIUM_MILLIS, reduceMotion = false),
        )
    }

    @Test
    fun durationsGrowWithTheScaleOfTheChange() {
        // Sözlüğün anlamı sıraya bağlı: bir işaretleme bir ekran geçişinden
        // uzun sürerse arayüz ağır hisseder.
        assertTrue(MotionTokens.DURATION_SHORT_MILLIS < MotionTokens.DURATION_MEDIUM_MILLIS)
        assertTrue(MotionTokens.DURATION_MEDIUM_MILLIS < MotionTokens.DURATION_SCREEN_MILLIS)
    }

    @Test
    fun fadeThroughOutgoingPartFitsInsideTheScreenTransition() {
        // Giden içerik, gelen içerik belirmeden kaybolmalı: pay toplam süreden
        // uzun olsaydı iki ekran üst üste binerdi.
        assertTrue(MotionTokens.DURATION_SCREEN_FADE_OUT_MILLIS < MotionTokens.DURATION_SCREEN_MILLIS)
    }

    @Test
    fun scaleTokensStayBelowTheirRestingValue() {
        // İkisi de "büyüyerek yerine oturma" hareketi kurar; 1f'i geçerlerse
        // giriş tersine döner (küçülerek gelme).
        assertTrue(MotionTokens.FADE_THROUGH_INITIAL_SCALE in 0f..1f)
        assertTrue(MotionTokens.TOGGLE_SQUASH_SCALE in 0f..1f)
    }
}
