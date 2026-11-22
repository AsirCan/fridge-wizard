package com.fridgewizard.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RecipeHistoryDao {

    @Upsert
    suspend fun upsert(entity: RecipeHistoryEntity)

    /** Eş zaman damgalarında sıralama kimlikle kararlı hale getirilir. */
    @Query(
        """
        DELETE FROM recipe_history WHERE id NOT IN (
            SELECT id FROM recipe_history
            ORDER BY generatedAtEpochMillis DESC, id DESC
            LIMIT :keep
        )
        """,
    )
    suspend fun pruneToMostRecent(keep: Int)

    @Transaction
    suspend fun recordAndPrune(entity: RecipeHistoryEntity, keep: Int) {
        upsert(entity)
        pruneToMostRecent(keep)
    }

    @Query("SELECT * FROM recipe_history ORDER BY generatedAtEpochMillis DESC, id DESC")
    fun observeAll(): Flow<List<RecipeHistoryEntity>>

    @Query("DELETE FROM recipe_history WHERE id = :recipeId")
    suspend fun deleteById(recipeId: String)

    @Query("DELETE FROM recipe_history")
    suspend fun clear()
}
