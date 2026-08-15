package com.fridgewizard.app.data.remote.dto

import kotlinx.serialization.Serializable

/** Malzeme tanıma kontratının DTO karşılıkları (recognition-v1). */
@Serializable
data class RecognizeRequestDto(
    val imageBase64: String,
    val language: String,
)

@Serializable
data class RecognitionResponseDto(
    val candidates: List<RecognitionCandidateDto> = emptyList(),
    val imageRetention: String = "",
    val schemaVersion: String = "",
    /**
     * Boş aday listesinin nedeni (issue #3): `ok` · `no-food` · `unclear`.
     *
     * Varsayılan **istemci tarafında** bilinçli: alanı tanımayan eski bir
     * sunucuyla konuşulduğunda yanıt çözümlenemez hale gelmemeli.
     */
    val outcome: String = "ok",
)

@Serializable
data class RecognitionCandidateDto(
    val ingredientId: String? = null,
    val displayName: String,
    val rawName: String = "",
    val category: String = "",
    val confidence: Double,
    val lowConfidence: Boolean = false,
    val estimatedQuantity: Double? = null,
    val estimatedUnit: String? = null,
    val source: String = "image",
    val userVerified: Boolean = false,
)
