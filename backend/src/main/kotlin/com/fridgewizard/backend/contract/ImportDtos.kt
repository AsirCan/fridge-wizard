package com.fridgewizard.backend.contract

import kotlinx.serialization.Serializable

/**
 * Bağlantıdan tarif içe aktarma sözleşmesi (issue #150, ADR-0023).
 *
 * İstek yalnız adresi taşır; sayfayı BFF indirir ve ayrıştırır (ADR-0023
 * Karar 1). Adres **saklanmaz** (Karar 4).
 */
@Serializable
data class ImportRecipeRequest(
    val url: String? = null,
)

/**
 * Ayrıştırmanın ham sonucu.
 *
 * Malzemeler **dize** olarak dönüyor ("2 su bardağı un"): kanonik birime
 * çevirme istemcinin önizleme adımında yapılıyor (issue #150 kapsam maddesi) ve
 * kullanıcı orada düzeltebiliyor. Sunucunun tahminini kesinmiş gibi döndürmek,
 * düzeltilemeyen bir yanlış üretirdi.
 */
@Serializable
data class ImportedRecipeResponse(
    val title: String,
    val sourceUrl: String,
    val description: String? = null,
    val imageUrl: String? = null,
    val servings: Int? = null,
    val prepTimeMinutes: Int? = null,
    val cookTimeMinutes: Int? = null,
    val totalTimeMinutes: Int? = null,
    val ingredients: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
)
