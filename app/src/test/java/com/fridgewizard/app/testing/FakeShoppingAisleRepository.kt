package com.fridgewizard.app.testing

import com.fridgewizard.app.core.model.ShoppingAisle
import com.fridgewizard.app.core.model.inDisplayOrder
import com.fridgewizard.app.domain.repository.ShoppingAisleRepository
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Bellek içi reyon deposu.
 *
 * Gerçek deponun **kurallarını** taklit eder, yalnız veriyi değil: yerleşik
 * reyon silinemez, birleştirmede hedef var olmalı, sıra `inDisplayOrder` ile
 * verilir. Sahte kuralları gevşetseydi ViewModel testleri gerçekte olmayan
 * davranışları doğrular hâle gelirdi.
 */
class FakeShoppingAisleRepository(
    initial: List<ShoppingAisle> = ShoppingAisle.defaults(),
) : ShoppingAisleRepository {

    var failOnWrite: Boolean = false

    private val _aisles = MutableStateFlow(initial)
    val aisles: List<ShoppingAisle> get() = _aisles.value.inDisplayOrder()

    /** Silinen/birleştirilen reyona bağlı kalemleri izlemek için. */
    val releasedAisleIds = mutableListOf<String>()
    val mergedInto = mutableListOf<Pair<String, String>>()

    override fun observeAisles(): Flow<List<ShoppingAisle>> = _aisles.map { it.inDisplayOrder() }

    override suspend fun addAisle(name: String): String {
        if (failOnWrite) throw IOException("simulated persistence failure")
        val id = ShoppingAisle.CUSTOM_ID_PREFIX + UUID.randomUUID()
        _aisles.value = _aisles.value + ShoppingAisle(
            id = id,
            builtIn = null,
            customName = name.trim(),
            ordering = (_aisles.value.maxOfOrNull { it.ordering } ?: 0) + 1,
        )
        return id
    }

    override suspend fun rename(aisleId: String, name: String?) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _aisles.value = _aisles.value.map {
            if (it.id == aisleId) it.copy(customName = name?.trim()?.takeUnless(String::isEmpty)) else it
        }
    }

    override suspend fun reorder(idsInOrder: List<String>) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _aisles.value = _aisles.value.map { aisle ->
            val index = idsInOrder.indexOf(aisle.id)
            if (index >= 0) aisle.copy(ordering = index) else aisle
        }
    }

    override suspend fun delete(aisleId: String) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        val aisle = _aisles.value.firstOrNull { it.id == aisleId } ?: return
        if (!aisle.isDeletable) return
        releasedAisleIds += aisleId
        _aisles.value = _aisles.value.filterNot { it.id == aisleId }
    }

    override suspend fun merge(sourceId: String, targetId: String) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        if (sourceId == targetId) return
        val source = _aisles.value.firstOrNull { it.id == sourceId } ?: return
        if (_aisles.value.none { it.id == targetId }) return
        if (!source.isDeletable) return
        mergedInto += sourceId to targetId
        _aisles.value = _aisles.value.filterNot { it.id == sourceId }
    }
}
