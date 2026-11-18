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

    /**
     * Yeniden kaydetme kullanıcının verisini ezmemelidir (Faz 6b F3,
     * issue #202).
     *
     * Korunanlar **her zaman** mevcut satırdan gelir:
     * - `isFavorite` — kullanıcının favori kararı tarifin yeni sürümünden
     *   bağımsızdır.
     * - `cookCount` ve `lastCookedAtEpochMillis` — pişirme geçmişi kaydın
     *   hikâyesidir, üretilen yeni metin o geçmişi sıfırlayamaz.
     *
     * `userTitle`/`userNote` ise **null ise korunur, dolu ise yazılır**.
     * Ayrım gerekli: `null` "bu kayıtta sahiplenme değişikliği yok" demek
     * (ör. otomatik yeniden kaydetme), boşluk metin ise çağıran tarafından
     * [normalizedOrNull] ile `null`'a indirildiği için buraya hiç ulaşmaz —
     * yani kullanıcının adını temizlemesi de `null` olarak gelir ve mevcut
     * değeri korur. Adı silmek isteyen çağıran bunu ayrı bir niyetle
     * belirtmelidir; sessiz bir yeniden kayıt yazılı adı düşürmemeli.
     *
     * `searchableText` bu yüzden **korunan adla** yeniden hesaplanır; yalnız
     * yeni AI başlığı katlansaydı listede görünen kullanıcı adı aramada
     * bulunamazdı.
     */
    @Transaction
    suspend fun upsertPreservingFavorite(entity: SavedRecipeEntity) {
        val existing = getById(entity.id)
        if (existing == null) {
            upsert(entity)
            return
        }

        val userTitle = entity.userTitle ?: existing.userTitle
        upsert(
            entity.copy(
                userTitle = userTitle,
                userNote = entity.userNote ?: existing.userNote,
                isFavorite = existing.isFavorite,
                cookCount = existing.cookCount,
                lastCookedAtEpochMillis = existing.lastCookedAtEpochMillis,
                searchableText = searchableTextOf(entity.title, userTitle),
            ),
        )
    }

    /**
     * Sayaç ve zaman damgası tek ifadede artırılır; okuma ile yazma arasına
     * başka bir pişirme girmemeli. Etkilenen satır `0` ise kayıt yoktur.
     */
    @Query(
        """
        UPDATE saved_recipes
        SET cookCount = cookCount + 1, lastCookedAtEpochMillis = :atEpochMillis
        WHERE id = :id
        """,
    )
    suspend fun incrementCookCount(id: String, atEpochMillis: Long): Int

    /** [incrementCookCount] sonrası yeni değeri okur; kayıt yoksa `null`. */
    @Query("SELECT cookCount FROM saved_recipes WHERE id = :id")
    suspend fun getCookCount(id: String): Int?

    /**
     * Pişirme kaydı: sayaç artırılır ve **yeni** değer döner; tarif kayıtlı
     * değilse `null`. İki adım tek transaction'da çünkü arada silinen bir
     * satır, artırma başarılı olsa bile okumada `null` üretirdi.
     */
    @Transaction
    suspend fun recordCook(id: String, atEpochMillis: Long): Int? {
        val updated = incrementCookCount(id, atEpochMillis)
        return if (updated == 0) null else getCookCount(id)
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
