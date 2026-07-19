package com.fridgewizard.app.data.image

import com.fridgewizard.app.data.image.AndroidImageEncoder.Companion.computeInSampleSize
import org.junit.Assert.assertEquals
import org.junit.Test

/** Bellek kontrollü decode için ikinin kuvveti örnekleme oranı (ROADMAP 9.3.2). */
class ComputeInSampleSizeTest {

    @Test
    fun `small image is not downsampled`() {
        assertEquals(1, computeInSampleSize(800, 600, 1280))
    }

    @Test
    fun `boundary dimensions are not downsampled`() {
        assertEquals(1, computeInSampleSize(1280, 1280, 1280))
    }

    @Test
    fun `double size image is halved`() {
        assertEquals(2, computeInSampleSize(2560, 1920, 1280))
    }

    @Test
    fun `landscape orientation uses the larger edge`() {
        assertEquals(4, computeInSampleSize(5000, 1000, 1280))
    }

    @Test
    fun `very large image gets a high power of two`() {
        assertEquals(8, computeInSampleSize(10000, 9000, 1280))
    }
}
