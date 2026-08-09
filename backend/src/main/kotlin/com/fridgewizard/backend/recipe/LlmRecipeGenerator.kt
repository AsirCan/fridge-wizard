package com.fridgewizard.backend.recipe

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import com.fridgewizard.backend.contract.RecipeResponse
import com.fridgewizard.backend.llm.LlmCostReporter
import com.fridgewizard.backend.llm.LlmGenerateRequest
import com.fridgewizard.backend.llm.LlmGenerateResponse
import com.fridgewizard.backend.llm.LlmGenerationConfig
import com.fridgewizard.backend.llm.LlmPromptBuilder
import com.fridgewizard.backend.llm.LlmRecipeSchema
import com.fridgewizard.backend.validation.LlmResponseValidator
import com.fridgewizard.backend.validation.ValidatedRecipeRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import java.time.Instant

/**
 * Sağlayıcıdan bağımsız canlı LLM (Gemini / OpenAI / Claude) REST API entegrasyonuna sahip tarif üreteci (issue #2).
 * Sürümlenmiş prompt, Structured Outputs (JSON Schema), TR birim normalizasyonu
 * ve azami 1 kontrollü Repair/Retry mekanizması içerir.
 */
class LlmRecipeGenerator(
    private val apiKey: String,
    private val modelName: String = DEFAULT_MODEL,
    private val client: HttpClient,
    private val clock: () -> Instant = Instant::now,
    /**
     * Token kullanımını ve tahmini maliyeti yapılandırılmış log'a yazar
     * (issue #1 — istek başı maliyet kabul ölçütü).
     */
    private val costReporter: LlmCostReporter = LlmCostReporter.fromEnvironment(modelName),
) : RecipeGenerator {

    private val logger = LoggerFactory.getLogger(LlmRecipeGenerator::class.java)

    override fun generate(request: ValidatedRecipeRequest): RecipeResponse = runBlocking {
        val systemInstruction = LlmPromptBuilder.buildSystemInstruction()
        val userContent = LlmPromptBuilder.buildUserContent(request)
        val schema = LlmRecipeSchema.buildSchema()

        val generationConfig = LlmGenerationConfig(
            responseMimeType = "application/json",
            responseSchema = schema,
            temperature = 0.2,
        )

        val llmRequest = LlmGenerateRequest(
            systemInstruction = systemInstruction,
            contents = listOf(userContent),
            generationConfig = generationConfig,
        )

        val endpoint = "$BASE_URL/models/$modelName:generateContent?key=$apiKey"

        val firstResponseText = try {
            val httpResponse = client.post(endpoint) {
                contentType(ContentType.Application.Json)
                setBody(llmRequest)
            }
            val body = httpResponse.body<LlmGenerateResponse>()
            val text = body.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            costReporter.report(body.usageMetadata, attempt = 1, succeeded = !text.isNullOrBlank())
            text
        } catch (e: Exception) {
            logger.error("LLM API isteği başarısız oldu", e)
            throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "LLM API isteği başarısız oldu: ${e.message}")
        }

        if (firstResponseText.isNullOrBlank()) {
            logger.warn("LLM boş yanıt döndürdü")
            throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "LLM boş yanıt döndürdü")
        }

        // 1. Doğrulama adımı
        when (val result = LlmResponseValidator.validateAndMap(firstResponseText, modelName, PROMPT_VERSION, clock)) {
            is LlmResponseValidator.ValidationResult.Success -> return@runBlocking result.response
            is LlmResponseValidator.ValidationResult.Failure -> {
                logger.warn("İlk LLM yanıtı doğrulamadan geçemedi: ${result.reason}. Repair isteği atılıyor...")

                // 2. Kontrollü Repair / Retry isteği (Max 1)
                val repairContent = LlmPromptBuilder.buildRepairContent(firstResponseText, result.reason)
                val repairRequest = LlmGenerateRequest(
                    systemInstruction = systemInstruction,
                    contents = listOf(userContent, repairContent),
                    generationConfig = generationConfig,
                )

                val secondResponseText = try {
                    val httpResponse = client.post(endpoint) {
                        contentType(ContentType.Application.Json)
                        setBody(repairRequest)
                    }
                    val body = httpResponse.body<LlmGenerateResponse>()
                    val text = body.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                    // Onarım denemesi maliyeti ikiye katlar; ayrı raporlanır ki
                    // onarım oranı tek başına izlenebilsin.
                    costReporter.report(body.usageMetadata, attempt = 2, succeeded = !text.isNullOrBlank())
                    text
                } catch (e: Exception) {
                    logger.error("LLM Repair isteği başarısız oldu", e)
                    throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "LLM Repair isteği başarısız oldu: ${e.message}")
                }

                if (secondResponseText.isNullOrBlank()) {
                    throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "LLM Repair boş yanıt döndürdü")
                }

                when (val secondResult = LlmResponseValidator.validateAndMap(secondResponseText, modelName, PROMPT_VERSION, clock)) {
                    is LlmResponseValidator.ValidationResult.Success -> return@runBlocking secondResult.response
                    is LlmResponseValidator.ValidationResult.Failure -> {
                        logger.error("LLM Repair yanıtı da doğrulamadan geçemedi: ${secondResult.reason}")
                        throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "LLM Repair yanıtı da doğrulamadan geçemedi: ${secondResult.reason}")
                    }
                }
            }
        }
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-2.5-flash"
        const val PROMPT_VERSION = "prompt-v1.0"
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    }
}
