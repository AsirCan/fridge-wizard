package com.fridgewizard.backend.recipe

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import com.fridgewizard.backend.contract.RecipeResponse
import com.fridgewizard.backend.llm.LlmCostReporter
import com.fridgewizard.backend.llm.LlmDeadline
import com.fridgewizard.backend.llm.LlmGenerateRequest
import com.fridgewizard.backend.llm.LlmGenerateResponse
import com.fridgewizard.backend.llm.LlmGenerationConfig
import com.fridgewizard.backend.llm.LlmHttp
import com.fridgewizard.backend.llm.LlmPromptBuilder
import com.fridgewizard.backend.llm.LlmRecipeSchema
import com.fridgewizard.backend.llm.LlmThinkingConfig
import com.fridgewizard.backend.llm.LlmTimeoutBudget
import com.fridgewizard.backend.validation.LlmResponseValidator
import com.fridgewizard.backend.validation.ValidatedRecipeRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.slf4j.LoggerFactory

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
    /**
     * Gemini düşünen modeller için akıl yürütme bütçesi (issue #11).
     * `null` ise tel üzerine hiç yazılmaz ve model varsayılanı uygulanır.
     */
    private val thinkingConfig: LlmThinkingConfig? = null,
    /** İstek başına toplam LLM zaman bütçesi (issue #232). */
    private val timeoutBudget: LlmTimeoutBudget = LlmTimeoutBudget.DEFAULT,
    /** Monotonik milisaniye saati; testler sanal zamanı enjekte edebilir. */
    private val monotonicClockMillis: () -> Long = { LlmTimeoutBudget.monotonicNowMillis() },
) : RecipeGenerator {

    private val logger = LoggerFactory.getLogger(LlmRecipeGenerator::class.java)

    override suspend fun generate(request: ValidatedRecipeRequest): RecipeResponse {
        val deadline: LlmDeadline = timeoutBudget.startDeadline(monotonicClockMillis)
        val systemInstruction = LlmPromptBuilder.buildSystemInstruction()
        val userContent = LlmPromptBuilder.buildUserContent(request)
        val schema = LlmRecipeSchema.buildSchema()

        val generationConfig = LlmGenerationConfig(
            responseMimeType = "application/json",
            responseSchema = schema,
            temperature = 0.2,
            thinkingConfig = thinkingConfig,
        )

        val llmRequest = LlmGenerateRequest(
            systemInstruction = systemInstruction,
            contents = listOf(userContent),
            generationConfig = generationConfig,
        )

        // Anahtar sorgu dizesinde değil başlıkta: sorgu dizesindeki bir sır
        // Ktor istisna mesajlarına ve yığın izlerine düşebilir (issue #11).
        val endpoint = "$BASE_URL/models/$modelName:generateContent"

        val firstResponseText = try {
            // Hata durumu yakalanmazsa sağlayıcının hata gövdesi
            // `LlmGenerateResponse` olarak çözülür, `candidates` null çıkar ve
            // her HTTP hatası "boş yanıt" diye raporlanır (issue #11).
            // Geçici 5xx burada toplam istek bütçesi içinde yeniden denenir.
            val httpResponse = LlmHttp.postJson(
                client = client,
                url = endpoint,
                apiKey = apiKey,
                body = llmRequest,
                context = "LLM tarif üretimi",
                deadline = deadline,
            )
            val body = httpResponse.body<LlmGenerateResponse>()
            val text = body.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            costReporter.report(body.usageMetadata, attempt = 1, succeeded = !text.isNullOrBlank())
            text
        } catch (cancellation: CancellationException) {
            // İstek coroutine'i iptal edildiyse hata yanıtına çevrilmez ve
            // onarım turu başlatılmaz (issue #232).
            throw cancellation
        } catch (cause: ApiException) {
            // `postJson` zaten kullanıcıya uygun, sağlayıcı metni taşımayan bir
            // mesaj üretti. Aşağıdaki genel dala düşerse `e.message` ile bir kez
            // daha sarılır ve "başarısız oldu: … başarısız." çıkar.
            throw cause
        } catch (e: Exception) {
            // Dış iptal soket/kanal kapanması olarak IOException biçiminde
            // gelirse iptal yutulmaz; hata yanıtına çevrilmeden yukarı yayılır.
            currentCoroutineContext().ensureActive()
            logger.error("LLM API isteği başarısız oldu", e)
            throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "LLM API isteği başarısız oldu: ${e.message}")
        }

        if (firstResponseText.isNullOrBlank()) {
            logger.warn("LLM boş yanıt döndürdü")
            throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "LLM boş yanıt döndürdü")
        }

        // 1. Doğrulama adımı
        when (
            val result = LlmResponseValidator.validateAndMap(
                jsonString = firstResponseText,
                provider = modelName,
                promptVersion = PROMPT_VERSION,
                clock = clock,
                requestLanguage = request.language,
                requestedAllergens = request.allergens,
            )
        ) {
            is LlmResponseValidator.ValidationResult.Success -> return result.response
            is LlmResponseValidator.ValidationResult.Failure -> {
                currentCoroutineContext().ensureActive()
                if (!deadline.canStartNewAttempt()) {
                    logger.warn(
                        "İlk LLM yanıtı doğrulamadan geçemedi ({}), ancak kalan süre ({} ms) " +
                            "onarım turu için yetersiz (asgari {} ms); onarım başlatılmıyor.",
                        result.reason,
                        deadline.remainingMillis(),
                        deadline.minRemainingForNewAttemptMillis,
                    )
                    throw ApiException(ApiErrorCode.UPSTREAM_TIMEOUT, "LLM tarif üretimi zaman aşımına uğradı.")
                }

                logger.warn("İlk LLM yanıtı doğrulamadan geçemedi: ${result.reason}. Repair isteği atılıyor...")

                // 2. Kontrollü Repair / Retry isteği (Max 1)
                val repairContent = LlmPromptBuilder.buildRepairContent(firstResponseText, result.reason)
                val repairRequest = LlmGenerateRequest(
                    systemInstruction = systemInstruction,
                    contents = listOf(userContent, repairContent),
                    generationConfig = generationConfig,
                )

                val secondResponseText = try {
                    val httpResponse = LlmHttp.postJson(
                        client = client,
                        url = endpoint,
                        apiKey = apiKey,
                        body = repairRequest,
                        context = "LLM onarım isteği",
                        deadline = deadline,
                    )
                    val body = httpResponse.body<LlmGenerateResponse>()
                    val text = body.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                    // Onarım denemesi maliyeti ikiye katlar; ayrı raporlanır ki
                    // onarım oranı tek başına izlenebilsin.
                    costReporter.report(body.usageMetadata, attempt = 2, succeeded = !text.isNullOrBlank())
                    text
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (cause: ApiException) {
                    throw cause
                } catch (e: Exception) {
                    // Dış iptal soket/kanal kapanması olarak IOException biçiminde
                    // gelirse iptal yutulmaz; hata yanıtına çevrilmeden yukarı yayılır.
                    currentCoroutineContext().ensureActive()
                    logger.error("LLM Repair isteği başarısız oldu", e)
                    throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "LLM Repair isteği başarısız oldu: ${e.message}")
                }

                if (secondResponseText.isNullOrBlank()) {
                    throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "LLM Repair boş yanıt döndürdü")
                }

                when (
                    val secondResult = LlmResponseValidator.validateAndMap(
                        jsonString = secondResponseText,
                        provider = modelName,
                        promptVersion = PROMPT_VERSION,
                        clock = clock,
                        requestLanguage = request.language,
                        requestedAllergens = request.allergens,
                    )
                ) {
                    is LlmResponseValidator.ValidationResult.Success -> return secondResult.response
                    is LlmResponseValidator.ValidationResult.Failure -> {
                        logger.error("LLM Repair yanıtı da doğrulamadan geçemedi: ${secondResult.reason}")
                        throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "LLM Repair yanıtı da doğrulamadan geçemedi: ${secondResult.reason}")
                    }
                }
            }
        }
    }

    companion object {
        /**
         * Google 3 Eylül 2026 itibarıyla `gemini-2.5-flash`'i **yeni anahtarlara
         * kapattı**: üretim çağrısı 404 ile *"no longer available to new users…
         * use models/gemini-3.6-flash"* döndürüyor. Model listesinde hâlâ
         * görünüyor, yani `models` uç noktasına bakan bir sağlık kontrolü bunu
         * fark etmez (issue #11).
         *
         * Sürüm `LLM_MODEL` / `GEMINI_MODEL` ile ezilebilir; bir sonraki
         * kaldırmada kod değişikliği gerekmesin diye.
         *
         * **Neden 3.6 değil 3.8:** Google'ın 404 gövdesi 3.6'yı öneriyor ama o
         * metin yayınlandığı günde donmuş. 3 Eylül 2026'da canlı ölçüldü —
         * `gemini-3.8-flash` çalışıyor ve 3.6'dan hızlı; ayrıca 3.6 aynı gün
         * kotasını 429 ile doldurdu. Sağlayıcının hata metni bir kaynak değil,
         * bir ipucu.
         *
         * **Maliyet notu:** model değişikliği token fiyatını değiştirir;
         * `LLM_PRICE_INPUT_PER_MTOK` / `LLM_PRICE_OUTPUT_PER_MTOK` güncel fiyat
         * tablosuna göre gözden geçirilmeli (docs/backend-monitoring.md).
         */
        const val DEFAULT_MODEL = "gemini-3.8-flash"
        const val PROMPT_VERSION = "prompt-v1.0"
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    }
}
