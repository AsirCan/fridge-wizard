package com.fridgewizard.app.data.remote

import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.data.remote.dto.RecipeDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Gerçek backend yanıt biçimindeki [RecipeDto] -> `Recipe` eşleme testleri
 * (issue #235).
 */
class RecipeDtoMappersTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `gercek backend yanitindaki ai nesnesinden promptVersion ve schemaVersion tasinir`() {
        val backendPayload = """
            {
              "id": "rcp-live-1",
              "title": "Fırında Sebzeli Tavuk",
              "description": "Pratik akşam yemeği",
              "language": "tr",
              "servings": 4,
              "prepTimeMinutes": 15,
              "cookTimeMinutes": 35,
              "totalTimeMinutes": 50,
              "usedIngredients": [{"id": "i1", "name": "tavuk", "quantity": 500, "unit": "g"}],
              "missingIngredients": [],
              "steps": [{"order": 1, "text": "Fırını 190 dereceye ısıtın."}],
              "difficulty": "easy",
              "cuisine": "Türk mutfağı",
              "dietTags": [],
              "allergenWarnings": [],
              "safetyNotes": ["Tavuğun iyice piştiğinden emin olun."],
              "disclaimer": "AI tarafından üretilmiştir.",
              "ai": {
                "provider": "gemini",
                "promptVersion": "recipe-prompt-v3",
                "schemaVersion": "1.2",
                "generatedAt": "2026-11-22T15:00:00Z"
              }
            }
        """.trimIndent()

        val recipe = json.decodeFromString(RecipeDto.serializer(), backendPayload).toDomain()

        assertEquals("recipe-prompt-v3", recipe.promptVersion)
        assertEquals("1.2", recipe.schemaVersion)
        assertEquals(RecipeLanguage.TURKISH, recipe.language)

        // Geçmişte JSON olarak saklanıp geri okunduğunda (toDto -> toDomain) sürümler korunur.
        val roundTripped = json.decodeFromString(
            RecipeDto.serializer(),
            json.encodeToString(RecipeDto.serializer(), recipe.toDto()),
        ).toDomain()
        assertEquals("recipe-prompt-v3", roundTripped.promptVersion)
        assertEquals("1.2", roundTripped.schemaVersion)
    }

    @Test
    fun `ai nesnesi eksik veya bos surum tasidiginda null doner`() {
        val mockPayload = """
            {
              "id": "rcp-mock-1",
              "title": "Menemen",
              "description": "Hızlı kahvaltı",
              "language": "tr",
              "servings": 2,
              "prepTimeMinutes": 5,
              "cookTimeMinutes": 10,
              "steps": [{"order": 1, "text": "Pişirin."}],
              "safetyNotes": ["Yumurtayı iyice pişirin."],
              "ai": {
                "provider": "mock",
                "promptVersion": "   ",
                "schemaVersion": ""
              }
            }
        """.trimIndent()

        val recipe = json.decodeFromString(RecipeDto.serializer(), mockPayload).toDomain()

        assertNull(recipe.promptVersion)
        assertNull(recipe.schemaVersion)
    }
}
