package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.MainActivity
import com.fridgewizard.app.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun localizedAppNameIsDisplayed() {
        val expectedAppName = composeRule.activity.getString(R.string.app_name)

        composeRule.onNodeWithText(expectedAppName).assertIsDisplayed()
    }

    @Test
    fun continueIsDisabledWithoutIngredients() {
        composeRule.onNodeWithTag("continue_button").assertIsNotEnabled()
    }

    /**
     * Uçtan uca akış tarif üretimi için QA mock backend'ine bağlanır; GMD
     * emülatöründe mock kablolanmadığı için orada koşamaz (bkz.
     * [RequiresQaMockBackend]). Yerelde `connectedDebugAndroidTest` ile koşar.
     */
    @RequiresQaMockBackend
    @Test
    fun addIngredientAndGenerateRecipeEndToEnd() {
        composeRule.onNodeWithTag("ingredient_name_input").performTextInput("domates")
        composeRule.onNodeWithTag("add_ingredient_button").performClick()
        // Yeni tasarımda devam butonu kaydırılabilir içeriğin altında kalabilir.
        composeRule.onNodeWithTag("continue_button").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("recipe_content").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("recipe_content").assertIsDisplayed()
        composeRule.onNodeWithTag("save_button").assertIsDisplayed()
    }

    @Test
    fun invalidIngredientNameShowsLocalizedError() {
        val expectedError = composeRule.activity.getString(R.string.input_error_name_required)

        composeRule.onNodeWithTag("add_ingredient_button").performClick()

        composeRule.onNodeWithTag("input_error_text").assertIsDisplayed()
        composeRule.onNodeWithText(expectedError).assertIsDisplayed()
    }
}
