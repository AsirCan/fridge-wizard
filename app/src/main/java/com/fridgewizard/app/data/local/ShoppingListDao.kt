package com.fridgewizard.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ShoppingListDao {

    /** İşaretlenmemişler önce, ekleniş sırasına göre; işaretliler sona düşer. */
    @Query("SELECT * FROM shopping_list_items ORDER BY isChecked ASC, addedAtEpochMillis ASC")
    fun observeAll(): Flow<List<ShoppingListItemEntity>>

    @Query("SELECT * FROM shopping_list_items")
    suspend fun getAll(): List<ShoppingListItemEntity>

    @Query("DELETE FROM shopping_list_items")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ShoppingListItemEntity>)

    @Query("UPDATE shopping_list_items SET isChecked = :checked WHERE id = :id")
    suspend fun setChecked(id: String, checked: Boolean)

    @Query("DELETE FROM shopping_list_items WHERE id = :id")
    suspend fun deleteById(id: String)

    /** Kullanıcının elle seçtiği reyon; `null` sözlüğe geri döndürür (issue #151). */
    @Query("UPDATE shopping_list_items SET aisleOverride = :aisle WHERE id = :id")
    suspend fun setAisleOverride(id: String, aisle: String?)

    /**
     * Var olan kalemin adını, miktarını ve birimini günceller (issue #239).
     * İşaretli durum (`isChecked`), reyon geçersiz kılması (`aisleOverride`),
     * tarif kaynağı ve eklenme zamanı sorgu dışında bırakılarak korunur.
     */
    @Query("UPDATE shopping_list_items SET name = :name, quantity = :quantity, unit = :unit WHERE id = :id")
    suspend fun updateItem(id: String, name: String, quantity: Double?, unit: String?)

    @Query("DELETE FROM shopping_list_items WHERE isChecked = 1")
    suspend fun deleteChecked()

    /** Birleştirme sonucunu atomik yazar (küçük liste; tam değiştirme yeterli). */
    @Transaction
    suspend fun replaceAll(items: List<ShoppingListItemEntity>) {
        deleteAll()
        insertAll(items)
    }
}
