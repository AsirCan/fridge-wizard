package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.onboarding.OnboardingPages
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tanıtım sayfaları (issue #22). `OnboardingPages` durumsuzdur: DataStore
 * bayrağından ve gezinme yığınından bağımsız render edilir, böylece test
 * hangi sırayla koştuğundan etkilenmez.
 */
@RunWith(AndroidJUnit4::class)
class OnboardingPagesTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var skipCount = 0
    private var finishCount = 0

    private fun setContent() {
        composeRule.setContent {
            OnboardingPages(
                onSkip = { skipCount++ },
                onFinish = { finishCount++ },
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
    fun nextAdvancesThroughAiAndPrivacyPages() {
        setContent()

        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        waitForTag("onboarding_back_button")
        composeRule.onNodeWithText(string(R.string.onboarding_page2_title)).assertIsDisplayed()

        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        waitForTag("onboarding_start_button")
        composeRule.onNodeWithText(string(R.string.onboarding_page3_title)).assertIsDisplayed()
    }

    /** Son sayfada "Atla" yerini "Başlayalım" düğmesine bırakır. */
    @Test
    fun lastPageReplacesSkipWithStartCta() {
        setContent()

        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        waitForTag("onboarding_back_button")
        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        waitForTag("onboarding_start_button")

        assertEquals(0, tagCount("onboarding_skip_button"))

        composeRule.onNodeWithTag("onboarding_start_button").performClick()

        assertEquals(1, finishCount)
    }

    @Test
    fun skipCompletesOnboardingFromTheFirstPage() {
        setContent()

        composeRule.onNodeWithTag("onboarding_skip_button").performClick()

        assertEquals(1, skipCount)
    }

    /** TalkBack nokta göstergesini tek bir "Sayfa 1 / 3" olarak okur. */
    @Test
    fun pageIndicatorExposesPositionToAccessibility() {
        setContent()

        composeRule
            .onNode(hasContentDescription(string(R.string.onboarding_page_indicator_desc, 1, 3)))
            .assertIsDisplayed()
    }
}
