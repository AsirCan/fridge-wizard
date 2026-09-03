package com.fridgewizard.backend.recognition

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import com.fridgewizard.backend.contract.RecognizeResponse
import com.fridgewizard.backend.llm.LlmHttp
import com.fridgewizard.backend.llm.LlmCostReporter
import com.fridgewizard.backend.llm.LlmGenerateRequest
import com.fridgewizard.backend.llm.LlmGenerateResponse
import com.fridgewizard.backend.llm.LlmGenerationConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import org.slf4j.LoggerFactory
import java.time.Instant

/**
 * Gerçek görsel tanıma: Gemini multimodal (issue #3).
 *
 * Akış [com.fridgewizard.backend.recipe.LlmRecipeGenerator] ile aynı iskelete
 * oturuyor — sürümlenmiş prompt, Structured Outputs, azami **bir** onarım
 * denemesi, token/maliyet raporu — çünkü iki yol da aynı sorunları yaşıyor ve
 * ikinci bir kalıp öğrenmeye değmez.
 *
 * Üç şey burada farklı ve üçü de görselden geliyor:
 *
 * 1. **Onarımda görsel yeniden gönderilmez.** İlk istekteki parça bağlamda
 *    zaten var; görseli tekrar göndermek en pahalı girdiyi ikiye katlardı.
 * 2. **Safety reddi ayrı ele alınır.** Görsel, metinden çok daha kolay safety
 *    filtresine takılır (ör. içinde insan olan bir mutfak fotoğrafı). Bu bir
 *    "üretim hatası" değil; kullanıcıya `CONTENT_BLOCKED` ile anlaşılır bir
 *    mesaj döner.
 * 3. **Boş sonuç hata değildir.** Duvar fotoğrafı çeken kullanıcıya hata
 *    ekranı göstermek yanlış; yanıt `outcome` ile döner.
 */
class LlmIngredientRecognizer(
    private val apiKey: String,
    private val modelName: String = DEFAULT_MODEL,
    private val client: HttpClient,
    private val clock: () -> Instant = Instant::now,
    private val costReporter: LlmCostReporter = LlmCostReporter.fromEnvironment(modelName),
) : IngredientRecognizer {

    private val logger = LoggerFactory.getLogger(LlmIngredientRecognizer::class.java)

    override suspend fun recognize(request: RecognitionRequest): RecognizeResponse {
        val language = if (request.language == "tr") "tr" else "en"
        val systemInstruction = RecognitionPromptBuilder.buildSystemInstruction()
        val userContent = RecognitionPromptBuilder.buildUserContent(request.imageBase64, language)
        val generationConfig = LlmGenerationConfig(
            responseMimeType = "application/json",
            responseSchema = RecognitionSchema.buildSchema(),
            // Tanıma bir yaratıcılık işi değil; düşük sıcaklık aynı fotoğrafa
            // aynı yanıtı verme olasılığını artırır.
            temperature = 0.1,
        )

        val firstText = call(
            LlmGenerateRequest(
                systemInstruction = systemInstruction,
                contents = listOf(userContent),
                generationConfig = generationConfig,
            ),
            attempt = 1,
        )

        when (val result = RecognitionResponseValidator.validateAndMap(firstText, language, clock)) {
            is RecognitionResponseValidator.Result.Success -> return result.response
            is RecognitionResponseValidator.Result.Failure -> {
                logger.warn("Tanıma yanıtı doğrulanamadı: {}. Onarım deneniyor.", result.reason)

                val repairText = call(
                    LlmGenerateRequest(
                        systemInstruction = systemInstruction,
                        contents = listOf(
                            userContent,
                            RecognitionPromptBuilder.buildRepairContent(firstText, result.reason),
                        ),
                        generationConfig = generationConfig,
                    ),
                    attempt = 2,
                )

                return when (
                    val repaired =
                        RecognitionResponseValidator.validateAndMap(repairText, language, clock)
                ) {
                    is RecognitionResponseValidator.Result.Success -> repaired.response
                    is RecognitionResponseValidator.Result.Failure -> {
                        logger.error("Onarım yanıtı da doğrulanamadı: {}", repaired.reason)
                        throw ApiException(
                            ApiErrorCode.AI_GENERATION_FAILED,
                            "Tanıma yanıtı doğrulanamadı.",
                        )
                    }
                }
            }
        }
    }

    private suspend fun call(request: LlmGenerateRequest, attempt: Int): String {
        val body = try {
            // Anahtar başlıkta taşınır; sorgu dizesindeki bir sır hata
            // mesajlarına düşebilir (issue #11).
            val httpResponse = client.post("$BASE_URL/models/$modelName:generateContent") {
                header(LlmHttp.API_KEY_HEADER, apiKey)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
            LlmHttp.ensureSuccess(httpResponse, "Tanıma isteği")
            httpResponse.body<LlmGenerateResponse>()
        } catch (cause: ApiException) {
            throw cause
        } catch (cause: Exception) {
            logger.error("Tanıma isteği başarısız (deneme $attempt)", cause)
            costReporter.report(usage = null, attempt = attempt, succeeded = false)
            throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "Tanıma servisi yanıt vermedi.")
        }

        val candidate = body.candidates?.firstOrNull()
        val text = candidate?.content?.parts?.firstOrNull()?.text
        costReporter.report(body.usageMetadata, attempt = attempt, succeeded = !text.isNullOrBlank())

        // Safety reddi iki yerden gelebilir: istek hiç işlenmediyse
        // promptFeedback, işlendi ama yanıt kesildiyse finishReason.
        val blockReason = body.promptFeedback?.blockReason
        if (blockReason != null || candidate?.finishReason == FINISH_REASON_SAFETY) {
            logger.warn("Tanıma isteği güvenlik nedeniyle reddedildi (neden={})", blockReason ?: FINISH_REASON_SAFETY)
            throw ApiException(
                ApiErrorCode.CONTENT_BLOCKED,
                "Görsel içerik güvenliği nedeniyle işlenemedi.",
            )
        }

        if (text.isNullOrBlank()) {
            logger.warn("Tanıma yanıtı boş geldi (deneme {})", attempt)
            throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "Tanıma servisi boş yanıt döndürdü.")
        }
        return text
    }

    companion object {
        /** Görsel girdiyi destekleyen ve maliyeti kabul edilebilir model. */
        const val DEFAULT_MODEL = "gemini-3.6-flash"

        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        private const val FINISH_REASON_SAFETY = "SAFETY"
    }
}
