package com.fridgewizard.app.data.local

import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.testing.sampleRecipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeHistoryMapperTest {

    private val mapper = RecipeHistoryMapper()

    @Test
    fun `round trip preserves recipe fields and timestamp`() {
        val recipe = sampleRecipe(
            id = "rcp-42",
            title = "Menemen",
            dietTags = listOf("vegetarian"),
            missingIngredients = listOf(
                RecipeIngredient(id = "ing-9", name = "zeytinyağı", quantity = 2.0, unit = MeasurementUnit.TABLESPOON),
            ),
        ).copy(
            promptVersion = "recipe-prompt-v3",
            schemaVersion = "1.2",
        )

        val entity = mapper.toEntity(recipe, generatedAtEpochMillis = 5_000L)
        val entry = mapper.toDomain(entity)

        assertNotNull(entry)
        assertEquals(5_000L, entry!!.generatedAtEpochMillis)
        assertEquals(recipe.id, entry.recipe.id)
        assertEquals(recipe.title, entry.recipe.title)
        assertEquals(recipe.language, entry.recipe.language)
        assertEquals(recipe.servings, entry.recipe.servings)
        assertEquals(recipe.dietTags, entry.recipe.dietTags)
        assertEquals(recipe.usedIngredients, entry.recipe.usedIngredients)
        assertEquals(recipe.missingIngredients, entry.recipe.missingIngredients)
        assertEquals(recipe.steps, entry.recipe.steps)
        assertEquals("recipe-prompt-v3", entry.recipe.promptVersion)
        assertEquals("1.2", entry.recipe.schemaVersion)
    }

    @Test
    fun `entity id and timestamp come from the recipe and clock`() {
        val entity = mapper.toEntity(sampleRecipe(id = "rcp-7"), generatedAtEpochMillis = 9L)

        assertEquals("rcp-7", entity.id)
        assertEquals(9L, entity.generatedAtEpochMillis)
    }

    @Test
    fun `corrupt payload maps to null instead of crashing`() {
        val corrupt = RecipeHistoryEntity(
            id = "rcp-bad",
            payloadJson = "{not valid json",
            generatedAtEpochMillis = 1L,
        )

        assertNull(mapper.toDomain(corrupt))
    }

    @Test
    fun `payload with unknown language maps to null`() {
        val entity = mapper.toEntity(sampleRecipe(id = "rcp-x"), generatedAtEpochMillis = 1L)
        val tampered = entity.copy(payloadJson = entity.payloadJson.replace("\"tr\"", "\"xx\""))

        assertNull(mapper.toDomain(tampered))
    }
}
