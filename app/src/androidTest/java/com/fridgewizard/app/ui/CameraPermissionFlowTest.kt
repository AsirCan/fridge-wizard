package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.MainActivity
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraPermissionFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun skipOnboardingIfShown() {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            isDisplayed("onboarding_skip_button") || isDisplayed("continue_button")
        }
        if (!isDisplayed("onboarding_skip_button")) return

        composeRule.onNodeWithTag("onboarding_skip_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) { isDisplayed("continue_button") }
    }

    private fun isDisplayed(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun photoPickerButtonIsAlwaysDisplayedInRecognitionScreen() {
        // RecognitionScreen'e gitmek için (örneğin tanıma akışı veya tanıma butonu)
        // Not: Malzemeler ekranından tanıma ekranına geçiş
        if (isDisplayed("recognize_ingredients_button")) {
            composeRule.onNodeWithTag("recognize_ingredients_button").performClick()
        }

        // Photo Picker butonu her zaman mevcut olmalıdır
        composeRule.waitUntil(timeoutMillis = 5_000) {
            isDisplayed("pick_photo_button")
        }
        composeRule.onNodeWithTag("pick_photo_button").assertIsDisplayed()
    }
}
