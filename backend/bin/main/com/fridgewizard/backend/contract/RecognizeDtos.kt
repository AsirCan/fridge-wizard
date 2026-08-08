package com.fridgewizard.backend.contract

import kotlinx.serialization.Serializable

/** Malzeme tanıma isteği/yanıtı (ROADMAP §9.3.4 tanıma veri sözleşmesi). */
@Serializable
data class RecognizeRequest(
    val imageBase64: String? = null,
    val language: String? = null,
)

@Serializable
data class IngredientCandidate(
    val ingredientId: String,
    val displayName: String,
    val rawName: String,
    val category: String,
    val confidence: Double,
    /** İstemci eşiği 0.6; düşük güvenli sonuç kesin sonuç gibi gösterilmez. */
    val lowConfidence: Boolean,
    val estimatedQuantity: Double? = null,
    val estimatedUnit: String? = null,
    val source: String,
    val userVerified: Boolean,
)

@Serializable
data class RecognizeResponse(
    val candidates: List<IngredientCandidate>,
    /** Görsel saklama politikası; gizlilik beyanının tel üzerindeki karşılığı. */
    val imageRetention: String,
    val schemaVersion: String,
    val generatedAt: String,
)
