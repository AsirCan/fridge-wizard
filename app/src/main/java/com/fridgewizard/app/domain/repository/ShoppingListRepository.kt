package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlinx.coroutines.flow.Flow

/**
 * Çevrimdışı alışveriş listesi sözleşmesi (ROADMAP 12.6.4, issue #239).
 *
 * ## Birleştirme kuralları ([addItemsMerging] ve [updateItem])
 *
 * Tüm eklemeler ve düzenlemeler — tarif eksikleri, elle eklenen kalemler ve
 * yeniden adlandırılan ya da birimi değiştirilen işaretsiz kalemler —
 * [com.fridgewizard.app.core.model.ShoppingListMerger] kurallarını kullanır:
 *
 * - **Anahtar:** normalize ad (`ingredientNameKey`: kırpılmış, harf/aksan
 *   duyarsız) + birim grubu (`UnitMergeGroup`: kütle `g`/`kg`, hacim `ml`/`l`,
 *   diğer her birim kendi grubunda, birimsiz `null` → `UNSPECIFIED`). Farklı
 *   birim grubundaki kalemler otomatik birleştirilmez, ayrı satır kalır.
 * - **İşaretlenmiş kalemler (`isChecked = true`):** asla birleştirilmez ve
 *   olduğu gibi korunur; aynı ad ve birimdeki yeni ya da düzenlenen işaretsiz
 *   kalem işaretli satırla birleşmez, ayrı satır kalır. Düzenlenen kalemin
 *   kendisi işaretliyse yalnız kendi alanları güncellenir, başka bir kalemle
 *   birleştirilmez.
 * - **Elle (`sourceRecipeTitle = null`) ve tarif (`sourceRecipeTitle != null`)
 *   kalemlerinin birleşmesi:** aynı normalize ad ve birim grubundaki işaretsiz
 *   kalemler tek satırda birleşir. `id` ve kırpılmış `name` gruptaki ilk
 *   kalemden, `addedAtEpochMillis` en küçük olandan alınır. `sourceRecipeTitle`
 *   ve `aisleOverrideId` için gruptaki ilk `null` olmayan değer korunur — yani
 *   elle eklenen veya düzenlenen bir kalem aynı ad ve birimdeki bir kalemle
 *   birleşince (sıra fark etmeksizin) tarif kaynağı ve varsa elle seçilmiş
 *   reyon kaybolmaz; ikisi de elle eklenmişse `sourceRecipeTitle` `null` kalır.
 * - **Miktarı `null` olanlar:** gruptaki tüm kalemlerin miktarı `null` ise
 *   birleşen kalemin miktarı `null`, birimi ilk kalemin birimi olur. Grupta en
 *   az bir kalemin miktarı biliniyorsa `null` miktarlı kalem bilinen miktarı
 *   silmez; yalnız bilinen miktarlar toplanır (kütle `g` tabanında toplanıp
 *   `>= 1000` ise `kg`, hacim `ml` tabanında toplanıp `>= 1000` ise `l` olarak
 *   yazılır; diğer gruplarda doğrudan toplanıp ilk miktarlı kalemin birimi
 *   korunur).
 */
interface ShoppingListRepository {
    fun observeItems(): Flow<List<ShoppingListItem>>
    suspend fun addItemsMerging(items: List<ShoppingListItem>)

    /**
     * Var olan bir kalemin adını, miktarını ve birimini günceller (issue #239).
     *
     * İşaretli durum (`isChecked`), elle seçilmiş reyon (`aisleOverrideId`),
     * tarif kaynağı (`sourceRecipeTitle`) ve eklenme zamanı korunur. Düzenlenen
     * kalem işaretsizse ve yeni ad/birim grubu başka bir işaretsiz kalemle
     * çakışıyorsa [addItemsMerging] ile aynı
     * [com.fridgewizard.app.core.model.ShoppingListMerger] kurallarıyla tek
     * işlemde birleştirilir; işaretli kalemlerle çakışma birleştirilmez.
     */
    suspend fun updateItem(
        itemId: String,
        name: String,
        quantity: Double?,
        unit: MeasurementUnit?,
    )

    suspend fun setChecked(itemId: String, checked: Boolean)
    suspend fun delete(itemId: String)
    suspend fun clearChecked()

    /**
     * Kalemin reyonunu kullanıcı kararına sabitler (issue #151).
     * `null` kararı geri alır: reyon yeniden addan türetilir.
     */
    suspend fun setAisleOverride(itemId: String, aisleId: String?)

    /** İşaretli/işaretsiz tüm kalemleri siler ("tüm verilerimi sil" akışı — issue #18). */
    suspend fun clearAll()
}
