package com.fridgewizard.app.data.remote

import com.fridgewizard.app.data.remote.dto.AiMetadataDto
import com.fridgewizard.app.data.remote.dto.RecipeDto
import com.fridgewizard.app.data.remote.dto.RecipeIngredientDto
import com.fridgewizard.app.data.remote.dto.RecipeRequestDto
import com.fridgewizard.app.data.remote.dto.RecipeStepDto
import com.fridgewizard.app.data.remote.dto.RequestIngredientDto
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeRequest
import com.fridgewizard.app.core.model.RecipeStep
import java.util.Locale

fun RecipeRequest.toDto(): RecipeRequestDto = RecipeRequestDto(
    ingredients = ingredients.map {
        RequestIngredientDto(name = it.name, quantity = it.quantity, unit = it.unit?.canonical)
    },
    language = language.code,
    servings = servings,
    maxTimeMinutes = maxTimeMinutes,
    dietTags = dietTags,
    allergens = allergens,
    cuisine = cuisine,
)

/** Domain tarifini kontrat DTO'suna çevirir (geçmiş payload'ı gibi yerel saklama için). */
fun Recipe.toDto(): RecipeDto = RecipeDto(
    id = id,
    title = title,
    description = description,
    language = language.code,
    servings = servings,
    prepTimeMinutes = prepTimeMinutes,
    cookTimeMinutes = cookTimeMinutes,
    usedIngredients = usedIngredients.map { it.toDto() },
    missingIngredients = missingIngredients.map { it.toDto() },
    steps = steps.map { RecipeStepDto(order = it.order, text = it.text) },
    difficulty = difficulty,
    cuisine = cuisine,
    dietTags = dietTags,
    allergenWarnings = allergenWarnings,
    safetyNotes = safetyNotes,
    ai = if (promptVersion != null || schemaVersion != null) {
        AiMetadataDto(
            promptVersion = promptVersion,
            schemaVersion = schemaVersion,
        )
    } else {
        null
    },
)

private fun RecipeIngredient.toDto(): RecipeIngredientDto = RecipeIngredientDto(
    id = id,
    name = name,
    quantity = quantity,
    unit = unit?.canonical,
)

/**
 * Şemaya uymayan içerikte [IllegalArgumentException] fırlatır; çağıran InvalidResponse'a eşler.
 *
 * `en-US` veya `tr_TR` gibi BCP-47 bölge etiketli değerler desteklenen birincil
 * dil koduna (`en` / `tr`) indirgenir; bilinmeyen diller yine istisna atar.
 */
fun RecipeDto.toDomain(): Recipe {
    val recipeLanguage = parseRecipeLanguage(language)
    return Recipe(
        id = id,
        title = title,
        description = description,
        language = recipeLanguage,
        servings = servings,
        prepTimeMinutes = prepTimeMinutes,
        cookTimeMinutes = cookTimeMinutes,
        usedIngredients = usedIngredients.map { it.toDomain() },
        missingIngredients = missingIngredients.map { it.toDomain() },
        steps = steps.map { RecipeStep(order = it.order, text = it.text) },
        difficulty = difficulty,
        cuisine = cuisine,
        dietTags = dietTags,
        allergenWarnings = allergenWarnings,
        safetyNotes = safetyNotes,
        promptVersion = ai?.promptVersion?.trim()?.takeIf { it.isNotEmpty() },
        schemaVersion = ai?.schemaVersion?.trim()?.takeIf { it.isNotEmpty() },
    )
}

private fun parseRecipeLanguage(raw: String): RecipeLanguage {
    val primary = raw.trim().lowercase(Locale.ROOT).substringBefore('-').substringBefore('_')
    return RecipeLanguage.entries.firstOrNull { it.code == primary }
        ?: throw IllegalArgumentException("Unknown recipe language: $raw")
}

private fun RecipeIngredientDto.toDomain(): RecipeIngredient = RecipeIngredient(
    id = id ?: "ing-${name.lowercase().hashCode()}",
    name = name,
    quantity = quantity,
    unit = unit?.let { MeasurementUnit.fromRaw(it) },
)
