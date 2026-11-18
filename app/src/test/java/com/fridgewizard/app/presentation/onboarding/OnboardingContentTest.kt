package com.fridgewizard.app.presentation.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.adaptive.assertNoViolations
import com.fridgewizard.app.adaptive.auditAdaptive
import com.fridgewizard.app.presentation.adaptive.AdaptiveLayout
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Tanıtım ekranının bileşen, erişilebilirlik ve adaptif düzen testleri (issue #199).
 *
 * `OnboardingViewModelTest` iş kurallarını sınar; burada 4. sayfanın UI
 * etkileşimleri, yerelleştirilmiş ad çözümü, TalkBack semantiği (%200 yazı
 * ölçeği dahil) ve 320dp–1280dp pencere matrisi doğrulanır.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnboardingContentTest {

    private fun content(
        state: OnboardingUiState = OnboardingUiState(),
        onAction: (OnboardingAction) -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                OnboardingPages(
                    state = state,
                    onAction = onAction,
                )
            }
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.navigateToDefaultsPage() {
        repeat(3) {
            onNodeWithTag("onboarding_next_button").performClick()
            waitForIdle()
        }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag("onboarding_page_3").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `sayfa 3 ileri dugmesiyle 4 sayfaya gecer ve atla son sayfada da gorunur`() = runComposeUiTest {
        val actions = mutableListOf<OnboardingAction>()
        setContent(content(onAction = actions::add))

        onNode(hasContentDescription("Sayfa 1 / 4")).assertIsDisplayed()

        // 1 -> 2 -> 3
        repeat(2) {
            onNodeWithTag("onboarding_next_button").performClick()
            waitForIdle()
        }
        onNodeWithTag("onboarding_page_2").assertIsDisplayed()
        // Eski son sayfa (sayfa 3) artık "İleri" ile 4. sayfaya geçer.
        onNodeWithTag("onboarding_next_button").assertIsDisplayed().performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag("onboarding_page_3").fetchSemanticsNodes().isNotEmpty()
        }

        onNodeWithTag("onboarding_page_3").assertIsDisplayed()
        onNode(hasContentDescription("Sayfa 4 / 4")).assertIsDisplayed()
        onNodeWithTag("onboarding_skip_button").assertIsDisplayed().performClick()

        assertEquals(
            listOf(OnboardingAction.Skip(listOf("Tuz", "Yağ", "Un", "Yumurta", "Soğan", "Salça"))),
            actions,
        )
    }

    @Test
    fun `dorduncu sayfa varsayilan secimleri gosterir ve aksiyonlari tetikler`() = runComposeUiTest {
        val actions = mutableListOf<OnboardingAction>()
        setContent(
            content(
                state = OnboardingUiState(isSignInAvailable = true),
                onAction = actions::add,
            ),
        )
        navigateToDefaultsPage()

        onNodeWithText("Mutfağını tanıyalım").assertIsDisplayed()
        onNodeWithTag("onboarding_servings_2").assertIsSelected()
        onNodeWithTag("onboarding_servings_4").assertIsNotSelected()
        onNodeWithTag("onboarding_staple_salt").assertIsSelected()
        onNodeWithTag("onboarding_staple_garlic").assertIsNotSelected()
        onNodeWithTag("onboarding_time_30").assertIsSelected()
        onNodeWithTag("onboarding_time_unlimited").assertIsNotSelected()

        // Bölüm başlıkları TalkBack için heading semantiği taşır.
        listOf(
            "Kaç kişilik pişiriyorsun?",
            "Evinde hep bulunanlar",
            "Ne kadar vaktin var?",
        ).forEach { headingText ->
            onNode(
                hasText(headingText) and SemanticsMatcher("isHeading") {
                    it.config.getOrNull(SemanticsProperties.Heading) != null
                },
            ).assertExists()
        }

        onNodeWithTag("onboarding_servings_4").performScrollTo().performClick()
        onNodeWithTag("onboarding_staple_garlic").performScrollTo().performClick()
        onNodeWithTag("onboarding_time_unlimited").performScrollTo().performClick()
        onNodeWithTag("onboarding_continue_defaults_button").performClick()
        onNodeWithTag("onboarding_choose_myself_button").performClick()
        onNodeWithTag("onboarding_sign_in_button").performClick()

        val expectedStaples = listOf("Tuz", "Yağ", "Un", "Yumurta", "Soğan", "Salça")
        assertEquals(
            listOf(
                OnboardingAction.SelectServings(4),
                OnboardingAction.ToggleStaple(PantryStaple.GARLIC),
                OnboardingAction.SelectMaxTime(null),
                OnboardingAction.Finish(expectedStaples),
                OnboardingAction.ChooseMyself,
                OnboardingAction.FinishWithSignIn(expectedStaples),
            ),
            actions,
        )
    }

    @Test
    fun `tamamlanirken cikis dugmeleri devre disi kalir`() = runComposeUiTest {
        setContent(
            content(
                state = OnboardingUiState(isCompleting = true, isSignInAvailable = true),
            ),
        )
        navigateToDefaultsPage()

        onNodeWithTag("onboarding_skip_button").assertIsNotEnabled()
        onNodeWithTag("onboarding_continue_defaults_button").assertIsNotEnabled()
        onNodeWithTag("onboarding_choose_myself_button").assertIsNotEnabled()
        onNodeWithTag("onboarding_sign_in_button").assertIsNotEnabled()
    }

    @Test
    fun `ingilizce yerelde secili kiler adlari ingilizce cozulur`() = runComposeUiTest {
        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        val actions = mutableListOf<OnboardingAction>()
        setContent(content(onAction = actions::add))
        navigateToDefaultsPage()

        onNodeWithText("Let's get to know your kitchen").assertIsDisplayed()
        onNodeWithText("60+ min").performScrollTo().assertIsDisplayed()
        onNodeWithTag("onboarding_continue_defaults_button").performClick()

        assertEquals(
            listOf(
                OnboardingAction.Finish(
                    listOf("Salt", "Oil", "Flour", "Eggs", "Onion", "Tomato paste"),
                ),
            ),
            actions,
        )
    }

    @Test
    fun `dorduncu sayfa 200 yazi olceginde erisilebilirlik kapısından gecer`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditScreen {
                OnboardingPages(
                    state = OnboardingUiState(isSignInAvailable = true),
                    onAction = {},
                    initialPage = 3,
                )
            }.assertNoViolations("Tanıtım — 4. sayfa")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `dorduncu sayfa tum pencere matrisinde kirpilmaz`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditAdaptive(
                requiredTags = listOf(
                    "onboarding_skip_button",
                    "onboarding_page_3",
                    "onboarding_servings_1",
                    "onboarding_servings_2",
                    "onboarding_servings_4",
                    "onboarding_servings_6",
                    "onboarding_staple_salt",
                    "onboarding_staple_black_pepper",
                    "onboarding_time_15",
                    "onboarding_time_unlimited",
                    "onboarding_continue_defaults_button",
                    "onboarding_choose_myself_button",
                    "onboarding_back_button",
                    "onboarding_sign_in_button",
                ),
                topLevel = false,
            ) {
                OnboardingPages(
                    state = OnboardingUiState(isSignInAvailable = true),
                    onAction = {},
                    initialPage = 3,
                )
            }.assertNoViolations("Tanıtım — 4. sayfa")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `genis ekranda tek sutun okunabilir genislikte ortalanir`() = runComposeUiTest {
        RuntimeEnvironment.setQualifiers("tr-rTR-w1280dp-h800dp-xhdpi")
        setContent(content())
        navigateToDefaultsPage()

        val pageNode = onNodeWithTag("onboarding_page_3").fetchSemanticsNode()
        val widthDp = pageNode.boundsInRoot.width / density.density
        assertTrue(
            "Geniş ekranda sayfa içeriği ${AdaptiveLayout.MAX_CONTENT_WIDTH.value}dp sınırını aşmamalı (ölçülen: $widthDp)",
            widthDp <= AdaptiveLayout.MAX_CONTENT_WIDTH.value + 0.5f,
        )
        assertTrue(
            "Geniş ekranda sayfa içeriği yatayda ortalanmalı (sol=${pageNode.boundsInRoot.left})",
            pageNode.boundsInRoot.left > 0f,
        )
    }
}
