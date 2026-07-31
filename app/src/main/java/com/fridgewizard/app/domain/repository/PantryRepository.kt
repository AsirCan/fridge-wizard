package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.domain.model.PantryItem
import kotlinx.coroutines.flow.Flow

/**
 * Kalıcı kiler sözleşmesi (ROADMAP §12a F6, issue #21).
 * Kiler tüketilerek bitmez; kullanıcı silene kadar durur.
 */
interface PantryRepository {
    fun observeItems(): Flow<List<PantryItem>>

    /** Var olan kimliği yeniden yazar; ekleme ve düzenleme aynı yoldan geçer. */
    suspend fun upsert(item: PantryItem)

    suspend fun delete(itemId: String)

    /** Tarif akışında birleştirme için anlık okuma. */
    suspend fun getItems(): List<PantryItem>

    /** "Tüm verilerimi sil" akışı (issue #18). */
    suspend fun clearAll()
}
