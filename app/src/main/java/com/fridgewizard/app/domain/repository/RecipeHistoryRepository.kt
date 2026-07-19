package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeHistoryEntry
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

    suspend fun clear()

    companion object {
        const val MAX_ENTRIES = 20
    }
}
