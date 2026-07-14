package com.fridgewizard.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedRecipeDao {

    @Upsert
    suspend fun upsert(entity: SavedRecipeEntity)

    @Query("SELECT * FROM saved_recipes ORDER BY savedAtEpochMillis DESC")
    fun observeAll(): Flow<List<SavedRecipeEntity>>

    @Query("DELETE FROM saved_recipes WHERE id = :id")
    suspend fun deleteById(id: String)
}
