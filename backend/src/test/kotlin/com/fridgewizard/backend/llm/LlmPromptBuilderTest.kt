package com.fridgewizard.backend.llm

import com.fridgewizard.backend.validation.ValidatedIngredient
import com.fridgewizard.backend.validation.ValidatedRecipeRequest
import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmPromptBuilderTest {

    @Test
    fun `buildSystemInstruction contains core rules and instructions`() {
        val systemInstruction = LlmPromptBuilder.buildSystemInstruction()
        val text = systemInstruction.parts.first().text.orEmpty()

        assertTrue(text.contains("uzman bir şef"))
        assertTrue(text.contains("JSON Schema"))
    }

    @Test
    fun `buildUserContent includes ingredients, allergens and diet tags`() {
        val request = ValidatedRecipeRequest(
            ingredients = listOf(
                ValidatedIngredient(name = "domates", quantity = 2.0, unit = MeasurementUnit.PIECE),
            ),
            language = "tr",
            servings = 2,
            maxTimeMinutes = 30,
            dietTags = listOf("vegan"),
            allergens = listOf("fıstık"),
            cuisine = "Türk mutfağı",
        )

        val content = LlmPromptBuilder.buildUserContent(request)
        val text = content.parts.first().text.orEmpty()

        assertTrue(text.contains("domates"))
        assertTrue(text.contains("vegan"))
        assertTrue(text.contains("fıstık"))
        assertTrue(text.contains("Türk mutfağı"))
    }
}
