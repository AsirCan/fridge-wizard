package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.core.model.ShoppingListItem
import kotlinx.coroutines.flow.Flow

/**
 * Çevrimdışı alışveriş listesi sözleşmesi (ROADMAP 12.6.4).
 * [addItemsMerging], aynı ad ve birim boyutundaki kalemleri
 * [com.fridgewizard.app.core.model.ShoppingListMerger] kurallarıyla birleştirir.
 */
interface ShoppingListRepository {
    fun observeItems(): Flow<List<ShoppingListItem>>
    suspend fun addItemsMerging(items: List<ShoppingListItem>)
    suspend fun setChecked(itemId: String, checked: Boolean)
    suspend fun delete(itemId: String)
    suspend fun clearChecked()

    /**
     * Kalemin reyonunu kullanıcı kararına sabitler (issue #151).
     * `null` kararı geri alır: reyon yeniden addan türetilir.
     */
    suspend fun setAisleOverride(itemId: String, aisle: GroceryAisle?)

    /** İşaretli/işaretsiz tüm kalemleri siler ("tüm verilerimi sil" akışı — issue #18). */
    suspend fun clearAll()
}
