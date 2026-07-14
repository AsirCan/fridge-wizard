package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeRequest

/**
 * Tarif üretim sözleşmesi. Uygulaması data katmanındadır;
 * Faz 2'de deterministik fake, Faz 4'te güvenli backend istemcisi.
 */
interface RecipeRepository {
    suspend fun generateRecipe(request: RecipeRequest): AppResult<Recipe>
}
