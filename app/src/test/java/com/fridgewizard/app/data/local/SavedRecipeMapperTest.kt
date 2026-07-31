package com.fridgewizard.app.data.local

import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeIngredient
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.model.RecipeStep
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedRecipeMapperTest {

    private val mapper = SavedRecipeMapper()

    private val recipe = Recipe(
        id = "rcp-1",
        title = "Pratik yumurta Tava",
        description = "Açıklama",
        language = RecipeLanguage.TURKISH,
        servings = 2,
        prepTimeMinutes = 10,
        cookTimeMinutes = 15,
        usedIngredients = listOf(
            RecipeIngredient(id = "ing-1", name = "yumurta", quantity = 3.0, unit = MeasurementUnit.PIECE),
            RecipeIngredient(id = "ing-2", name = "domates", quantity = null, unit = null),
        ),
        missingIngredients = listOf(
            RecipeIngredient(id = "ing-3", name = "zeytinyağı", quantity = 2.0, unit = MeasurementUnit.TABLESPOON),
        ),
        steps = listOf(RecipeStep(1, "Doğrayın."), RecipeStep(2, "Pişirin.")),
        difficulty = "easy",
        cuisine = "Türk mutfağı",
        dietTags = listOf("vejetaryen"),
        allergenWarnings = listOf("Yumurta içerir."),
        safetyNotes = listOf("İyi pişirin."),
    )

    @Test
    fun `entity roundtrip preserves all recipe fields`() {
        val entity = mapper.toEntity(recipe, savedAtEpochMillis = 1_752_500_000_000L)
        val restored = mapper.toDomain(entity)
        assertEquals(recipe, restored.recipe)
    }

    @Test
    fun `savedAt timestamp is written to entity`() {
        val entity = mapper.toEntity(recipe, savedAtEpochMillis = 42L)
        assertEquals(42L, entity.savedAtEpochMillis)
        assertEquals("tr", entity.languageCode)
    }

    @Test
    fun `unknown language code in entity falls back to english`() {
        val entity = mapper.toEntity(recipe, savedAtEpochMillis = 1L).copy(languageCode = "de")
        assertEquals(RecipeLanguage.ENGLISH, mapper.toDomain(entity).recipe.language)
    }

    @Test
    fun `favorite flag round trips through the entity`() {
        val entity = mapper.toEntity(recipe, savedAtEpochMillis = 1L)
        assertEquals(false, mapper.toDomain(entity).isFavorite)
        assertEquals(true, mapper.toDomain(entity.copy(isFavorite = true)).isFavorite)
    }
}
