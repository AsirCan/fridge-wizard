package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.MainActivity
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Geçiş animasyonları eklendikten sonra gezinmenin **hâlâ hedefe vardığını**
 * doğrular (issue #25).
 *
 * Bu testin değeri şurada: `enterTransition`/`popExitTransition` yanlış
 * kurulduğunda uygulama çökmez, ekran sessizce boş kalır ya da eski ekran
 * asılı kalır. Ekran görüntüsü testleri (issue #14) gelene kadar bu davranışı
 * tutan tek ağ budur.
 */
@RunWith(AndroidJUnit4::class)
class NavigationTransitionTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun isDisplayed(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** Bkz. [MainActivityTest]: temiz kurulumda tanıtım ana akışın önünde durur. */
    @Before
    fun skipOnboardingIfShown() {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            isDisplayed("onboarding_skip_button") || isDisplayed("continue_button")
        }
        if (!isDisplayed("onboarding_skip_button")) return

        composeRule.onNodeWithTag("onboarding_skip_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("continue_button") }
    }

    @Test
    fun lateralTabSwitchReachesTheDestination() {
        composeRule.onNodeWithTag("nav_shopping_button").performClick()

        composeRule.waitUntil(timeoutMillis = 10_000) {
            isDisplayed("shopping_empty") || isDisplayed("clear_checked_button")
        }
    }

    @Test
    fun everyTabIsReachableInSequence() {
        // Sekmeler arasında zincirleme geçiş: bir geçiş yarıda kalırsa (ör.
        // exit animasyonu bitmezse) sonraki sekme hiç görünmez.
        listOf("nav_saved_button", "nav_shopping_button", "nav_settings_button", "nav_home_button")
            .forEach { tag ->
                composeRule.onNodeWithTag(tag).performClick()
                composeRule.waitForIdle()
            }

        // Ana ekranın **üstündeki** kart doğrulanır: `continue_button`
        // kaydırılabilir içeriğin altında kaldığı için görünürlük ölçütü
        // olamaz (bkz. MainActivityTest'teki `performScrollTo`).
        composeRule.onNodeWithTag("pantry_entry_card").assertIsDisplayed()
    }

    @Test
    fun fullScreenFlowOpensAndBackReturnsToTheTab() {
        composeRule.onNodeWithTag("pantry_entry_card").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("pantry_name_field") }

        // Akış ekranı yığın hareketiyle açılır; geri onun tersidir. Sekme
        // çubuğu da bu sırada geri gelmeli.
        composeRule.onNodeWithTag("back_button").performClick()

        composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("continue_button") }
        composeRule.onNodeWithTag("nav_home_button").assertIsDisplayed()
    }
}
