package com.fridgewizard.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.presentation.common.AnimatedItemColumn
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Column tabanlı liste animasyonunun Compose tarafı (issue #25). Sıra
 * aritmetiği `AnimatedListOrderingTest`'te; burada iki davranış korunur:
 *
 * 1. Çıkış animasyonu süren kalem **eninde sonunda** ağaçtan düşer — aksi
 *    halde silinen malzemeler ekranda birikirdi.
 * 2. Azaltılmış harekette kalem **anında** düşer; bekleme kurulmaz.
 */
@RunWith(AndroidJUnit4::class)
class AnimatedItemColumnTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun setContent(reduceMotion: Boolean, items: () -> List<String>) {
        composeRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
                AnimatedItemColumn(items = items(), keyOf = { it }) { item ->
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .testTag("item_$item"),
                    )
                }
            }
        }
    }

    private fun itemCount(item: String): Int =
        composeRule.onAllNodesWithTag("item_$item").fetchSemanticsNodes().size

    @Test
    fun addedItemIsDrawn() {
        var items by mutableStateOf(listOf("a"))
        setContent(reduceMotion = false) { items }

        composeRule.runOnUiThread { items = listOf("a", "b") }

        composeRule.waitUntil(timeoutMillis = 5_000) { itemCount("b") > 0 }
    }

    @Test
    fun removedItemLeavesTheTreeWhenItsExitEnds() {
        var items by mutableStateOf(listOf("a", "b"))
        setContent(reduceMotion = false) { items }
        composeRule.waitUntil(timeoutMillis = 5_000) { itemCount("b") > 0 }

        composeRule.runOnUiThread { items = listOf("a") }

        composeRule.waitUntil(timeoutMillis = 5_000) { itemCount("b") == 0 }
        assertEquals(1, itemCount("a"))
    }

    @Test
    fun reducedMotionRemovesTheItemImmediately() {
        var items by mutableStateOf(listOf("a", "b"))
        setContent(reduceMotion = true) { items }
        composeRule.waitUntil(timeoutMillis = 5_000) { itemCount("b") > 0 }

        composeRule.runOnUiThread { items = listOf("a") }
        composeRule.waitForIdle()

        // Bekleme yok: `waitForIdle` sonrası kalem çoktan gitmiş olmalı.
        assertEquals(0, itemCount("b"))
        assertEquals(1, itemCount("a"))
    }
}
