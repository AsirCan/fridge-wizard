package com.fridgewizard.app.data.repository

import com.fridgewizard.app.data.local.RecipeHistoryDao
import com.fridgewizard.app.data.local.RecipeHistoryMapper
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeHistoryEntry
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomRecipeHistoryRepository(
    private val dao: RecipeHistoryDao,
    private val mapper: RecipeHistoryMapper,
    private val clock: () -> Long = System::currentTimeMillis,
) : RecipeHistoryRepository {

    override fun observeHistory(): Flow<List<RecipeHistoryEntry>> =
        dao.observeAll().map { entities -> entities.mapNotNull(mapper::toDomain) }

    override suspend fun record(recipe: Recipe) {
        dao.recordAndPrune(
            entity = mapper.toEntity(recipe, generatedAtEpochMillis = clock()),
            keep = RecipeHistoryRepository.MAX_ENTRIES,
        )
    }

    override suspend fun delete(recipeId: String) {
        dao.deleteById(recipeId)
    }

    override suspend fun clear() {
        dao.clear()
    }
}
