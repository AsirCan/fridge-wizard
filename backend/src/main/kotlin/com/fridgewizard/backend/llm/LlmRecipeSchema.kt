package com.fridgewizard.backend.llm

/**
 * Sağlayıcıdan bağımsız Structured Outputs için `recipe-v1` sürüm kodlu JSON Schema üreticisi.
 */
object LlmRecipeSchema {

    const val SCHEMA_VERSION = "recipe-v1"

    fun buildSchema(): LlmJsonSchema {
        val ingredientSchema = LlmJsonSchema(
            type = "OBJECT",
            properties = mapOf(
                "id" to LlmJsonSchema(type = "STRING"),
                "name" to LlmJsonSchema(type = "STRING"),
                "quantity" to LlmJsonSchema(type = "NUMBER"),
                "unit" to LlmJsonSchema(type = "STRING"),
            ),
            required = listOf("id", "name"),
        )

        val stepSchema = LlmJsonSchema(
            type = "OBJECT",
            properties = mapOf(
                "order" to LlmJsonSchema(type = "INTEGER"),
                "text" to LlmJsonSchema(type = "STRING"),
            ),
            required = listOf("order", "text"),
        )

        return LlmJsonSchema(
            type = "OBJECT",
            description = "Tarif yanit semasi",
            properties = mapOf(
                "title" to LlmJsonSchema(type = "STRING"),
                "description" to LlmJsonSchema(type = "STRING"),
                "servings" to LlmJsonSchema(type = "INTEGER"),
                "prepTimeMinutes" to LlmJsonSchema(type = "INTEGER"),
                "cookTimeMinutes" to LlmJsonSchema(type = "INTEGER"),
                "usedIngredients" to LlmJsonSchema(type = "ARRAY", items = ingredientSchema),
                "missingIngredients" to LlmJsonSchema(type = "ARRAY", items = ingredientSchema),
                "steps" to LlmJsonSchema(type = "ARRAY", items = stepSchema),
                "difficulty" to LlmJsonSchema(type = "STRING"),
                "cuisine" to LlmJsonSchema(type = "STRING"),
                "dietTags" to LlmJsonSchema(type = "ARRAY", items = LlmJsonSchema(type = "STRING")),
                "allergenWarnings" to LlmJsonSchema(type = "ARRAY", items = LlmJsonSchema(type = "STRING")),
                "safetyNotes" to LlmJsonSchema(type = "ARRAY", items = LlmJsonSchema(type = "STRING")),
            ),
            required = listOf(
                "title",
                "servings",
                "prepTimeMinutes",
                "cookTimeMinutes",
                "usedIngredients",
                "steps",
            ),
        )
    }
}
