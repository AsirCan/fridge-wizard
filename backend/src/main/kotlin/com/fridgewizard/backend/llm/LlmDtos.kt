package com.fridgewizard.backend.llm

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Sağlayıcıdan bağımsız (LLM REST API v1beta / OpenAI / Gemini / Claude uyumlu) istek ve yanıt DTO'ları.
 */
@Serializable
data class LlmGenerateRequest(
    @SerialName("systemInstruction")
    val systemInstruction: LlmContent? = null,
    val contents: List<LlmContent>,
    val generationConfig: LlmGenerationConfig? = null,
)

@Serializable
data class LlmContent(
    val role: String? = null,
    val parts: List<LlmPart>,
)

@Serializable
data class LlmPart(
    val text: String? = null,
    /**
     * Satır içi ikili veri (görsel). Multimodal tanıma isteği görseli bu
     * alanla taşır (issue #3); metin isteklerinde null kalır.
     *
     * **Null alanların tel üzerine yazılmaması gerekir** — istemcinin JSON
     * yapılandırmasında `explicitNulls = false` bu yüzden var. Aksi halde her
     * metin parçası `"inlineData": null` taşır ve sağlayıcılar bunu geçersiz
     * parça sayabilir.
     */
    val inlineData: LlmInlineData? = null,
)

/** Base64 kodlu ikili içerik; Gemini `inline_data` karşılığı. */
@Serializable
data class LlmInlineData(
    val mimeType: String,
    val data: String,
)

/**
 * **Alanların varsayılan değeri bilinçli olarak yok.**
 *
 * kotlinx.serialization varsayılan değere eşit alanları kodlamaz
 * (`encodeDefaults = false`). `responseMimeType = "application/json"` bir
 * varsayılan olduğu sürece tel üzerine **hiç yazılmıyordu**; Gemini ise
 * `responseSchema`'yı ancak mime türü `application/json` olduğunda zorunlu
 * kılıyor. Yani yapısal çıktı istenmiş gibi görünüp istenmiyordu.
 *
 * Tarif akışında bu fark edilmemişti çünkü doğrulayıcı + onarım (issue #2)
 * hatayı yutuyor: model yine çoğunlukla JSON döndürdüğü için sonuç "çalışıyor"
 * görünüyordu. Varsayılanları kaldırmak, alanları her zaman kodlanır yapar.
 */
@Serializable
data class LlmGenerationConfig(
    val responseMimeType: String?,
    val responseSchema: LlmJsonSchema?,
    val temperature: Double?,
    /**
     * Gemini düşünen modeller için akıl yürütme bütçesi (issue #11).
     *
     * Yalnız bu alanda `= null` varsayılanı vardır: ortam değişkeni
     * tanımlanmadığında tel üzerine `"thinkingConfig": null` bile yazılmamalı,
     * anahtar bütünüyle atlanmalıdır ki sağlayıcı modelin kendi varsayılanını
     * uygulasın (`encodeDefaults = false` ve `explicitNulls = false`).
     */
    val thinkingConfig: LlmThinkingConfig? = null,
)

/**
 * Gemini `generationConfig.thinkingConfig` karşılığı (issue #11).
 *
 * [thinkingBudget] için varsayılan değer bilinçli olarak yoktur: `0` (düşünmeyi
 * kapat) geçerli ve en sık kullanılan değerdir; varsayılan `0` olsaydı
 * `encodeDefaults = false` nedeniyle `"thinkingBudget": 0` tel üzerine yazılmazdı.
 */
@Serializable
data class LlmThinkingConfig(
    val thinkingBudget: Int,
)

@Serializable
data class LlmJsonSchema(
    val type: String,
    val description: String? = null,
    val properties: Map<String, LlmJsonSchema>? = null,
    val items: LlmJsonSchema? = null,
    val required: List<String>? = null,
)

@Serializable
data class LlmGenerateResponse(
    val candidates: List<LlmCandidate>? = null,
    val usageMetadata: LlmUsageMetadata? = null,
    /**
     * Sağlayıcı isteği güvenlik nedeniyle **hiç işlemediyse** doldurulur.
     * `candidates` boş gelir; nedeni yalnız buradan okunabilir (issue #3).
     */
    val promptFeedback: LlmPromptFeedback? = null,
)

@Serializable
data class LlmPromptFeedback(
    val blockReason: String? = null,
)

@Serializable
data class LlmCandidate(
    val content: LlmContent? = null,
    val finishReason: String? = null,
)

@Serializable
data class LlmUsageMetadata(
    val promptTokenCount: Int? = null,
    val candidatesTokenCount: Int? = null,
    val totalTokenCount: Int? = null,
    /**
     * Gemini düşünen modellerin akıl yürütme tokenları (issue #11).
     * Sağlayıcı tarafından çıktı (output) token fiyatından faturalanır.
     */
    val thoughtsTokenCount: Int? = null,
)

@Serializable
data class RawLlmRecipeDto(
    val title: String? = null,
    val description: String? = null,
    val language: String? = null,
    val servings: Int? = null,
    val prepTimeMinutes: Int? = null,
    val cookTimeMinutes: Int? = null,
    val usedIngredients: List<RawLlmIngredientDto>? = null,
    val missingIngredients: List<RawLlmIngredientDto>? = null,
    val steps: List<RawLlmStepDto>? = null,
    val difficulty: String? = null,
    val cuisine: String? = null,
    val dietTags: List<String>? = null,
    val allergenWarnings: List<String>? = null,
    val safetyNotes: List<String>? = null,
    val disclaimer: String? = null,
)

@Serializable
data class RawLlmIngredientDto(
    val id: String? = null,
    val name: String? = null,
    val quantity: Double? = null,
    val unit: String? = null,
)

@Serializable
data class RawLlmStepDto(
    val order: Int? = null,
    val text: String? = null,
)
