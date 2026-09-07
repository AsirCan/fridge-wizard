package com.fridgewizard.app.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * Bağlantıdan tarif içe aktarma sözleşmesinin istemci tarafı (issue #150,
 * ADR-0023).
 *
 * Sunucudaki `ImportRecipeRequest` / `ImportedRecipeResponse` ile birebir;
 * `backend-contract` işi ikisini aynı kontrata karşı koşuyor.
 */
@Serializable
data class ImportRecipeRequestDto(
    val url: String,
)

/**
 * Malzemeler **dize** olarak geliyor ("2 su bardağı un") ve bu bilinçli:
 * kanonik birime çevirme önizleme adımında, kullanıcının düzeltebileceği yerde
 * yapılıyor (ADR-0023).
 *
 * Varsayılanlar istemci tarafında: alanı henüz yayımlamayan bir sunucu sürümü
 * yanıtı çözümlenemez hâle getirmemeli — `RecognitionResponseDto` ile aynı
 * gerekçe.
 */
@Serializable
data class ImportedRecipeDto(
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
