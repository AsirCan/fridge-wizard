package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.domain.model.Ingredient
import com.fridgewizard.app.domain.model.RecipeLanguage

/**
 * Görselden malzeme adayı üretimi (ROADMAP 9.3.3). Adaylar güven skoru
 * taşır ve kullanıcı doğrulamasından geçmeden kesin kabul edilmez.
 */
interface IngredientRecognitionRepository {
    suspend fun recognize(imageBase64: String, language: RecipeLanguage): AppResult<List<Ingredient>>
}
