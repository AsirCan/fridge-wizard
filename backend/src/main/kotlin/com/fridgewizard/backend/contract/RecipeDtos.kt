package com.fridgewizard.backend.contract

import kotlinx.serialization.Serializable

/**
 * Tarif üretim isteği/yanıtı (ROADMAP §10.2). Alan adları QA mock fikstürüyle
 * ve istemcinin `RecipeDtos` tipleriyle birebir aynıdır.
 *
 * Not: `quantity`/`unit` gibi alanlar isteğe bağlıdır; doğrulama
 * [com.fridgewizard.backend.validation.RecipeRequestValidator] içindedir.
 * Burada tipler bilerek gevşektir — eksik/bozuk alanlar 400 `INVALID_JSON`
 * yerine anlamlı doğrulama koduyla reddedilmelidir.
 */
@Serializable
data class IngredientInput(
    val name: String? = null,
    val quantity: Double? = null,
    val unit: String? = null,
)

@Serializable
data class GenerateRecipeRequest(
    val ingredients: List<IngredientInput>? = null,
    val language: String? = null,
    val servings: Int? = null,
    val maxTimeMinutes: Int? = null,
    val allergens: List<String>? = null,
    val dietTags: List<String>? = null,
    val cuisine: String? = null,
)

@Serializable
data class UsedIngredient(
    val id: String,
    val name: String,
    val quantity: Double? = null,
    /** Yanıt her zaman kanonik birimi taşır (normalizasyon sözleşmesi). */
    val unit: String? = null,
)

@Serializable
data class RecipeStep(val order: Int, val text: String)

@Serializable
data class AiMetadata(
    val provider: String,
    val promptVersion: String,
    val schemaVersion: String,
    val generatedAt: String,
)

@Serializable
data class RecipeResponse(
    val id: String,
    val title: String,
    val description: String,
    val language: String,
    val servings: Int,
    val prepTimeMinutes: Int,
    val cookTimeMinutes: Int,
    val totalTimeMinutes: Int,
    val usedIngredients: List<UsedIngredient>,
    val missingIngredients: List<UsedIngredient>,
    val steps: List<RecipeStep>,
    val difficulty: String,
    val cuisine: String,
    val dietTags: List<String>,
    val allergenWarnings: List<String>,
    /** Zorunlu ve boş olamaz (issue #10 feragat guardrail'i). */
    val safetyNotes: List<String>,
    val disclaimer: String,
    val ai: AiMetadata,
)

@Serializable
data class HealthResponse(
    val status: String,
    val service: String,
    val schemaVersion: String,
    /**
     * Kotanın o an hangi biçimde uygulandığı (issue #82).
     *
     * Paylaşılan sayaca ulaşılamayan bir örnek isteklere sağlıklı yanıt vermeye
     * devam eder; bu alan olmadan degrade mod ancak fatura büyüdüğünde fark
     * edilirdi. Rollout sırasında izlenecek metrik listesindedir.
     */
    val quotaMode: String,
)
