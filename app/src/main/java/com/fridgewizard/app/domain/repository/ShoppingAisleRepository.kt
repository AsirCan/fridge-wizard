package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.model.ShoppingAisle
import kotlinx.coroutines.flow.Flow

/**
 * Kullanıcının yönettiği reyon listesi (issue #154).
 *
 * Sözleşme bilinçli olarak dar: sıralama tek tek değil **liste hâlinde**
 * yazılır ve silme/birleştirme, kalemlerin yeniden bağlanmasını kendi içinde
 * yapar. Çağıranın iki adımı ayrı ayrı doğru sırayla çağırması gerekseydi, bir
 * yerde unutulan ikinci adım yetim kayıt üretirdi.
 */
interface ShoppingAisleRepository {

    /** Görüntüleme sırasında reyonlar; "Diğer" her zaman sonda. */
    fun observeAisles(): Flow<List<ShoppingAisle>>

    /** Kullanıcının kendi reyonunu ekler; sona eklenir ve kimliğini döndürür. */
    suspend fun addAisle(name: String): String

    /** Görünen adı değiştirir. `null` yerleşik reyonu varsayılan adına döndürür. */
    suspend fun rename(aisleId: String, name: String?)

    /** Verilen sırayı kalıcı yazar; "Diğer" listede olsa bile sonda kalır. */
    suspend fun reorder(idsInOrder: List<String>)

    /**
     * Kullanıcının eklediği bir reyonu siler; ona bağlı kalemler sözlüğe geri
     * bırakılır. Yerleşik reyonlar silinemez — sınıflandırıcının çıktısı
     * onlara bağlı.
     */
    suspend fun delete(aisleId: String)

    /** [sourceId]'nin kalemlerini [targetId]'ye taşır ve kaynağı siler. */
    suspend fun merge(sourceId: String, targetId: String)
}
