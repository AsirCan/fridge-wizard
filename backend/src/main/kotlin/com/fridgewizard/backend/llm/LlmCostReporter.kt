package com.fridgewizard.backend.llm

import org.slf4j.LoggerFactory
import org.slf4j.MDC
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.concurrent.atomic.AtomicLong

/**
 * LLM çağrılarının token kullanımını ve tahmini maliyetini yapılandırılmış
 * log'a yazar (issue #1 — bütçe alarmı ve izleme, kabul ölçütü "istek başı
 * maliyet ölçülür ve raporlanır").
 *
 * **Neden log'a yazılıyor da metrik sunulmuyor:** Cloud Run'da servis boşta
 * sıfıra ölçeklenir (ADR-0009); çekme temelli (`/metrics`) bir toplayıcı,
 * örnek yokken veri alamaz. Yapılandırılmış log satırı ise her çağrıda
 * yazılır ve log tabanlı metrik/alarm kurulabilir
 * (`docs/backend-monitoring.md`).
 *
 * Maliyet **tahminidir**: fiyat tablosu ortam değişkeninden okunur ve model
 * fiyatları değişebilir. Gerçek fatura Cloud Billing'dedir; buradaki değer
 * anormalliği erken görmek içindir, muhasebe kaydı değildir.
 */
class LlmCostReporter(
    private val modelName: String,
    private val inputPricePerMillionTokens: BigDecimal = DEFAULT_INPUT_PRICE,
    private val outputPricePerMillionTokens: BigDecimal = DEFAULT_OUTPUT_PRICE,
) {
    private val logger = LoggerFactory.getLogger("com.fridgewizard.backend.llm.cost")

    private val totalPromptTokens = AtomicLong()
    private val totalOutputTokens = AtomicLong()
    private val totalThoughtsTokens = AtomicLong()
    private val callCount = AtomicLong()

    /**
     * Bir LLM çağrısını raporlar.
     *
     * [attempt] repair denemesini ayırt eder: `1` ilk çağrı, `2` onarım.
     * Onarım oranının yükselmesi maliyeti iki katına çıkarır ve tek başına
     * izlenmeye değer bir sinyaldir (issue #2'nin repair/retry akışı).
     *
     * Düşünme tokenları ([LlmUsageMetadata.thoughtsTokenCount]) ayrı izlenir ve
     * Gemini fiyatlandırmasına uygun olarak **çıktı** token fiyatından maliyete
     * eklenir (issue #11).
     */
    fun report(usage: LlmUsageMetadata?, attempt: Int, succeeded: Boolean) {
        val promptTokens = (usage?.promptTokenCount ?: 0).toLong()
        val outputTokens = (usage?.candidatesTokenCount ?: 0).toLong()
        val thoughtsTokens = (usage?.thoughtsTokenCount ?: 0).toLong()
        val totalTokens = usage?.totalTokenCount?.toLong() ?: (promptTokens + outputTokens + thoughtsTokens)

        totalPromptTokens.addAndGet(promptTokens)
        totalOutputTokens.addAndGet(outputTokens)
        totalThoughtsTokens.addAndGet(thoughtsTokens)
        val calls = callCount.incrementAndGet()

        val cost = estimateCostUsd(promptTokens, outputTokens, thoughtsTokens)

        MDC.put("llmModel", modelName)
        MDC.put("llmPromptTokens", promptTokens.toString())
        MDC.put("llmOutputTokens", outputTokens.toString())
        MDC.put("llmThoughtsTokens", thoughtsTokens.toString())
        MDC.put("llmTotalTokens", totalTokens.toString())
        MDC.put("llmEstimatedCostUsd", cost.toPlainString())
        MDC.put("llmAttempt", attempt.toString())
        MDC.put("llmSucceeded", succeeded.toString())
        MDC.put("llmCumulativeCalls", calls.toString())
        try {
            logger.info(
                "LLM çağrısı: model=$modelName tokens=$totalTokens thoughtsTokens=$thoughtsTokens " +
                    "tahminiMaliyetUSD=${cost.toPlainString()} deneme=$attempt basarili=$succeeded",
            )
        } finally {
            COST_MDC_KEYS.forEach(MDC::remove)
        }
    }

    /** Test ve sağlık uç noktası için kümülatif özet. */
    fun snapshot(): CostSnapshot {
        val prompt = totalPromptTokens.get()
        val output = totalOutputTokens.get()
        val thoughts = totalThoughtsTokens.get()
        return CostSnapshot(
            calls = callCount.get(),
            promptTokens = prompt,
            outputTokens = output,
            thoughtsTokens = thoughts,
            estimatedCostUsd = estimateCostUsd(
                promptTokens = prompt,
                outputTokens = output,
                thoughtsTokens = thoughts,
            ),
        )
    }

    private fun estimateCostUsd(
        promptTokens: Long,
        outputTokens: Long,
        thoughtsTokens: Long = 0L,
    ): BigDecimal {
        val input = inputPricePerMillionTokens
            .multiply(BigDecimal.valueOf(promptTokens))
            .divide(MILLION, SCALE, RoundingMode.HALF_UP)
        // Düşünme tokenları sağlayıcı tarafından çıktı fiyatıyla faturalanır (issue #11).
        val billableOutputTokens = outputTokens + thoughtsTokens
        val output = outputPricePerMillionTokens
            .multiply(BigDecimal.valueOf(billableOutputTokens))
            .divide(MILLION, SCALE, RoundingMode.HALF_UP)
        return input.add(output).setScale(SCALE, RoundingMode.HALF_UP)
    }

    data class CostSnapshot(
        val calls: Long,
        val promptTokens: Long,
        val outputTokens: Long,
        val thoughtsTokens: Long = 0L,
        val estimatedCostUsd: BigDecimal,
    )

    companion object {
        private val MILLION = BigDecimal(1_000_000)
        private const val SCALE = 6

        /**
         * Varsayılan fiyatlar ortam değişkeniyle geçersiz kılınabilir
         * (`LLM_PRICE_INPUT_PER_MTOK`, `LLM_PRICE_OUTPUT_PER_MTOK`).
         * Model fiyatları değişir; sabit kodlanmış bir tablo sessizce yanlış
         * rapor üretirdi.
         */
        val DEFAULT_INPUT_PRICE: BigDecimal = BigDecimal("0.10")
        val DEFAULT_OUTPUT_PRICE: BigDecimal = BigDecimal("0.40")

        private val COST_MDC_KEYS = listOf(
            "llmModel", "llmPromptTokens", "llmOutputTokens", "llmThoughtsTokens", "llmTotalTokens",
            "llmEstimatedCostUsd", "llmAttempt", "llmSucceeded", "llmCumulativeCalls",
        )

        fun fromEnvironment(
            modelName: String,
            env: Map<String, String> = System.getenv(),
        ): LlmCostReporter = LlmCostReporter(
            modelName = modelName,
            inputPricePerMillionTokens = env["LLM_PRICE_INPUT_PER_MTOK"]
                ?.toBigDecimalOrNull() ?: DEFAULT_INPUT_PRICE,
            outputPricePerMillionTokens = env["LLM_PRICE_OUTPUT_PER_MTOK"]
                ?.toBigDecimalOrNull() ?: DEFAULT_OUTPUT_PRICE,
        )

        private fun String.toBigDecimalOrNull(): BigDecimal? =
            runCatching { BigDecimal(this) }.getOrNull()
    }
}
