package com.fridgewizard.app.testing

import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeIngredient
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.model.RecipeStep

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
    steps = listOf(RecipeStep(order = 1, text = "Pişir.")),
    difficulty = "easy",
    cuisine = "Türk mutfağı",
    dietTags = dietTags,
    allergenWarnings = emptyList(),
    safetyNotes = emptyList(),
)
