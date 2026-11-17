package com.fridgewizard.backend.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * LLM yanıt doğrulayıcısının kimlik üretim sözleşmesi.
 *
 * Başlığın ilk 6 baytından kimlik türetme eski davranışında aynı ön ekli
 * tarifler ("Fırında Tavuk" / "Fırında Makarna") aynı kimliği alıp yerel
 * veritabanında birbirini eziyordu; kimlikler başlığa değil üretime bağlı
 * olmalıdır.
 */
class LlmResponseValidatorIdTest {

    private fun validJson(title: String): String = """
        {
            "title": "$title",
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

    @Test
    fun `ilk 6 bayti ayni olan basliklar farkli kimlik alir`() {
        val first = LlmResponseValidator.validateAndMap(
            validJson("Fırında Tavuk"),
            "gemini-2.5-flash",
            "prompt-v1.0",
        )
        val second = LlmResponseValidator.validateAndMap(
            validJson("Fırında Makarna"),
            "gemini-2.5-flash",
            "prompt-v1.0",
        )

        assertTrue(first is LlmResponseValidator.ValidationResult.Success)
        assertTrue(second is LlmResponseValidator.ValidationResult.Success)
        val firstId = (first as LlmResponseValidator.ValidationResult.Success).response.id
        val secondId = (second as LlmResponseValidator.ValidationResult.Success).response.id
        assertNotEquals(firstId, secondId)
    }

    @Test
    fun `uretilen kimlik rcp-llm- oneki ile baslar`() {
        val result = LlmResponseValidator.validateAndMap(
            validJson("Fırında Tavuk"),
            "gemini-2.5-flash",
            "prompt-v1.0",
        )

        assertTrue(result is LlmResponseValidator.ValidationResult.Success)
        val id = (result as LlmResponseValidator.ValidationResult.Success).response.id
        assertTrue("Kimlik rcp-llm- ile başlamalı: $id", id.startsWith("rcp-llm-"))
    }

    @Test
    fun `enjekte edilen uretici ile kimlik tam olarak rcp-llm-sabit olur`() {
        val result = LlmResponseValidator.validateAndMap(
            jsonString = validJson("Fırında Tavuk"),
            provider = "gemini-2.5-flash",
            promptVersion = "prompt-v1.0",
            idGenerator = { "sabit" },
        )

        assertTrue(result is LlmResponseValidator.ValidationResult.Success)
        val response = (result as LlmResponseValidator.ValidationResult.Success).response
        assertEquals("rcp-llm-sabit", response.id)
    }

    @Test
    fun `ayni baslik iki kez dogrulandiginda iki farkli kimlik uretir`() {
        val json = validJson("Fırında Tavuk")
        val first = LlmResponseValidator.validateAndMap(json, "gemini-2.5-flash", "prompt-v1.0")
        val second = LlmResponseValidator.validateAndMap(json, "gemini-2.5-flash", "prompt-v1.0")

        assertTrue(first is LlmResponseValidator.ValidationResult.Success)
        assertTrue(second is LlmResponseValidator.ValidationResult.Success)
        val firstId = (first as LlmResponseValidator.ValidationResult.Success).response.id
        val secondId = (second as LlmResponseValidator.ValidationResult.Success).response.id
        assertNotEquals(firstId, secondId)
    }
}
