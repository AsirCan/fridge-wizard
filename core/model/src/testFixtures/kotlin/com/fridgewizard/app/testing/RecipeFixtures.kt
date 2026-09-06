package com.fridgewizard.app.testing

import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeStep

/** Testlerde kullanılan örnek tarif; alanlar senaryoya göre ezilebilir. */
fun sampleRecipe(
    id: String = "rcp-1",
    title: String = "Tarif $id",
    servings: Int = 2,
    language: RecipeLanguage = RecipeLanguage.TURKISH,
    usedIngredients: List<RecipeIngredient> = listOf(
        RecipeIngredient(id = "ing-1", name = "yumurta", quantity = 3.0, unit = MeasurementUnit.PIECE),
    ),
    missingIngredients: List<RecipeIngredient> = emptyList(),
    dietTags: List<String> = emptyList(),
    steps: List<RecipeStep> = listOf(RecipeStep(order = 1, text = "Pişir.")),
): Recipe = Recipe(
    id = id,
    title = title,
    description = "Açıklama",
    language = language,
    servings = servings,
    prepTimeMinutes = 10,
    cookTimeMinutes = 15,
    usedIngredients = usedIngredients,
    missingIngredients = missingIngredients,
    steps = steps,
    difficulty = "easy",
    cuisine = "Türk mutfağı",
    dietTags = dietTags,
    allergenWarnings = emptyList(),
    safetyNotes = emptyList(),
)
