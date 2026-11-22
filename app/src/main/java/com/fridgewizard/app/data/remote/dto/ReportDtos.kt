package com.fridgewizard.app.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * AI içerik bildirimi sözleşmesinin istemci tarafı (`POST /api/v1/reports`,
 * issue #235, ADR-0025).
 *
 * Alan adları sunucudaki `ReportRequest` / `ReportResponse` ile birebir
 * aynıdır. **Gizlilik sınırı:** kullanıcının buzdolabı malzemeleri, alerjen
 * profili, diyet tercihleri ve kimliği bu DTO'da yapısal olarak bulunmaz
 * (`PrivacyPolicyClaimsTest` bunu kapıya bağlar).
 */
@Serializable
data class ReportRequestDto(
    val reason: String,
    val comment: String? = null,
    val promptVersion: String,
    val schemaVersion: String,
    val language: String,
    val recipe: ReportedRecipeDto,
)

/** Bildirilen AI tarifinin metni (kullanıcı girdisi değil, model çıktısı). */
@Serializable
data class ReportedRecipeDto(
    val title: String,
    val description: String = "",
    val ingredients: List<ReportedRecipeIngredientDto> = emptyList(),
    val steps: List<String> = emptyList(),
    val allergenWarnings: List<String> = emptyList(),
)

@Serializable
data class ReportedRecipeIngredientDto(
    val name: String,
    val quantity: Double? = null,
    val unit: String? = null,
)

/** `202 Accepted` yanıt gövdesi. */
@Serializable
data class ReportResponseDto(
    val reportId: String,
    val status: String = "accepted",
)
