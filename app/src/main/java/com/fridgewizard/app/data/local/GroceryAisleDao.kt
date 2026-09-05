package com.fridgewizard.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface GroceryAisleDao {

    @Query("SELECT * FROM grocery_aisles ORDER BY ordering ASC, id ASC")
    fun observeAll(): Flow<List<GroceryAisleEntity>>

    @Query("SELECT * FROM grocery_aisles ORDER BY ordering ASC, id ASC")
    suspend fun getAll(): List<GroceryAisleEntity>

    /**
     * Eksik yerleşik reyonları tamamlar; var olanlara **dokunmaz**.
     *
     * `IGNORE`, `REPLACE` değil: `REPLACE` kullanıcının verdiği adı ve sırayı
     * her açılışta silip varsayılana döndürürdü. Bu hâliyle tohumlama
     * fikirsizdir (idempotent) ve hem temiz kurulumda hem yükseltmede aynı
     * kodu kullanır — iki ayrı tohumlama yolu zamanla ayrışırdı.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(aisles: List<GroceryAisleEntity>)

    @Query("UPDATE grocery_aisles SET customName = :name WHERE id = :id")
    suspend fun setCustomName(id: String, name: String?)

    @Query("UPDATE grocery_aisles SET ordering = :ordering WHERE id = :id")
    suspend fun setOrdering(id: String, ordering: Int)

    @Query("DELETE FROM grocery_aisles WHERE id = :id")
    suspend fun deleteById(id: String)

    /** Silinen reyona bağlı kalemleri sözlüğe geri bırakır (yetim kayıt kalmaz). */
    @Query("UPDATE shopping_list_items SET aisleOverride = NULL WHERE aisleOverride = :aisleId")
    suspend fun clearItemsPointingTo(aisleId: String)

    /** Birleştirmede kaynağın kalemlerini hedefe taşır. */
    @Query("UPDATE shopping_list_items SET aisleOverride = :targetId WHERE aisleOverride = :sourceId")
    suspend fun repointItems(sourceId: String, targetId: String)

    /**
     * Sıralamayı tek işlemde yazar.
     *
     * Tek tek yazılsaydı akış her satırda bir kez tetiklenir ve kullanıcı
     * listeyi sürükleme sırasında yarı sıralanmış hâllerde titrerken görürdü.
     */
    @Transaction
    suspend fun applyOrdering(idsInOrder: List<String>) {
        idsInOrder.forEachIndexed { index, id -> setOrdering(id, index) }
    }

    /** Silme ve kalem temizliği bölünmez: yarıda kalırsa yetim kayıt doğardı. */
    @Transaction
    suspend fun deleteAndReleaseItems(aisleId: String) {
        clearItemsPointingTo(aisleId)
        deleteById(aisleId)
    }

    /** Birleştirme de bölünmez: kalemler taşınmadan kaynak silinmemeli. */
    @Transaction
    suspend fun mergeInto(sourceId: String, targetId: String) {
        repointItems(sourceId, targetId)
        deleteById(sourceId)
    }
}
