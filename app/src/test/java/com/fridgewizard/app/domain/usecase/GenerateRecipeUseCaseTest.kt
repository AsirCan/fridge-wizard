package com.fridgewizard.app.domain.usecase

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.shared.contract.RecipeRequestLimits
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.app.data.repository.FakeRecipeRepository
import com.fridgewizard.app.domain.model.Ingredient
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.model.RecipeRequest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerateRecipeUseCaseTest {

    private val useCase = GenerateRecipeUseCase(FakeRecipeRepository(simulatedDelayMillis = 0L))

    private fun ingredient(
        name: String = "yumurta",
        quantity: Double? = null,
    ) = Ingredient(id = "ing-test", name = name, quantity = quantity)

    private fun request(
        ingredients: List<Ingredient> = listOf(ingredient()),
        servings: Int = 2,
        maxTimeMinutes: Int? = null,
        dietTags: List<String> = emptyList(),
        allergens: List<String> = emptyList(),
        cuisine: String? = null,
    ) = RecipeRequest(
        ingredients = ingredients,
        language = RecipeLanguage.TURKISH,
        servings = servings,
        maxTimeMinutes = maxTimeMinutes,
        dietTags = dietTags,
        allergens = allergens,
        cuisine = cuisine,
    )

    private fun assertValidationError(result: AppResult<*>, expected: ValidationCode) {
        assertTrue("Expected Failure but was $result", result is AppResult.Failure)
        val error = (result as AppResult.Failure).error
        assertTrue("Expected Validation but was $error", error is AppError.Validation)
        assertEquals(expected, (error as AppError.Validation).code)
    }

    @Test
    fun `empty ingredients fails with EMPTY_INGREDIENTS`() = runTest {
        assertValidationError(useCase(request(ingredients = emptyList())), ValidationCode.EMPTY_INGREDIENTS)
    }

    @Test
    fun `more than 50 ingredients fails with TOO_MANY_INGREDIENTS`() = runTest {
        val tooMany = List(51) { ingredient(name = "malzeme-$it") }
        assertValidationError(useCase(request(ingredients = tooMany)), ValidationCode.TOO_MANY_INGREDIENTS)
    }

    @Test
    fun `more than 10 allergens fails with TOO_MANY_ALLERGENS`() = runTest {
        val tooMany = List(RecipeRequestLimits.MAX_ALLERGENS + 1) { "alerjen-$it" }
        assertValidationError(useCase(request(allergens = tooMany)), ValidationCode.TOO_MANY_ALLERGENS)
    }

    @Test
    fun `blank or oversized allergen fails with INVALID_ALLERGEN`() = runTest {
        assertValidationError(useCase(request(allergens = listOf("   "))), ValidationCode.INVALID_ALLERGEN)
        assertValidationError(
            useCase(request(allergens = listOf("a".repeat(RecipeRequestLimits.MAX_PREFERENCE_LENGTH + 1)))),
            ValidationCode.INVALID_ALLERGEN,
        )
    }

    @Test
    fun `blank or oversized diet tag fails with INVALID_DIET_TAG`() = runTest {
        assertValidationError(useCase(request(dietTags = listOf(" "))), ValidationCode.INVALID_DIET_TAG)
        assertValidationError(
            useCase(request(dietTags = listOf("d".repeat(RecipeRequestLimits.MAX_PREFERENCE_LENGTH + 1)))),
            ValidationCode.INVALID_DIET_TAG,
        )
    }

    @Test
    fun `blank ingredient name fails with INVALID_INGREDIENT_NAME`() = runTest {
        assertValidationError(
            useCase(request(ingredients = listOf(ingredient(name = "   ")))),
            ValidationCode.INVALID_INGREDIENT_NAME,
        )
    }

    @Test
    fun `name over 80 chars fails with INVALID_INGREDIENT_NAME`() = runTest {
        assertValidationError(
            useCase(request(ingredients = listOf(ingredient(name = "a".repeat(81))))),
            ValidationCode.INVALID_INGREDIENT_NAME,
        )
    }

    @Test
    fun `zero or negative quantity fails with NEGATIVE_QUANTITY`() = runTest {
        assertValidationError(
            useCase(request(ingredients = listOf(ingredient(quantity = 0.0)))),
            ValidationCode.NEGATIVE_QUANTITY,
        )
        assertValidationError(
            useCase(request(ingredients = listOf(ingredient(quantity = -1.5)))),
            ValidationCode.NEGATIVE_QUANTITY,
        )
    }

    @Test
    fun `servings outside 1-12 fails with INVALID_SERVINGS`() = runTest {
        assertValidationError(useCase(request(servings = 0)), ValidationCode.INVALID_SERVINGS)
        assertValidationError(useCase(request(servings = 13)), ValidationCode.INVALID_SERVINGS)
    }

    @Test
    fun `maxTimeMinutes outside 5-480 fails with INVALID_MAX_TIME`() = runTest {
        assertValidationError(useCase(request(maxTimeMinutes = 4)), ValidationCode.INVALID_MAX_TIME)
        assertValidationError(useCase(request(maxTimeMinutes = 481)), ValidationCode.INVALID_MAX_TIME)
    }

    @Test
    fun `blank cuisine fails with INVALID_CUISINE`() = runTest {
        assertValidationError(useCase(request(cuisine = "   ")), ValidationCode.INVALID_CUISINE)
    }

    @Test
    fun `cuisine longer than the limit fails with INVALID_CUISINE`() = runTest {
        assertValidationError(useCase(request(cuisine = "a".repeat(41))), ValidationCode.INVALID_CUISINE)
    }

    @Test
    fun `valid cuisine is accepted and reflected in the recipe`() = runTest {
        val result = useCase(request(cuisine = "italian"))
        assertTrue("Expected Success but was $result", result is AppResult.Success)
        assertEquals("italian", (result as AppResult.Success).value.cuisine)
    }

    @Test
    fun `null cuisine is accepted (no preference)`() = runTest {
        assertTrue(useCase(request(cuisine = null)) is AppResult.Success)
    }

    @Test
    fun `valid request returns localized recipe with consistent totals`() = runTest {
        val result = useCase(request())
        assertTrue("Expected Success but was $result", result is AppResult.Success)
        val recipe = (result as AppResult.Success).value
        assertEquals(RecipeLanguage.TURKISH, recipe.language)
        assertEquals(2, recipe.servings)
        assertEquals(recipe.prepTimeMinutes + recipe.cookTimeMinutes, recipe.totalTimeMinutes)
        assertTrue(recipe.title.contains("yumurta"))
        assertEquals(listOf(1, 2, 3, 4, 5), recipe.steps.map { it.order })
    }

    @Test
    fun `repository failure is passed through unchanged`() = runTest {
        val failingRepository = FakeRecipeRepository(simulatedDelayMillis = 0L).apply {
            failureMode = AppError.RateLimited(retryAfterSeconds = 30)
        }
        val result = GenerateRecipeUseCase(failingRepository)(request())
        assertTrue(result is AppResult.Failure)
        assertEquals(AppError.RateLimited(30), (result as AppResult.Failure).error)
    }
}
