package com.fridgewizard.app.presentation.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.app.ui.theme.MotionTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * [NeverZeroProgress] bileşeninin birim/arayüz testleri (issue #200).
 *
 * Taban kırpma, semantik `progressBarRangeInfo`, azaltılmış harekette anında
 * oturma ve son düzlükte (`emphasized = true`) kalınlık artışını doğrular.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
class NeverZeroProgressTest {

    @Test
    fun `progress sifirken startFloor gosterilir`() = runComposeUiTest {
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    NeverZeroProgress(
                        progress = 0f,
                        startFloor = 0.12f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("progress"),
                    )
                }
            }
        }

        val rangeInfo = onNodeWithTag("progress")
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.ProgressBarRangeInfo)
        assertNotNull(rangeInfo)
        assertEquals(0.12f, rangeInfo!!.current, 0.001f)
        assertEquals(0f..1f, rangeInfo.range)
    }

    @Test
    fun `progress tabandan buyukse kendi degeri gosterilir ve ustten 1e kirpilir`() = runComposeUiTest {
        var progress by mutableFloatStateOf(0.37f)
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    NeverZeroProgress(
                        progress = progress,
                        startFloor = 0.12f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("progress"),
                    )
                }
            }
        }

        assertEquals(
            0.37f,
            onNodeWithTag("progress").fetchSemanticsNode().progressValue(),
            0.001f,
        )

        progress = 1.4f
        waitForIdle()
        assertEquals(
            1f,
            onNodeWithTag("progress").fetchSemanticsNode().progressValue(),
            0.001f,
        )

        progress = Float.NaN
        waitForIdle()
        assertEquals(
            0.12f,
            onNodeWithTag("progress").fetchSemanticsNode().progressValue(),
            0.001f,
        )
    }

    @Test
    fun `azaltilmis hareket acikken hedef degere aninda oturur`() = runComposeUiTest {
        mainClock.autoAdvance = false
        var progress by mutableFloatStateOf(0.12f)
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    NeverZeroProgress(
                        progress = progress,
                        startFloor = 0.12f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("progress"),
                    )
                }
            }
        }

        assertEquals(0.12f, onNodeWithTag("progress").fetchSemanticsNode().progressValue(), 0.001f)

        Snapshot.withMutableSnapshot { progress = 0.62f }
        // Yalnız recomposition / tek kare çalıştırılır; 250ms token süresi
        // beklenmeden azaltılmış hareket nedeniyle hedefe anında oturmalı.
        waitForIdle()
        mainClock.advanceTimeByFrame()
        assertEquals(0.62f, onNodeWithTag("progress").fetchSemanticsNode().progressValue(), 0.001f)
    }

    @Test
    fun `azaltilmis hareket kapaliyken degisim token suresi boyunca ilerler`() = runComposeUiTest {
        mainClock.autoAdvance = false
        var progress by mutableFloatStateOf(0.12f)
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    NeverZeroProgress(
                        progress = progress,
                        startFloor = 0.12f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("progress"),
                    )
                }
            }
        }

        assertEquals(0.12f, onNodeWithTag("progress").fetchSemanticsNode().progressValue(), 0.001f)

        Snapshot.withMutableSnapshot { progress = 0.62f }
        waitForIdle()
        mainClock.advanceTimeByFrame()
        waitForIdle()
        mainClock.advanceTimeBy(100L)
        val inFlight = onNodeWithTag("progress").fetchSemanticsNode().progressValue()
        assertTrue(
            "Hareket açıkken hedefe bir anda atlamamalı ve ilerlemeye başlamış olmalı ($inFlight)",
            inFlight > 0.12f && inFlight < 0.62f,
        )

        mainClock.advanceTimeBy(MotionTokens.DURATION_MEDIUM_MILLIS.toLong())
        assertEquals(0.62f, onNodeWithTag("progress").fetchSemanticsNode().progressValue(), 0.001f)
    }

    @Test
    fun `emphasized true iken cubuk daha kalin cizilir`() = runComposeUiTest {
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    NeverZeroProgress(
                        progress = 0.37f,
                        startFloor = 0.12f,
                        emphasized = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("normal_progress"),
                    )
                    NeverZeroProgress(
                        progress = 0.75f,
                        startFloor = 0.12f,
                        emphasized = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("emphasized_progress"),
                    )
                }
            }
        }

        val normalHeight = onNodeWithTag("normal_progress").fetchSemanticsNode().size.height
        val emphasizedHeight = onNodeWithTag("emphasized_progress").fetchSemanticsNode().size.height
        assertTrue(
            "Vurgulu çubuk ($emphasizedHeight px) normal çubuktan ($normalHeight px) kalın olmalı",
            emphasizedHeight > normalHeight,
        )
    }

    private fun androidx.compose.ui.semantics.SemanticsNode.progressValue(): Float {
        val rangeInfo: ProgressBarRangeInfo? = config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)
        assertNotNull("progressBarRangeInfo eksik", rangeInfo)
        return rangeInfo!!.current
    }
}
