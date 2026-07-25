package com.fridgewizard.app.domain.model

/**
 * Tarif üretim isteği (ROADMAP 10.2 girdi sözleşmesi).
 * Sınır değerleri backend API kontratıyla birebir aynıdır;
 * ihlaller [com.fridgewizard.app.core.common.ValidationCode] üretir.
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
) {
    companion object {
        const val MAX_INGREDIENTS = 50
        const val MAX_INGREDIENT_NAME_LENGTH = 80
        const val MAX_ALLERGENS = 10
        const val MAX_PREFERENCE_LENGTH = 40
        val SERVINGS_RANGE = 1..12
        val MAX_TIME_RANGE = 5..480
    }
}
