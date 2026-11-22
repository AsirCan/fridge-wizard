package com.fridgewizard.app.presentation.common

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.A11yAudit
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Ortak [EmptyState] bileşeninin CTA'sız ve CTA'lı durum testleri (issue #239).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EmptyStateTest {

    @Test
    fun `eylemsiz bos durum emoji ve mesaji gosterir dugme cizmez`() = runComposeUiTest {
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    EmptyState(
                        emoji = "🧺",
                        message = "Henüz öğe yok.",
                        messageTestTag = "sample_empty",
                    )
                }
            }
        }

        onNodeWithText("🧺").assertIsDisplayed()
        onNodeWithTag("sample_empty").assertIsDisplayed()
        onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test
    fun `eylemli bos durum en az 48dp CTA gosterir ve geri cagrisini tetikler`() = runComposeUiTest {
        var clickedCount = 0
        var densityPx = 1f

        setContent {
            densityPx = LocalDensity.current.density
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    EmptyState(
                        emoji = "📖",
                        message = "Henüz kayıtlı tarifiniz yok.",
                        messageTestTag = "sample_empty",
                        action = EmptyStateAction(
                            label = "Tarif bul",
                            onClick = { clickedCount++ },
                            testTag = "sample_empty_cta",
                        ),
                    )
                }
            }
        }

        val ctaNode = onNodeWithTag("sample_empty_cta")
            .assertIsDisplayed()
            .fetchSemanticsNode()
        val heightDp = ctaNode.touchBoundsInRoot.height / densityPx
        assertTrue(
            "CTA yüksekliği en az ${A11yAudit.MIN_TOUCH_TARGET_DP}dp olmalı (ölçülen: ${heightDp}dp)",
            heightDp + 0.5f >= A11yAudit.MIN_TOUCH_TARGET_DP,
        )

        onNodeWithTag("sample_empty_cta").performClick()
        assertEquals(1, clickedCount)
    }

    @Test
    fun `eylemli bos durum erisilebilirlik kapisindan gecer`() {
        auditScreen {
            EmptyState(
                emoji = "📖",
                message = "Henüz kayıtlı tarifiniz yok.",
                messageTestTag = "sample_empty",
                action = EmptyStateAction(
                    label = "Tarif bul",
                    onClick = {},
                    testTag = "sample_empty_cta",
                ),
            )
        }.assertNoViolations("Boş durum — CTA'lı")
    }
}
