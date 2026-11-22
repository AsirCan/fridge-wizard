package com.fridgewizard.app.data.repository

import com.fridgewizard.app.data.local.ShoppingListDao
import com.fridgewizard.app.data.local.ShoppingListItemMapper
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.core.model.ShoppingListMerger
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomShoppingListRepository(
    private val dao: ShoppingListDao,
    private val mapper: ShoppingListItemMapper,
) : ShoppingListRepository {

    override fun observeItems(): Flow<List<ShoppingListItem>> =
        dao.observeAll().map { entities -> entities.map(mapper::toDomain) }

    override suspend fun addItemsMerging(items: List<ShoppingListItem>) {
        val existing = dao.getAll().map(mapper::toDomain)
        val merged = ShoppingListMerger.merge(existing, items)
        dao.replaceAll(merged.map(mapper::toEntity))
    }

    override suspend fun updateItem(
        itemId: String,
        name: String,
        quantity: Double?,
        unit: MeasurementUnit?,
    ) {
        val existing = dao.getAll().map(mapper::toDomain)
        if (existing.none { it.id == itemId }) return
        val merged = ShoppingListMerger.updateAndMerge(
            existing = existing,
            itemId = itemId,
            name = name,
            quantity = quantity,
            unit = unit,
        )
        dao.replaceAll(merged.map(mapper::toEntity))
    }

    override suspend fun setChecked(itemId: String, checked: Boolean) {
        dao.setChecked(itemId, checked)
    }

    override suspend fun delete(itemId: String) {
        dao.deleteById(itemId)
    }

    override suspend fun setAisleOverride(itemId: String, aisleId: String?) {
        dao.setAisleOverride(itemId, aisleId)
    }

    override suspend fun clearChecked() {
        dao.deleteChecked()
    }

    override suspend fun clearAll() {
        dao.deleteAll()
    }
}
