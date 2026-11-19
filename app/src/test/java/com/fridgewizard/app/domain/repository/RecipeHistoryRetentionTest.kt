package com.fridgewizard.app.domain.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Geçmiş silinme eşiği ve kalan üretim hesabı birim testleri (issue #203).
 *
 * Tüm eşikler [RecipeHistoryRepository.MAX_ENTRIES] ve
 * [RecipeHistoryRepository.EXPIRY_WARNING_THRESHOLD] sabitlerinden türetilir.
 */
class RecipeHistoryRetentionTest {

    @Test
    fun `esik oncesi sira rozet uretmez, esikten itibaren kalan sayisi doner`() {
        val maxEntries = RecipeHistoryRepository.MAX_ENTRIES
        val threshold = RecipeHistoryRepository.EXPIRY_WARNING_THRESHOLD
        val warningStartPosition = maxEntries - threshold + 1

        // 17. sırada (eşikten bir önce) rozet yok.
        assertNull(RecipeHistoryRepository.remainingGenerationsBeforePruning(warningStartPosition - 1))
        // İlk sırada rozet yok.
        assertNull(RecipeHistoryRepository.remainingGenerationsBeforePruning(1))

        // 18., 19. ve 20. sıralarda sırasıyla 3, 2 ve 1 döner.
        assertEquals(
            threshold,
            RecipeHistoryRepository.remainingGenerationsBeforePruning(warningStartPosition),
        )
        assertEquals(
            2,
            RecipeHistoryRepository.remainingGenerationsBeforePruning(maxEntries - 1),
        )
        assertEquals(
            1,
            RecipeHistoryRepository.remainingGenerationsBeforePruning(maxEntries),
        )
    }

    @Test
    fun `gecersiz veya sinir disi sira numaralari null doner`() {
        assertNull(RecipeHistoryRepository.remainingGenerationsBeforePruning(0))
        assertNull(RecipeHistoryRepository.remainingGenerationsBeforePruning(-3))
        assertNull(
            RecipeHistoryRepository.remainingGenerationsBeforePruning(
                RecipeHistoryRepository.MAX_ENTRIES + 1,
            ),
        )
    }
}
