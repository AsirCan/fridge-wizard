package com.fridgewizard.app.domain.model

import com.fridgewizard.app.testing.sampleRecipe
import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class RecipeScalerTest {

    private fun recipeWith(
        servings: Int,
        used: List<RecipeIngredient>,
        missing: List<RecipeIngredient> = emptyList(),
    ) = sampleRecipe(id = "rcp-1", servings = servings, usedIngredients = used, missingIngredients = missing)

    private fun ingredient(quantity: Double?, unit: MeasurementUnit?) =
        RecipeIngredient(id = "ing-1", name = "malzeme", quantity = quantity, unit = unit)

    @Test
    fun `doubling servings doubles quantities`() {
        val recipe = recipeWith(2, used = listOf(ingredient(3.0, MeasurementUnit.PIECE)))

        val scaled = RecipeScaler.scale(recipe, targetServings = 4)

        assertEquals(4, scaled.servings)
        assertEquals(6.0, scaled.usedIngredients.single().quantity!!, 0.0)
    }

    @Test
    fun `count units round to half steps`() {
        val recipe = recipeWith(2, used = listOf(ingredient(3.0, MeasurementUnit.PIECE)))

        val scaled = RecipeScaler.scale(recipe, targetServings = 1)

        assertEquals(1.5, scaled.usedIngredients.single().quantity!!, 0.0)
    }

    @Test
    fun `count units never scale down to zero`() {
        val recipe = recipeWith(12, used = listOf(ingredient(1.0, MeasurementUnit.CLOVE)))

        val scaled = RecipeScaler.scale(recipe, targetServings = 1)

        assertEquals(0.5, scaled.usedIngredients.single().quantity!!, 0.0)
    }

    @Test
    fun `measured units round to two decimals`() {
        val recipe = recipeWith(3, used = listOf(ingredient(100.0, MeasurementUnit.GRAM)))

        val scaled = RecipeScaler.scale(recipe, targetServings = 2)

        assertEquals(66.67, scaled.usedIngredients.single().quantity!!, 0.0)
    }

    @Test
    fun `unitless quantities scale like measured units`() {
        val recipe = recipeWith(2, used = listOf(ingredient(1.0, null)))

        val scaled = RecipeScaler.scale(recipe, targetServings = 3)

        assertEquals(1.5, scaled.usedIngredients.single().quantity!!, 0.0)
    }

    @Test
    fun `null quantities are preserved`() {
        val recipe = recipeWith(2, used = listOf(ingredient(null, MeasurementUnit.PIECE)))

        val scaled = RecipeScaler.scale(recipe, targetServings = 6)

        assertEquals(null, scaled.usedIngredients.single().quantity)
    }

    @Test
    fun `missing ingredients are scaled too`() {
        val recipe = recipeWith(
            2,
            used = emptyList(),
            missing = listOf(ingredient(2.0, MeasurementUnit.TABLESPOON)),
        )

        val scaled = RecipeScaler.scale(recipe, targetServings = 4)

        assertEquals(4.0, scaled.missingIngredients.single().quantity!!, 0.0)
    }

    @Test
    fun `same servings returns the same instance`() {
        val recipe = recipeWith(2, used = listOf(ingredient(3.0, MeasurementUnit.PIECE)))

        assertSame(recipe, RecipeScaler.scale(recipe, targetServings = 2))
    }

    @Test
    fun `target is clamped to the supported range`() {
        val recipe = recipeWith(2, used = listOf(ingredient(2.0, MeasurementUnit.CUP)))

        assertEquals(12, RecipeScaler.scale(recipe, targetServings = 99).servings)
        assertEquals(1, RecipeScaler.scale(recipe, targetServings = 0).servings)
    }

    @Test
    fun `invalid original servings returns the recipe unchanged`() {
        val recipe = recipeWith(0, used = listOf(ingredient(2.0, MeasurementUnit.CUP)))

        assertSame(recipe, RecipeScaler.scale(recipe, targetServings = 4))
    }

    @Test
    fun `times and identity are not changed by scaling`() {
        val recipe = recipeWith(2, used = listOf(ingredient(3.0, MeasurementUnit.PIECE)))

        val scaled = RecipeScaler.scale(recipe, targetServings = 8)

        assertEquals(recipe.id, scaled.id)
        assertEquals(recipe.prepTimeMinutes, scaled.prepTimeMinutes)
        assertEquals(recipe.cookTimeMinutes, scaled.cookTimeMinutes)
        assertEquals(recipe.steps, scaled.steps)
    }
}
