package com.fridgewizard.app.domain.usecase

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.shared.contract.RecipeRequestLimits
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeRequest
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

    // Nullable alanlar yerel değişkene alınır: `RecipeRequest` artık ayrı bir
    // modülde (`:core:model`, ADR-0017) ve Kotlin başka modülün genel API
    // özelliğini akıllı dönüştürmez — kural aynı, yazımı açık (kurallar
    // değişmedi; RecipeRequestValidationTest bunu doğruluyor).
    private fun validate(request: RecipeRequest): ValidationCode? {
        val maxTimeMinutes = request.maxTimeMinutes
        val cuisine = request.cuisine
        return when {
            request.ingredients.isEmpty() -> ValidationCode.EMPTY_INGREDIENTS
            request.ingredients.size > RecipeRequestLimits.MAX_INGREDIENTS -> ValidationCode.TOO_MANY_INGREDIENTS
            request.ingredients.any { it.name.isBlank() || it.name.length > RecipeRequestLimits.MAX_INGREDIENT_NAME_LENGTH } ->
                ValidationCode.INVALID_INGREDIENT_NAME
            request.ingredients.any { ingredient ->
                val quantity = ingredient.quantity
                quantity != null && quantity <= 0.0
            } -> ValidationCode.NEGATIVE_QUANTITY
            request.servings !in RecipeRequestLimits.SERVINGS_RANGE -> ValidationCode.INVALID_SERVINGS
            maxTimeMinutes != null && maxTimeMinutes !in RecipeRequestLimits.MAX_TIME_RANGE ->
                ValidationCode.INVALID_MAX_TIME
            request.allergens.size > RecipeRequestLimits.MAX_ALLERGENS -> ValidationCode.TOO_MANY_ALLERGENS
            request.allergens.any { it.isBlank() || it.length > RecipeRequestLimits.MAX_PREFERENCE_LENGTH } ->
                ValidationCode.INVALID_ALLERGEN
            request.dietTags.any { it.isBlank() || it.length > RecipeRequestLimits.MAX_PREFERENCE_LENGTH } ->
                ValidationCode.INVALID_DIET_TAG
            cuisine != null &&
                (cuisine.isBlank() || cuisine.length > RecipeRequestLimits.MAX_PREFERENCE_LENGTH) ->
                ValidationCode.INVALID_CUISINE
            else -> null
        }
    }
}
