package com.fridgewizard.app.testing

import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.domain.repository.PantryRepository
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Bellek içi kiler deposu.
 *
 * `PantryViewModelTest` içinde private olarak duruyordu; "tüm verilerimi sil"
 * akışının testi de aynı sahteye ihtiyaç duyunca paylaşılan pakete taşındı.
 * İkinci bir kopya, iki testin farklı davranan iki kiler görmesi demek olurdu.
 */
class FakePantryRepository : PantryRepository {

    var failOnWrite: Boolean = false

    /**
     * Akış doğrudan açık: testler başlangıç durumunu buradan kurar
     * (`items.value = listOf(...)`). Diğer paylaşılan sahteler listeyi
     * kapatıyor ama kiler testleri kurulum için yazma da yapıyor; ayrı bir
     * `seed()` eklemek aynı şeyin ikinci adı olurdu.
     */
    val items = MutableStateFlow<List<PantryItem>>(emptyList())

    override fun observeItems(): Flow<List<PantryItem>> = items

    override suspend fun getItems(): List<PantryItem> = items.value

    override suspend fun upsert(item: PantryItem) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        items.value = items.value.filterNot { it.id == item.id } + item
    }

    override suspend fun delete(itemId: String) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        items.value = items.value.filterNot { it.id == itemId }
    }

    override suspend fun clearAll() {
        if (failOnWrite) throw IOException("simulated persistence failure")
        items.value = emptyList()
    }
}
