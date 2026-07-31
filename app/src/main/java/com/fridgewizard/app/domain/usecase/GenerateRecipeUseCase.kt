package com.fridgewizard.app.domain.usecase

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.shared.contract.RecipeRequestLimits
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeRequest
import com.fridgewizard.app.domain.repository.RecipeRepository

/**
 * Doğrulanmış malzemelerden tarif üretir. İstek, ağa çıkmadan önce
 * API kontratıyla aynı kurallarla yerelde doğrulanır; böylece geçersiz
 * istekler için AI çağrısı maliyeti oluşmaz (ROADMAP 9.3.6).
 */
class GenerateRecipeUseCase(
    private val repository: RecipeRepository,
) {
    suspend operator fun invoke(request: RecipeRequest): AppResult<Recipe> {
        validate(request)?.let { return AppResult.failure(AppError.Validation(it)) }
        return repository.generateRecipe(request)
    }

    private fun validate(request: RecipeRequest): ValidationCode? = when {
        request.ingredients.isEmpty() -> ValidationCode.EMPTY_INGREDIENTS
        request.ingredients.size > RecipeRequestLimits.MAX_INGREDIENTS -> ValidationCode.TOO_MANY_INGREDIENTS
        request.ingredients.any { it.name.isBlank() || it.name.length > RecipeRequestLimits.MAX_INGREDIENT_NAME_LENGTH } ->
            ValidationCode.INVALID_INGREDIENT_NAME
        request.ingredients.any { it.quantity != null && it.quantity <= 0.0 } -> ValidationCode.NEGATIVE_QUANTITY
        request.servings !in RecipeRequestLimits.SERVINGS_RANGE -> ValidationCode.INVALID_SERVINGS
        request.maxTimeMinutes != null && request.maxTimeMinutes !in RecipeRequestLimits.MAX_TIME_RANGE ->
            ValidationCode.INVALID_MAX_TIME
        request.allergens.size > RecipeRequestLimits.MAX_ALLERGENS -> ValidationCode.TOO_MANY_ALLERGENS
        request.allergens.any { it.isBlank() || it.length > RecipeRequestLimits.MAX_PREFERENCE_LENGTH } ->
            ValidationCode.INVALID_ALLERGEN
        request.dietTags.any { it.isBlank() || it.length > RecipeRequestLimits.MAX_PREFERENCE_LENGTH } ->
            ValidationCode.INVALID_DIET_TAG
        request.cuisine != null &&
            (request.cuisine.isBlank() || request.cuisine.length > RecipeRequestLimits.MAX_PREFERENCE_LENGTH) ->
            ValidationCode.INVALID_CUISINE
        else -> null
    }
}
