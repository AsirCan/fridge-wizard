package com.fridgewizard.app.domain.model

import com.fridgewizard.shared.measurement.MeasurementUnit

/** Tarif üretiminde desteklenen içerik dilleri. */
enum class RecipeLanguage(val code: String) {
    TURKISH("tr"),
    ENGLISH("en"),
}

data class RecipeStep(
    val order: Int,
    val text: String,
)

data class RecipeIngredient(
    val id: String,
    val name: String,
    val quantity: Double?,
    val unit: MeasurementUnit?,
)

/**
 * Tarif domain modeli (ROADMAP 10.1). Backend API kontratının
 * (qa/mock-backend — TestSprite koşusu №1 ile doğrulandı) domain karşılığıdır.
 */
data class Recipe(
    val id: String,
    val title: String,
    val description: String,
    val language: RecipeLanguage,
    val servings: Int,
    val prepTimeMinutes: Int,
    val cookTimeMinutes: Int,
    val usedIngredients: List<RecipeIngredient>,
    val missingIngredients: List<RecipeIngredient>,
    val steps: List<RecipeStep>,
    val difficulty: String,
    val cuisine: String,
    val dietTags: List<String>,
    val allergenWarnings: List<String>,
    val safetyNotes: List<String>,
) {
    val totalTimeMinutes: Int
        get() = prepTimeMinutes + cookTimeMinutes
}
