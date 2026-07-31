package com.fridgewizard.app.data.repository

import com.fridgewizard.app.data.local.PantryDao
import com.fridgewizard.app.data.local.PantryItemMapper
import com.fridgewizard.app.domain.model.PantryItem
import com.fridgewizard.app.domain.repository.PantryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Room tabanlı kiler kalıcılığı (issue #21). */
class RoomPantryRepository(
    private val dao: PantryDao,
) : PantryRepository {

    override fun observeItems(): Flow<List<PantryItem>> =
        dao.observeAll().map { entities -> entities.map(PantryItemMapper::toDomain) }

    override suspend fun upsert(item: PantryItem) {
        dao.upsert(PantryItemMapper.toEntity(item))
    }

    override suspend fun delete(itemId: String) {
        dao.deleteById(itemId)
    }

    override suspend fun getItems(): List<PantryItem> =
        dao.getAll().map(PantryItemMapper::toDomain)

    override suspend fun clearAll() {
        dao.deleteAll()
    }
}
