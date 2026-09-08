package com.fridgewizard.app.domain.repository

import androidx.paging.PagingData
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.SavedRecipe
import kotlinx.coroutines.flow.Flow

/**
 * Kaydedilmiş tariflerin çevrimdışı kalıcılık sözleşmesi (ROADMAP 8.2.4).
 * Uygulaması data katmanında Room ile yapılır. Aynı tarif yeniden
 * kaydedildiğinde favori işareti korunur (Faz 6b F3).
 *
 * Liste [PagingData] ile pencerelenir (issue #34): kayıtlı tarifler sınırsız
 * büyüyebildiği için tam liste hiçbir zaman belleğe alınmaz. `PagingData`
 * domain arayüzünde görünür; `paging-common` saf Kotlin'dir ve Android
 * bağımlılığı taşımaz, referans mimariler (Tivi, Now in Android) de aynı
 * sınırı çizer.
 */
interface SavedRecipeRepository {

    /**
     * Arama ve favori filtresi **SQL'de** uygulanmış, pencerelenmiş liste.
     * [query] ham kullanıcı metnidir; katlama ve `LIKE` kaçışı uygulamada
     * yapılır.
     */
    fun pagedSavedRecipes(query: String, favoritesOnly: Boolean): Flow<PagingData<SavedRecipe>>

    /**
     * Toplam kayıt sayısı. Liste pencerelendiği için "hiç kayıt yok" ile
     * "aramaya sonuç yok" ayrımı tam listeden yapılamaz.
     */
    fun observeSavedCount(): Flow<Int>

    /** Detay ekranının tek satırlık kaynağı; kayıt silinirse `null` yayar. */
    fun observeSavedRecipe(recipeId: String): Flow<SavedRecipe?>

    /**
     * [sourceUrl] yalnız **içe aktarılan** tariflerde dolu (issue #150):
     * kullanıcı kaydettiği tarifin nereden geldiğini görebilmeli. Üretilen
     * tariflerde `null` ve varsayılan da o — çağıranların çoğu bu alanı hiç
     * bilmek zorunda değil.
     */
    suspend fun save(recipe: Recipe, sourceUrl: String? = null)
    suspend fun delete(recipeId: String)
    suspend fun setFavorite(recipeId: String, isFavorite: Boolean)

    /** Tüm kayıtlı tarifleri siler ("tüm verilerimi sil" akışı — issue #18). */
    suspend fun deleteAll()
}
