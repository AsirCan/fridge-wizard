package com.fridgewizard.app.domain.model

import com.fridgewizard.shared.measurement.MeasurementUnit

/**
 * Malzemenin geldiği kaynak (ROADMAP 9.3.4 tanıma veri sözleşmesi).
 * [PANTRY], kilerden otomatik katılan kalemleri işaretler (issue #21) —
 * kullanıcı hangi malzemenin nereden geldiğini görebilmelidir.
 */
enum class IngredientSource { IMAGE, BARCODE, OCR, USER, PANTRY }

/**
 * Doğrulanmış veya doğrulama bekleyen malzeme.
 * [confidence] yalnızca AI kaynaklı adaylarda dolu olur (0..1).
 */
data class Ingredient(
    val id: String,
    val name: String,
    val quantity: Double? = null,
    val unit: MeasurementUnit? = null,
    val source: IngredientSource = IngredientSource.USER,
    val confidence: Double? = null,
    val userVerified: Boolean = source == IngredientSource.USER,
) {
    val isLowConfidence: Boolean
        get() = confidence != null && confidence < LOW_CONFIDENCE_THRESHOLD

    companion object {
        /** Bu eşiğin altındaki AI sonuçları kesin sonuç gibi gösterilmez (ROADMAP ilke 2). */
        const val LOW_CONFIDENCE_THRESHOLD = 0.6
    }
}
