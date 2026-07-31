package com.fridgewizard.app.domain.model

/**
 * Tarif üretim isteği (ROADMAP 10.2 girdi sözleşmesi).
 *
 * Sınır değerleri istemci ile sunucunun ortak sözleşmesidir ve
 * [com.fridgewizard.shared.contract.RecipeRequestLimits] içinde tek kaynaktan
 * tanımlanır (ADR-0006 Karar 3); ihlaller
 * [com.fridgewizard.shared.contract.ValidationCode] üretir.
 */
data class RecipeRequest(
    val ingredients: List<Ingredient>,
    val language: RecipeLanguage,
    val servings: Int,
    val maxTimeMinutes: Int? = null,
    val dietTags: List<String> = emptyList(),
    val allergens: List<String> = emptyList(),
    /** Tercih edilen mutfak (kanonik id veya serbest metin); null = tercih yok (issue #23). */
    val cuisine: String? = null,
)
