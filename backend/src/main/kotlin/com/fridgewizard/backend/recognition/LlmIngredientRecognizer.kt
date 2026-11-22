package com.fridgewizard.backend.recognition

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import com.fridgewizard.backend.contract.RecognizeResponse
import com.fridgewizard.backend.llm.LlmCostReporter
import com.fridgewizard.backend.llm.LlmDeadline
import com.fridgewizard.backend.llm.LlmGenerateRequest
import com.fridgewizard.backend.llm.LlmGenerateResponse
import com.fridgewizard.backend.llm.LlmGenerationConfig
import com.fridgewizard.backend.llm.LlmHttp
import com.fridgewizard.backend.llm.LlmThinkingConfig
import com.fridgewizard.backend.llm.LlmTimeoutBudget
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.slf4j.LoggerFactory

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
 * 1. **Onarımda görsel yeniden gönderilmez.** Onarım yalnız şema düzeltmesidir;
 *    ikinci istek yalnızca metin bağlamı (kullanıcı talimatının metin parçası,
 *    modelin önceki ham yanıtı ve şema onarım talimatı) taşır. Görseli tekrar
 *    göndermek en pahalı girdiyi ikiye katlardı.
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
    private val thinkingConfig: LlmThinkingConfig? = null,
    /** İstek başına toplam LLM zaman bütçesi (issue #232). */
    private val timeoutBudget: LlmTimeoutBudget = LlmTimeoutBudget.DEFAULT,
    /** Monotonik milisaniye saati; testler sanal zamanı enjekte edebilir. */
    private val monotonicClockMillis: () -> Long = { LlmTimeoutBudget.monotonicNowMillis() },
) : IngredientRecognizer {

    private val logger = LoggerFactory.getLogger(LlmIngredientRecognizer::class.java)

    override suspend fun recognize(request: RecognitionRequest): RecognizeResponse {
        val deadline = timeoutBudget.startDeadline(monotonicClockMillis)
        val language = if (request.language == "tr") "tr" else "en"
        val systemInstruction = RecognitionPromptBuilder.buildSystemInstruction()
        val userContent = RecognitionPromptBuilder.buildUserContent(request.imageBase64, language)
        val generationConfig = LlmGenerationConfig(
            responseMimeType = "application/json",
            responseSchema = RecognitionSchema.buildSchema(),
            // Tanıma bir yaratıcılık işi değil; düşük sıcaklık aynı fotoğrafa
            // aynı yanıtı verme olasılığını artırır.
            temperature = 0.1,
            thinkingConfig = thinkingConfig,
        )

        val firstText = call(
            LlmGenerateRequest(
                systemInstruction = systemInstruction,
                contents = listOf(userContent),
                generationConfig = generationConfig,
            ),
            attempt = 1,
            deadline = deadline,
        )

        when (val result = RecognitionResponseValidator.validateAndMap(firstText, language, clock)) {
            is RecognitionResponseValidator.Result.Success -> return result.response
            is RecognitionResponseValidator.Result.Failure -> {
                currentCoroutineContext().ensureActive()
                if (!deadline.canStartNewAttempt()) {
                    logger.warn(
                        "Tanıma yanıtı doğrulanamadı ({}), ancak kalan süre ({} ms) " +
                            "onarım turu için yetersiz (asgari {} ms); onarım başlatılmıyor.",
                        result.reason,
                        deadline.remainingMillis(),
                        deadline.minRemainingForNewAttemptMillis,
                    )
                    throw ApiException(ApiErrorCode.UPSTREAM_TIMEOUT, "Tanıma isteği zaman aşımına uğradı.")
                }

                logger.warn("Tanıma yanıtı doğrulanamadı: {}. Onarım deneniyor.", result.reason)

                val repairText = call(
                    LlmGenerateRequest(
                        systemInstruction = systemInstruction,
                        contents = RecognitionPromptBuilder.buildRepairContents(
                            userContent = userContent,
                            previousResponse = firstText,
                            reason = result.reason,
                        ),
                        generationConfig = generationConfig,
                    ),
                    attempt = 2,
                    deadline = deadline,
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

    private suspend fun call(
        request: LlmGenerateRequest,
        attempt: Int,
        deadline: LlmDeadline,
    ): String {
        val body = try {
            // Anahtar başlıkta taşınır; sorgu dizesindeki bir sır hata
            // mesajlarına düşebilir (issue #11).
            val httpResponse = LlmHttp.postJson(
                client = client,
                url = "$BASE_URL/models/$modelName:generateContent",
                apiKey = apiKey,
                body = request,
                context = "Tanıma isteği",
                deadline = deadline,
            )
            httpResponse.body<LlmGenerateResponse>()
        } catch (cancellation: CancellationException) {
            // Dış iptal yutulmaz; maliyet raporu düşülmez ve hata yanıtı üretilmez.
            throw cancellation
        } catch (cause: ApiException) {
            throw cause
        } catch (cause: Exception) {
            // Dış iptal soket/kanal kapanması olarak IOException biçiminde
            // gelirse iptal yutulmaz; maliyet "başarısız" olarak raporlanmaz.
            currentCoroutineContext().ensureActive()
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
        const val DEFAULT_MODEL = "gemini-3.8-flash"

        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        private const val FINISH_REASON_SAFETY = "SAFETY"
    }
}
