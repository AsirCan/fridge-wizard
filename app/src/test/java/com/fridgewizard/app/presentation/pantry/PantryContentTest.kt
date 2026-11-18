package com.fridgewizard.app.presentation.pantry

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.adaptive.assertNoViolations
import com.fridgewizard.app.adaptive.auditAdaptive
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Kiler ekranının başlangıç bilgi satırı için bileşen, erişilebilirlik ve
 * adaptif düzen testleri (issue #199).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PantryContentTest {

    private fun content(
        state: PantryUiState,
        onAction: (PantryAction) -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                PantryContent(
                    state = state,
                    onAction = onAction,
                    onNavigateBack = {},
                )
            }
        }
    }

    @Test
    fun `bilgi bayragi acik ve kiler doluyken kart gosterilir ve kapatilabilir`() = runComposeUiTest {
        val actions = mutableListOf<PantryAction>()
        setContent(
            content(
                state = PantryUiState(
                    isLoading = false,
                    items = ScreenshotFixtures.pantryItems,
                    isSeedNoticePending = true,
                ),
                onAction = actions::add,
            ),
        )

        onNodeWithTag("pantry_seed_notice").assertIsDisplayed()
        onNodeWithText("Bu malzemeleri başlarken biz ekledik. Sende yoksa sil.").assertIsDisplayed()
        onNode(hasContentDescription("Bilgi notunu kapat")).assertIsDisplayed()

        onNodeWithTag("pantry_seed_notice_dismiss").performClick()

        assertEquals(listOf(PantryAction.DismissSeedNotice), actions)
    }

    @Test
    fun `ingilizce yerelde bilgi karti ingilizce gorunur`() = runComposeUiTest {
        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        setContent(
            content(
                state = PantryUiState(
                    isLoading = false,
                    items = ScreenshotFixtures.pantryItems,
                    isSeedNoticePending = true,
                ),
            ),
        )

        onNodeWithText("We added these when you set up. Delete any you don't have.")
            .assertIsDisplayed()
        onNode(hasContentDescription("Dismiss notice")).assertIsDisplayed()
    }

    @Test
    fun `kiler bosken bilgi bayragi acik olsa bile kart gosterilmez`() = runComposeUiTest {
        setContent(
            content(
                state = PantryUiState(
                    isLoading = false,
                    items = emptyList(),
                    isSeedNoticePending = true,
                ),
            ),
        )

        onNodeWithTag("pantry_empty").assertIsDisplayed()
        assertEquals(0, onAllNodesWithTag("pantry_seed_notice").fetchSemanticsNodes().size)
    }

    @Test
    fun `bilgi karti 200 yazi olceginde erisilebilirlik kapısından gecer`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditScreen {
                PantryContent(
                    state = PantryUiState(
                        isLoading = false,
                        items = ScreenshotFixtures.pantryItems,
                        isSeedNoticePending = true,
                    ),
                    onAction = {},
                    onNavigateBack = {},
                )
            }.assertNoViolations("Kiler — başlangıç bilgi kartı")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `bilgi karti tum pencere matrisinde kirpilmaz`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditAdaptive(
                requiredTags = listOf(
                    "back_button",
                    "pantry_seed_notice",
                    "pantry_seed_notice_dismiss",
                ),
                topLevel = false,
            ) {
                PantryContent(
                    state = PantryUiState(
                        isLoading = false,
                        items = ScreenshotFixtures.pantryItems,
                        isSeedNoticePending = true,
                    ),
                    onAction = {},
                    onNavigateBack = {},
                )
            }.assertNoViolations("Kiler — başlangıç bilgi kartı")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
