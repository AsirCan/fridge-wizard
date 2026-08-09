package com.fridgewizard.app.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Çıkış animasyonu süren kalemlerin sırası (issue #25).
 *
 * Kural tek cümlede: **listeden düşen kalem, kaybolana kadar eski yerinde
 * durur.** Sona atılsaydı ortadan silinen bir kalem önce dibe zıplar, sonra
 * kaybolurdu.
 */
class AnimatedListOrderingTest {
    @Test
    fun firstFillReturnsIncomingOrder() {
        assertEquals(
            listOf("a", "b", "c"),
            AnimatedListOrdering.merge(previousOrder = emptyList(), incomingOrder = listOf("a", "b", "c")),
        )
    }

    @Test
    fun withoutRemovalsIncomingOrderWins() {
        // Sıralama değiştiyse (ör. yeniden sıralanan liste) veri kazanır.
        assertEquals(
            listOf("c", "a", "b"),
            AnimatedListOrdering.merge(listOf("a", "b", "c"), listOf("c", "a", "b")),
        )
    }

    @Test
    fun removedItemKeepsItsPlaceUntilItLeaves() {
        assertEquals(
            listOf("a", "b", "c"),
            AnimatedListOrdering.merge(listOf("a", "b", "c"), listOf("a", "c")),
        )
    }

    @Test
    fun removedFirstItemStaysAtTheTop() {
        assertEquals(
            listOf("a", "b", "c"),
            AnimatedListOrdering.merge(listOf("a", "b", "c"), listOf("b", "c")),
        )
    }

    @Test
    fun removedLastItemStaysAtTheBottom() {
        assertEquals(
            listOf("a", "b", "c"),
            AnimatedListOrdering.merge(listOf("a", "b", "c"), listOf("a", "b")),
        )
    }

    @Test
    fun adjacentRemovalsKeepTheirRelativeOrder() {
        // "Hepsini temizle" bu yolu kullanır: dördü birden çıkarken sıra
        // korunmazsa liste gözle görülür biçimde karışır.
        assertEquals(
            listOf("a", "b", "c", "d"),
            AnimatedListOrdering.merge(listOf("a", "b", "c", "d"), listOf("a", "d")),
        )
    }

    @Test
    fun everythingRemovedKeepsTheWholeOrder() {
        assertEquals(
            listOf("a", "b", "c"),
            AnimatedListOrdering.merge(listOf("a", "b", "c"), emptyList()),
        )
    }

    @Test
    fun anItemAddedWhileAnotherLeavesLandsInTheIncomingPosition() {
        assertEquals(
            listOf("a", "b", "yeni"),
            AnimatedListOrdering.merge(listOf("a", "b"), listOf("a", "yeni")),
        )
    }

    @Test
    fun aReturningItemIsNotDuplicated() {
        // Silme geri alınırsa kalem hâlâ çıkış animasyonunda olabilir; iki kez
        // çizilmemeli, aksi halde aynı anahtar iki kere `key()`'e girerdi.
        val merged = AnimatedListOrdering.merge(listOf("a", "b"), listOf("a", "b"))

        assertEquals(listOf("a", "b"), merged)
        assertEquals(merged.size, merged.distinct().size)
    }
}
