package com.fridgewizard.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PantryDao {

    /**
     * SKT'si olanlar önce ve en yakın tarih başta; SKT'siz kalemler sona.
     * Amaç, tükenmek üzere olanı kullanıcının ilk görmesi.
     */
    @Query(
        """
        SELECT * FROM pantry_items
        ORDER BY CASE WHEN expiryEpochDay IS NULL THEN 1 ELSE 0 END ASC,
                 expiryEpochDay ASC,
                 addedAtEpochMillis ASC
        """,
    )
    fun observeAll(): Flow<List<PantryItemEntity>>

    @Query("SELECT * FROM pantry_items")
    suspend fun getAll(): List<PantryItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PantryItemEntity)

    @Query("DELETE FROM pantry_items WHERE id = :id")
    suspend fun deleteById(id: String)

    /** "Tüm verilerimi sil" akışı (issue #18). */
    @Query("DELETE FROM pantry_items")
    suspend fun deleteAll()
}
