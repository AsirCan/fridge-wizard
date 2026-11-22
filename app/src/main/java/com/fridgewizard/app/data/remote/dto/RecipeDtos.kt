package com.fridgewizard.app.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * Backend API kontratının (TestSprite koşusu №1 ile doğrulandı) DTO karşılıkları.
 * Bilinmeyen alanlar geriye dönük uyumluluk için yok sayılır (ignoreUnknownKeys).
 */
@Serializable
data class RecipeRequestDto(
    val ingredients: List<RequestIngredientDto>,
    val language: String,
    val servings: Int,
    val maxTimeMinutes: Int? = null,
    val dietTags: List<String> = emptyList(),
    val allergens: List<String> = emptyList(),
    val cuisine: String? = null,
)

@Serializable
data class RequestIngredientDto(
    val name: String,
    val quantity: Double? = null,
    val unit: String? = null,
)

@Serializable
data class AiMetadataDto(
    val provider: String? = null,
    val promptVersion: String? = null,
    val schemaVersion: String? = null,
    val generatedAt: String? = null,
)

@Serializable
data class RecipeDto(
    val id: String,
    val title: String,
    val description: String,
    val language: String,
    val servings: Int,
    val prepTimeMinutes: Int,
    val cookTimeMinutes: Int,
    val totalTimeMinutes: Int? = null,
    val usedIngredients: List<RecipeIngredientDto> = emptyList(),
    val missingIngredients: List<RecipeIngredientDto> = emptyList(),
    val steps: List<RecipeStepDto> = emptyList(),
    val difficulty: String = "",
    val cuisine: String = "",
    val dietTags: List<String> = emptyList(),
    val allergenWarnings: List<String> = emptyList(),
    val safetyNotes: List<String> = emptyList(),
    val ai: AiMetadataDto? = null,
)

@Serializable
data class RecipeIngredientDto(
    val id: String? = null,
    val name: String,
    val quantity: Double? = null,
    val unit: String? = null,
)

@Serializable
data class RecipeStepDto(
    val order: Int,
    val text: String,
)

@Serializable
data class ErrorResponseDto(val error: ErrorBodyDto)

@Serializable
data class ErrorBodyDto(val code: String, val message: String = "")
