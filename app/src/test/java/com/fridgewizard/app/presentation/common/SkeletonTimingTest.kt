package com.fridgewizard.app.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Titreşim politikasının aritmetiği (issue #36). Gerçek saat kullanılmaz:
 * "şimdi" testin verdiği değerdir, sonuçlar deterministiktir.
 */
class SkeletonTimingTest {

    @Test
    fun `just shown skeleton must stay for the full minimum`() {
        val remaining = SkeletonTiming.remainingVisibleMillis(
            visibleSinceMillis = 1_000L,
            nowMillis = 1_000L,
        )

        assertEquals(SkeletonTiming.MIN_VISIBLE_MILLIS, remaining)
    }

    @Test
    fun `remaining time shrinks as the skeleton stays on screen`() {
        val remaining = SkeletonTiming.remainingVisibleMillis(
            visibleSinceMillis = 1_000L,
            nowMillis = 1_200L,
        )

        assertEquals(300L, remaining)
    }

    @Test
    fun `no wait once the minimum has elapsed`() {
        val remaining = SkeletonTiming.remainingVisibleMillis(
            visibleSinceMillis = 1_000L,
            nowMillis = 1_500L,
        )

        assertEquals(0L, remaining)
    }

    @Test
    fun `long loading never produces a negative wait`() {
        val remaining = SkeletonTiming.remainingVisibleMillis(
            visibleSinceMillis = 1_000L,
            nowMillis = 60_000L,
        )

        assertEquals(0L, remaining)
    }

    /** Kare saati geri giderse iskelet asılı kalmamalı. */
    @Test
    fun `clock going backwards is clamped to the minimum`() {
        val remaining = SkeletonTiming.remainingVisibleMillis(
            visibleSinceMillis = 5_000L,
            nowMillis = 1_000L,
        )

        assertEquals(SkeletonTiming.MIN_VISIBLE_MILLIS, remaining)
    }

    /** Eşikler ürün kararıdır (issue #36 kabul kriteri); kazara değişmesin. */
    @Test
    fun `policy thresholds are pinned`() {
        assertEquals(300L, SkeletonTiming.APPEAR_DELAY_MILLIS)
        assertEquals(500L, SkeletonTiming.MIN_VISIBLE_MILLIS)
    }
}
