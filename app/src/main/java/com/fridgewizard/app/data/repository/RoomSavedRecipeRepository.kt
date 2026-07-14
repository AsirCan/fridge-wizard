package com.fridgewizard.app.data.repository

import com.fridgewizard.app.data.local.SavedRecipeDao
import com.fridgewizard.app.data.local.SavedRecipeMapper
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomSavedRecipeRepository(
    private val dao: SavedRecipeDao,
    private val mapper: SavedRecipeMapper,
    private val clock: () -> Long = System::currentTimeMillis,
) : SavedRecipeRepository {

    override fun observeSavedRecipes(): Flow<List<Recipe>> =
        dao.observeAll().map { entities -> entities.map(mapper::toDomain) }

    override suspend fun save(recipe: Recipe) {
        dao.upsert(mapper.toEntity(recipe, savedAtEpochMillis = clock()))
    }

    override suspend fun delete(recipeId: String) {
        dao.deleteById(recipeId)
    }
}
