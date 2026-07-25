package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.domain.model.ShoppingListItem
import kotlinx.coroutines.flow.Flow

/**
 * Çevrimdışı alışveriş listesi sözleşmesi (ROADMAP 12.6.4).
 * [addItemsMerging], aynı ad ve birim boyutundaki kalemleri
 * [com.fridgewizard.app.domain.model.ShoppingListMerger] kurallarıyla birleştirir.
 */
interface ShoppingListRepository {
    fun observeItems(): Flow<List<ShoppingListItem>>
    suspend fun addItemsMerging(items: List<ShoppingListItem>)
    suspend fun setChecked(itemId: String, checked: Boolean)
    suspend fun delete(itemId: String)
    suspend fun clearChecked()

    /** İşaretli/işaretsiz tüm kalemleri siler ("tüm verilerimi sil" akışı — issue #18). */
    suspend fun clearAll()
}
