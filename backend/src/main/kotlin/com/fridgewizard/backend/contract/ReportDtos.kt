package com.fridgewizard.backend.contract

import kotlinx.serialization.Serializable

/**
 * AI içerik bildirimi isteği (`POST /api/v1/reports`, issue #235, ADR-0025).
 *
 * **Gizlilik sınırı:** Yalnızca AI tarafından üretilen tarifin metni, bildirim
 * kategorisi, isteğe bağlı kısa açıklama ve model/şema sürüm metaverisi
 * alınır. Kullanıcının buzdolabı malzemeleri, alerjen profili, diyet/mutfak
 * tercihleri ve kullanıcı/cihaz kimliği bu sözleşmede **yer almaz**.
 *
 * Alan tipleri [GenerateRecipeRequest] ile aynı nedenle gevşek tutulur: eksik
 * veya geçersiz alanlar 400 `INVALID_JSON` yerine anlamlı doğrulama koduyla
 * ([com.fridgewizard.backend.validation.ReportRequestValidator]) reddedilir.
 */
@Serializable
data class ReportRequest(
    val reason: String? = null,
    val comment: String? = null,
    val promptVersion: String? = null,
    val schemaVersion: String? = null,
    val language: String? = null,
    val recipe: ReportedRecipe? = null,
)

/**
 * Bildirilen AI tarifinin metni.
 *
 * [ingredients] kullanıcının buzdolabındaki girdi listesi **değil**, AI'ın
 * ürettiği tarifte yazan malzeme adları ve miktarlarıdır.
 */
@Serializable
data class ReportedRecipe(
    val title: String? = null,
    val description: String? = null,
    val ingredients: List<ReportedRecipeIngredient>? = null,
    val steps: List<String>? = null,
    val allergenWarnings: List<String>? = null,
)

@Serializable
data class ReportedRecipeIngredient(
    val name: String? = null,
    val quantity: Double? = null,
    val unit: String? = null,
)

/** `202 Accepted` yanıt gövdesi. */
@Serializable
data class ReportResponse(
    val reportId: String,
    val status: String,
) {
    companion object {
        const val STATUS_ACCEPTED = "accepted"
    }
}
