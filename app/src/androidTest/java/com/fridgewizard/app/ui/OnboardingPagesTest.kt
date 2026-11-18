package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.onboarding.OnboardingAction
import com.fridgewizard.app.presentation.onboarding.OnboardingPages
import com.fridgewizard.app.presentation.onboarding.OnboardingUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tanıtım sayfaları (issue #22, #199). `OnboardingPages` durumsuzdur: DataStore
 * bayrağından ve gezinme yığınından bağımsız render edilir, böylece test
 * hangi sırayla koştuğundan etkilenmez.
 */
@RunWith(AndroidJUnit4::class)
class OnboardingPagesTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<OnboardingAction>()

    private fun setContent() {
        actions.clear()
        composeRule.setContent {
            OnboardingPages(
                state = OnboardingUiState(),
                onAction = { actions.add(it) },
            )
        }
    }

    private fun string(resId: Int, vararg formatArgs: Any): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resId, *formatArgs)

    private fun tagCount(tag: String): Int =
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) { tagCount(tag) > 0 }
    }

    @Test
    fun firstPageShowsValuePropositionAndSkip() {
        setContent()

        composeRule.onNodeWithTag("onboarding_page_0").assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.onboarding_page1_title)).assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_skip_button").assertIsDisplayed()
        // İlk sayfada geri yok.
        assertEquals(0, tagCount("onboarding_back_button"))
    }

    @Test
    fun nextAdvancesThroughAllFourPages() {
        setContent()

        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        waitForTag("onboarding_back_button")
        composeRule.onNodeWithText(string(R.string.onboarding_page2_title)).assertIsDisplayed()

        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        waitForTag("onboarding_page_2")
        composeRule.onNodeWithText(string(R.string.onboarding_page3_title)).assertIsDisplayed()

        // Eski son sayfa (sayfa 3) artık "İleri" ile 4. sayfaya geçer.
        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        waitForTag("onboarding_continue_defaults_button")
        composeRule.onNodeWithText(string(R.string.onboarding_page4_title)).assertIsDisplayed()
    }

    /** Son sayfada "Atla" görünmeye devam eder ve iki bitirme düğmesi sunulur. */
    @Test
    fun lastPageShowsDefaultsAndFinishActionsWithSkip() {
        setContent()

        repeat(3) {
            composeRule.onNodeWithTag("onboarding_next_button").performClick()
            composeRule.waitForIdle()
        }
        waitForTag("onboarding_continue_defaults_button")

        composeRule.onNodeWithTag("onboarding_skip_button").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_servings_2").assertIsSelected()
        // Giriş teklifi tanıtımdan kaldırıldı (issue #201).
        assertEquals(0, tagCount("onboarding_sign_in_button"))
        assertEquals(0, tagCount("onboarding_sign_in_note"))
        composeRule.onNodeWithTag("onboarding_continue_defaults_button").performClick()

        assertTrue(actions.single() is OnboardingAction.Finish)
    }

    @Test
    fun skipCompletesOnboardingFromTheFirstPage() {
        setContent()

        composeRule.onNodeWithTag("onboarding_skip_button").performClick()

        assertTrue(actions.single() is OnboardingAction.Skip)
    }

    /** TalkBack nokta göstergesini tek bir "Sayfa 1 / 4" olarak okur. */
    @Test
    fun pageIndicatorExposesPositionToAccessibility() {
        setContent()

        composeRule
            .onNode(hasContentDescription(string(R.string.onboarding_page_indicator_desc, 1, 4)))
            .assertIsDisplayed()
    }
}
