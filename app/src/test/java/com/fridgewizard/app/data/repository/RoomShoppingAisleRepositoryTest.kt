package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.data.local.GroceryAisleDao
import com.fridgewizard.app.data.local.GroceryAisleEntity
import com.fridgewizard.app.data.local.GroceryAisleMapper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reyon deposunun kuralları (issue #154). */
class RoomShoppingAisleRepositoryTest {

    /**
     * DAO sözleşmesinin bellek içi uygulaması.
     *
     * Alışveriş kalemlerinin reyon bağını da tutar: DAO'nun iki sorgusu
     * (`clearItemsPointingTo`, `repointItems`) **başka bir tabloya** yazıyor ve
     * silme/birleştirmenin asıl kıymetli tarafı orası. Yalnız reyonları taklit
     * eden bir sahte, yetim kayıt kalıp kalmadığını hiç göremezdi.
     */
    private class FakeGroceryAisleDao : GroceryAisleDao {
        private val state = MutableStateFlow<List<GroceryAisleEntity>>(emptyList())

        /** kalem kimliği → reyon kimliği (null = sözlüğe bırakılmış). */
        val itemOverrides = mutableMapOf<String, String?>()

        override fun observeAll(): Flow<List<GroceryAisleEntity>> = state

        override suspend fun getAll(): List<GroceryAisleEntity> =
            state.value.sortedWith(compareBy({ it.ordering }, { it.id }))

        override suspend fun insertMissing(aisles: List<GroceryAisleEntity>) {
            val existing = state.value.map { it.id }.toSet()
            state.value = state.value + aisles.filterNot { it.id in existing }
        }

        override suspend fun setCustomName(id: String, name: String?) {
            state.value = state.value.map { if (it.id == id) it.copy(customName = name) else it }
        }

        override suspend fun setOrdering(id: String, ordering: Int) {
            state.value = state.value.map { if (it.id == id) it.copy(ordering = ordering) else it }
        }

        override suspend fun deleteById(id: String) {
            state.value = state.value.filterNot { it.id == id }
        }

        override suspend fun clearItemsPointingTo(aisleId: String) {
            itemOverrides.keys.filter { itemOverrides[it] == aisleId }
                .forEach { itemOverrides[it] = null }
        }

        override suspend fun repointItems(sourceId: String, targetId: String) {
            itemOverrides.keys.filter { itemOverrides[it] == sourceId }
                .forEach { itemOverrides[it] = targetId }
        }
    }

    private val dao = FakeGroceryAisleDao()
    private val repository = RoomShoppingAisleRepository(dao, GroceryAisleMapper())

    @Test
    fun `ilk okumada yerlesik reyonlar tohumlanir`() = runTest {
        val aisles = repository.observeAisles().first()

        assertEquals(GroceryAisle.entries.size, aisles.size)
        assertEquals(GroceryAisle.PRODUCE.name, aisles.first().id)
        assertEquals(GroceryAisle.OTHER.name, aisles.last().id)
        assertTrue(aisles.all { it.isBuiltIn })
    }

    /**
     * Tohumlama fikirsizdir: ikinci kez koştuğunda kullanıcının verdiği adı ve
     * sırayı **ezmez**. `REPLACE` kullanılsaydı her açılış kullanıcının
     * düzenini sessizce varsayılana döndürürdü.
     */
    @Test
    fun `tohumlama kullanici duzenini ezmez`() = runTest {
        repository.observeAisles().first()
        repository.rename(GroceryAisle.PRODUCE.name, "Sebze-Meyve")
        repository.reorder(listOf(GroceryAisle.BAKERY.name, GroceryAisle.PRODUCE.name))

        val aisles = repository.observeAisles().first()

        assertEquals("Sebze-Meyve", aisles.single { it.id == GroceryAisle.PRODUCE.name }.customName)
        assertEquals(GroceryAisle.BAKERY.name, aisles.first().id)
    }

    /** Eksik kalan bir yerleşik reyon kendiliğinden tamamlanır. */
    @Test
    fun `eksik yerlesik reyon sonraki okumada geri gelir`() = runTest {
        repository.observeAisles().first()
        dao.deleteById(GroceryAisle.BAKERY.name)

        val aisles = repository.observeAisles().first()

        assertTrue(aisles.any { it.id == GroceryAisle.BAKERY.name })
    }

    @Test
    fun `eklenen reyon sona gelir ve ozel kimlik alir`() = runTest {
        repository.observeAisles().first()

        val id = repository.addAisle("  Dondurulmuş  ")
        val aisles = repository.observeAisles().first()

        assertTrue(id.startsWith("custom-"))
        val added = aisles.single { it.id == id }
        assertEquals("Dondurulmuş", added.customName)
        assertFalse(added.isBuiltIn)
        // "Diğer" her koşulda sonda; yeni reyon onun **önüne** girer.
        assertEquals(GroceryAisle.OTHER.name, aisles.last().id)
        assertEquals(id, aisles[aisles.size - 2].id)
    }

    @Test
    fun `yerlesik reyon varsayilan adina dondurulebilir`() = runTest {
        repository.observeAisles().first()
        repository.rename(GroceryAisle.PRODUCE.name, "Sebze-Meyve")

        repository.rename(GroceryAisle.PRODUCE.name, null)

        assertNull(
            repository.observeAisles().first()
                .single { it.id == GroceryAisle.PRODUCE.name }.customName,
        )
    }

    /** Yalnız boşluktan oluşan ad da varsayılana dönmek sayılır. */
    @Test
    fun `bos ad varsayilana doner`() = runTest {
        repository.observeAisles().first()

        repository.rename(GroceryAisle.PRODUCE.name, "   ")

        assertNull(
            repository.observeAisles().first()
                .single { it.id == GroceryAisle.PRODUCE.name }.customName,
        )
    }

    // ── Silme ve birleştirmenin asıl meselesi: yetim kayıt kalmasın ─────────

    @Test
    fun `silme kalemleri sozluge geri birakir`() = runTest {
        repository.observeAisles().first()
        val id = repository.addAisle("Dondurulmuş")
        dao.itemOverrides["item-1"] = id
        dao.itemOverrides["item-2"] = GroceryAisle.PRODUCE.name

        repository.delete(id)

        assertFalse(repository.observeAisles().first().any { it.id == id })
        assertNull(dao.itemOverrides["item-1"])
        // Başka reyona bağlı kalem etkilenmez.
        assertEquals(GroceryAisle.PRODUCE.name, dao.itemOverrides["item-2"])
    }

    @Test
    fun `birlestirme kalemleri hedefe tasir`() = runTest {
        repository.observeAisles().first()
        val id = repository.addAisle("Dondurulmuş")
        dao.itemOverrides["item-1"] = id

        repository.merge(id, GroceryAisle.DAIRY_DELI.name)

        assertFalse(repository.observeAisles().first().any { it.id == id })
        assertEquals(GroceryAisle.DAIRY_DELI.name, dao.itemOverrides["item-1"])
    }

    /**
     * Yerleşik reyon silinemez ve birleştirilip kaybolamaz: sınıflandırıcı o
     * anahtara kalem eşliyor, reyon giderse o kalemlerin gideceği yer kalmaz.
     */
    @Test
    fun `yerlesik reyon silinemez ve birlestirilemez`() = runTest {
        repository.observeAisles().first()
        dao.itemOverrides["item-1"] = GroceryAisle.PRODUCE.name

        repository.delete(GroceryAisle.PRODUCE.name)
        repository.merge(GroceryAisle.PRODUCE.name, GroceryAisle.OTHER.name)

        assertTrue(repository.observeAisles().first().any { it.id == GroceryAisle.PRODUCE.name })
        assertEquals(GroceryAisle.PRODUCE.name, dao.itemOverrides["item-1"])
    }

    /** Var olmayan hedefe birleştirme, kalemleri yetim kimliğe bağlamaz. */
    @Test
    fun `var olmayan hedefe birlestirme yapilmaz`() = runTest {
        repository.observeAisles().first()
        val id = repository.addAisle("Dondurulmuş")
        dao.itemOverrides["item-1"] = id

        repository.merge(id, "custom-yok")

        assertTrue(repository.observeAisles().first().any { it.id == id })
        assertEquals(id, dao.itemOverrides["item-1"])
    }

    @Test
    fun `kendisiyle birlestirme yok sayilir`() = runTest {
        repository.observeAisles().first()
        val id = repository.addAisle("Dondurulmuş")
        dao.itemOverrides["item-1"] = id

        repository.merge(id, id)

        assertTrue(repository.observeAisles().first().any { it.id == id })
        assertEquals(id, dao.itemOverrides["item-1"])
    }
}
