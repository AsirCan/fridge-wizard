package com.fridgewizard.app.testing

import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.core.model.ShoppingListMerger
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.shared.measurement.MeasurementUnit
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Bellek içi alışveriş listesi; gerçek merger kurallarını kullanır. */
class FakeShoppingListRepository : ShoppingListRepository {

    var failOnWrite: Boolean = false
    var addCallCount: Int = 0
        private set

    private val _items = MutableStateFlow<List<ShoppingListItem>>(emptyList())
    val items: List<ShoppingListItem> get() = _items.value

    override fun observeItems(): Flow<List<ShoppingListItem>> = _items

    override suspend fun addItemsMerging(items: List<ShoppingListItem>) {
        addCallCount++
        if (failOnWrite) throw IOException("simulated persistence failure")
        _items.value = ShoppingListMerger.merge(_items.value, items)
    }

    override suspend fun updateItem(
        itemId: String,
        name: String,
        quantity: Double?,
        unit: MeasurementUnit?,
    ) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        val trimmed = name.trim()
        _items.value = _items.value.map { item ->
            if (item.id == itemId) {
                item.copy(name = trimmed, quantity = quantity, unit = unit)
            } else {
                item
            }
        }
    }

    override suspend fun setChecked(itemId: String, checked: Boolean) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _items.value = _items.value.map { if (it.id == itemId) it.copy(isChecked = checked) else it }
    }

    override suspend fun delete(itemId: String) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _items.value = _items.value.filterNot { it.id == itemId }
    }

    override suspend fun setAisleOverride(itemId: String, aisleId: String?) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _items.value = _items.value.map { if (it.id == itemId) it.copy(aisleOverrideId = aisleId) else it }
    }

    override suspend fun clearChecked() {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _items.value = _items.value.filterNot { it.isChecked }
    }

    override suspend fun clearAll() {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _items.value = emptyList()
    }
}
