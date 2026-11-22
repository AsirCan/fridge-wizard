package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeHistoryEntry
import kotlinx.coroutines.flow.Flow

/**
 * Üretilen tariflerin çevrimdışı geçmişi (Faz 6b F2). Geçmiş, kaydedilmiş
 * tariflerden bağımsızdır: her başarılı üretim otomatik eklenir, kayıt
 * [MAX_ENTRIES] ile sınırlanır ve en eski girişler sessizce düşer.
 */
interface RecipeHistoryRepository {

    /** Girişler üretim zamanına göre en yeniden eskiye sıralı gelir. */
    fun observeHistory(): Flow<List<RecipeHistoryEntry>>

    /** Aynı tarif kimliği yeniden üretilirse giriş güncellenir (mükerrer oluşmaz). */
    suspend fun record(recipe: Recipe)

    /** Tek bir geçmiş girişini kimliğiyle siler (issue #235). */
    suspend fun delete(recipeId: String)

    suspend fun clear()

    companion object {
        /** Geçmişte saklanan azami üretilmiş tarif sayısı. */
        const val MAX_ENTRIES = 20

        /**
         * Silinmeye en fazla bu kadar üretim kala geçmiş kartında uyarı rozeti
         * gösterilir; [MAX_ENTRIES] değerine bağlı tek kaynak sabittir.
         */
        val EXPIRY_WARNING_THRESHOLD: Int = minOf(3, MAX_ENTRIES)

        /**
         * En yeni üretim 1. sırada olacak şekilde 1-tabanlı [oneBasedPosition]
         * konumundan silinmeye kalan üretim sayısını hesaplar.
         *
         * Yalnız `1..EXPIRY_WARNING_THRESHOLD` aralığındaysa sayıyı, eşik
         * dışındaysa `null` döndürür.
         */
        fun remainingGenerationsBeforePruning(oneBasedPosition: Int): Int? {
            if (oneBasedPosition < 1) return null
            val remaining = MAX_ENTRIES - oneBasedPosition + 1
            return remaining.takeIf { it in 1..EXPIRY_WARNING_THRESHOLD }
        }
    }
}
