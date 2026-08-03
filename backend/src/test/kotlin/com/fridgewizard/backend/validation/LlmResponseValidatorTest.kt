package com.fridgewizard.backend.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmResponseValidatorTest {

    @Test
    fun `valid JSON maps successfully to RecipeResponse`() {
        val json = """
            {
                "title": "Nefis Menemen",
                "description": "Pratik ve lezzetli",
                "servings": 2,
                "prepTimeMinutes": 10,
                "cookTimeMinutes": 15,
                "usedIngredients": [
                    { "id": "ing-1", "name": "domates", "quantity": 2.0, "unit": "su bardağı" }
                ],
                "steps": [
                    { "order": 1, "text": "Doğrayın." }
                ]
            }
        """.trimIndent()

        val result = LlmResponseValidator.validateAndMap(json, "gemini-2.5-flash", "prompt-v1.0")

        assertTrue(result is LlmResponseValidator.ValidationResult.Success)
        val response = (result as LlmResponseValidator.ValidationResult.Success).response
        assertEquals("Nefis Menemen", response.title)
        assertEquals("cup", response.usedIngredients.first().unit)
    }

    @Test
    fun `invalid JSON returns Failure`() {
        val json = "{ broken json"
        val result = LlmResponseValidator.validateAndMap(json, "gemini-2.5-flash", "prompt-v1.0")

        assertTrue(result is LlmResponseValidator.ValidationResult.Failure)
    }

    @Test
    fun `empty title returns Failure`() {
        val json = """
            {
                "title": "",
                "servings": 2,
                "usedIngredients": [{ "name": "tuz" }],
                "steps": [{ "order": 1, "text": "Pişirin" }]
            }
        """.trimIndent()

        val result = LlmResponseValidator.validateAndMap(json, "gemini-2.5-flash", "prompt-v1.0")
        assertTrue(result is LlmResponseValidator.ValidationResult.Failure)
    }
}
