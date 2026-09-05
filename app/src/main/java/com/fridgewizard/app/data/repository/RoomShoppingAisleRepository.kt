package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.model.ShoppingAisle
import com.fridgewizard.app.core.model.inDisplayOrder
import com.fridgewizard.app.data.local.GroceryAisleDao
import com.fridgewizard.app.data.local.GroceryAisleMapper
import com.fridgewizard.app.domain.repository.ShoppingAisleRepository
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/**
 * Reyonların Room destekli deposu (issue #154).
 *
 * **Tohumlama akışın başında yapılır.** Alternatifleri elendi: migration'da
 * tohumlamak temiz kurulumu kapsamaz, `RoomDatabase.Callback.onCreate` ise
 * yükseltmeden geleni kapsamaz — ikisini birden yazmak aynı listeyi iki yerde
 * tutmak ve zamanla ayrışmalarını beklemek olurdu. Burada tek kod yolu var ve
 * `INSERT OR IGNORE` sayesinde fikirsiz: var olan satıra dokunmaz, yani
 * kullanıcının verdiği ad ve sıra korunur, eksik kalan yerleşik reyon ise
 * kendiliğinden tamamlanır.
 */
class RoomShoppingAisleRepository(
    private val dao: GroceryAisleDao,
    private val mapper: GroceryAisleMapper,
) : ShoppingAisleRepository {

    override fun observeAisles(): Flow<List<ShoppingAisle>> =
        dao.observeAll()
            .onStart { seedBuiltInsIfMissing() }
            .map { entities -> entities.map(mapper::toDomain).inDisplayOrder() }

    private suspend fun seedBuiltInsIfMissing() {
        dao.insertMissing(ShoppingAisle.defaults().map(mapper::toEntity))
    }

    override suspend fun addAisle(name: String): String {
        seedBuiltInsIfMissing()
        val id = ShoppingAisle.CUSTOM_ID_PREFIX + UUID.randomUUID()
        // Sona eklenir ama "Diğer"in önüne: `inDisplayOrder` zaten "Diğer"i
        // sona itiyor, buradaki sıra yalnız yeni reyonun diğerlerinden sonra
        // gelmesini sağlıyor.
        val nextOrdering = (dao.getAll().maxOfOrNull { it.ordering } ?: 0) + 1
        dao.insertMissing(
            listOf(
                mapper.toEntity(
                    ShoppingAisle(
                        id = id,
                        builtIn = null,
                        customName = name.trim(),
                        ordering = nextOrdering,
                    ),
                ),
            ),
        )
        return id
    }

    override suspend fun rename(aisleId: String, name: String?) {
        dao.setCustomName(aisleId, name?.trim()?.takeUnless { it.isEmpty() })
    }

    override suspend fun reorder(idsInOrder: List<String>) {
        dao.applyOrdering(idsInOrder)
    }

    override suspend fun delete(aisleId: String) {
        // Yerleşik reyon silme isteği sessizce yutulmaz da, çökertilmez de:
        // ekran zaten düğmeyi göstermiyor, buraya gelen bir istek çağıranın
        // hatasıdır ve veriyi bozmadan reddedilir.
        val aisle = dao.getAll().firstOrNull { it.id == aisleId }?.let(mapper::toDomain) ?: return
        if (!aisle.isDeletable) return
        dao.deleteAndReleaseItems(aisleId)
    }

    override suspend fun merge(sourceId: String, targetId: String) {
        if (sourceId == targetId) return
        val aisles = dao.getAll().map(mapper::toDomain)
        val source = aisles.firstOrNull { it.id == sourceId } ?: return
        // Hedefin var olduğu doğrulanır: olmayan bir hedefe taşımak, kalemleri
        // yetim bir kimliğe bağlamak olurdu.
        if (aisles.none { it.id == targetId }) return
        if (!source.isDeletable) return
        dao.mergeInto(sourceId, targetId)
    }
}
