package com.fridgewizard.app.data.local

import androidx.paging.PagingSource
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

    /**
     * Liste ekranının pencerelenmiş kaynağı (issue #34). Arama ve favori
     * filtresi SQL'de uygulanır; tablo hiçbir zaman tümüyle belleğe alınmaz.
     *
     * [query] çağıran tarafından [com.fridgewizard.app.core.common.SearchText]
     * ile katlanmış ve `LIKE` jokerleri kaçırılmış olarak gelir; `ESCAPE`
     * olmadan kullanıcının yazdığı `%` tüm listeyi döndürürdü.
     */
    @Query(
        """
        SELECT * FROM saved_recipes
        WHERE (:favoritesOnly = 0 OR isFavorite = 1)
          AND (:query = '' OR searchableText LIKE '%' || :query || '%' ESCAPE '\')
        ORDER BY savedAtEpochMillis DESC
        """,
    )
    fun pagingSource(query: String, favoritesOnly: Boolean): PagingSource<Int, SavedRecipeEntity>

    /**
     * Kayıt sayısı. Liste pencerelendiği için UI "hiç kayıt yok" ile
     * "aramaya sonuç yok" durumlarını tam listeden ayırt edemez; bu sayaç
     * o ayrımı sağlar.
     */
    @Query("SELECT COUNT(*) FROM saved_recipes")
    fun observeCount(): Flow<Int>

    /** Detay ekranı tek satır okur; listeyi tamamen yüklemesine gerek yok. */
    @Query("SELECT * FROM saved_recipes WHERE id = :id")
    fun observeById(id: String): Flow<SavedRecipeEntity?>

    @Query("SELECT * FROM saved_recipes ORDER BY savedAtEpochMillis DESC")
    fun observeAll(): Flow<List<SavedRecipeEntity>>

    @Query("DELETE FROM saved_recipes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM saved_recipes")
    suspend fun deleteAll()
}
