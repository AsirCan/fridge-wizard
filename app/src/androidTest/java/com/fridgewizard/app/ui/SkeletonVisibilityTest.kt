package com.fridgewizard.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.presentation.common.rememberSkeletonVisible
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * İskelet görünürlüğünün Compose tarafı (issue #36). Süre aritmetiği
 * `SkeletonTimingTest`'te; burada yalnız iki uç davranış doğrulanır:
 * uzun yüklemede iskelet çıkar, anında biten yüklemede hiç çıkmaz.
 */
@RunWith(AndroidJUnit4::class)
class SkeletonVisibilityTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun setContent(isLoading: () -> Boolean) {
        composeRule.setContent {
            if (rememberSkeletonVisible(isLoading())) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .testTag("skeleton"),
                )
            }
        }
    }

    private fun skeletonCount(): Int =
        composeRule.onAllNodesWithTag("skeleton").fetchSemanticsNodes().size

    @Test
    fun skeletonAppearsWhenLoadingKeepsGoing() {
        setContent { true }

        composeRule.waitUntil(timeoutMillis = 5_000) { skeletonCount() > 0 }
    }

    @Test
    fun skeletonNeverAppearsForAnInstantLoad() {
        var isLoading by mutableStateOf(true)
        setContent { isLoading }

        // Eşik dolmadan yükleme biter: bekleyen görünürlük iptal edilir.
        composeRule.runOnUiThread { isLoading = false }
        composeRule.waitForIdle()

        assertEquals(0, skeletonCount())
    }
}
