package com.fridgewizard.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedRecipeDao {

    @Upsert
    suspend fun upsert(entity: SavedRecipeEntity)

    @Query("SELECT * FROM saved_recipes WHERE id = :id")
    suspend fun getById(id: String): SavedRecipeEntity?

    /** Yeniden kaydetme, kullanıcının favori işaretini ezmemelidir (Faz 6b F3). */
    @Transaction
    suspend fun upsertPreservingFavorite(entity: SavedRecipeEntity) {
        val existing = getById(entity.id)
        upsert(if (existing != null) entity.copy(isFavorite = existing.isFavorite) else entity)
    }

    @Query("UPDATE saved_recipes SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean)

    @Query("SELECT * FROM saved_recipes ORDER BY savedAtEpochMillis DESC")
    fun observeAll(): Flow<List<SavedRecipeEntity>>

    @Query("DELETE FROM saved_recipes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM saved_recipes")
    suspend fun deleteAll()
}
