package com.fridgewizard.backend.llm

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

/**
 * Maliyet tahmini (issue #1 — "istek başı maliyet ölçülür ve raporlanır").
 *
 * Sayı yanlışsa bütçe alarmının eşiği de yanlış kurulur; aritmetik testle
 * sabitleniyor.
 */
class LlmCostReporterTest {

    private fun reporter(
        input: String = "0.10",
        output: String = "0.40",
    ) = LlmCostReporter("test-model", BigDecimal(input), BigDecimal(output))

    @Test
    fun `token yoksa maliyet sifirdir`() {
        val reporter = reporter()

        reporter.report(usage = null, attempt = 1, succeeded = false)

        val snapshot = reporter.snapshot()
        assertEquals(1L, snapshot.calls)
        assertEquals(0L, snapshot.promptTokens)
        assertEquals(BigDecimal("0.000000"), snapshot.estimatedCostUsd)
    }

    /** 1M girdi + 1M çıktı tokenı, tam olarak fiyat tablosunu vermeli. */
    @Test
    fun `bir milyon token fiyat tablosuyla eslesir`() {
        val reporter = reporter()

        reporter.report(
            LlmUsageMetadata(promptTokenCount = 1_000_000, candidatesTokenCount = 1_000_000),
            attempt = 1,
            succeeded = true,
        )

        assertEquals(BigDecimal("0.500000"), reporter.snapshot().estimatedCostUsd)
    }

    /** Gerçekçi bir tarif isteği: ~1200 girdi, ~800 çıktı token. */
    @Test
    fun `tipik istek maliyeti hesaplanir`() {
        val reporter = reporter()

        reporter.report(
            LlmUsageMetadata(promptTokenCount = 1_200, candidatesTokenCount = 800),
            attempt = 1,
            succeeded = true,
        )

        // 1200/1e6*0.10 = 0.00012 ; 800/1e6*0.40 = 0.00032 ; toplam 0.00044
        assertEquals(BigDecimal("0.000440"), reporter.snapshot().estimatedCostUsd)
    }

    @Test
    fun `cagrilar birikimli toplanir`() {
        val reporter = reporter()

        repeat(3) {
            reporter.report(
                LlmUsageMetadata(promptTokenCount = 1_000, candidatesTokenCount = 500),
                attempt = 1,
                succeeded = true,
            )
        }

        val snapshot = reporter.snapshot()
        assertEquals(3L, snapshot.calls)
        assertEquals(3_000L, snapshot.promptTokens)
        assertEquals(1_500L, snapshot.outputTokens)
    }

    /** Onarım denemesi de sayılır: maliyeti ikiye katlayan yol görünmeli. */
    @Test
    fun `onarim denemesi de birikime dahildir`() {
        val reporter = reporter()

        reporter.report(LlmUsageMetadata(promptTokenCount = 1_000, candidatesTokenCount = 500), 1, false)
        reporter.report(LlmUsageMetadata(promptTokenCount = 1_400, candidatesTokenCount = 600), 2, true)

        assertEquals(2L, reporter.snapshot().calls)
        assertEquals(2_400L, reporter.snapshot().promptTokens)
    }

    /** Fiyat tablosu ortamdan gelmeli; sabit kod sessizce eskirdi. */
    @Test
    fun `fiyatlar ortam degiskeninden okunur`() {
        val reporter = LlmCostReporter.fromEnvironment(
            modelName = "test-model",
            env = mapOf(
                "LLM_PRICE_INPUT_PER_MTOK" to "1.00",
                "LLM_PRICE_OUTPUT_PER_MTOK" to "2.00",
            ),
        )

        reporter.report(
            LlmUsageMetadata(promptTokenCount = 1_000_000, candidatesTokenCount = 1_000_000),
            attempt = 1,
            succeeded = true,
        )

        assertEquals(BigDecimal("3.000000"), reporter.snapshot().estimatedCostUsd)
    }

    @Test
    fun `gecersiz fiyat degeri varsayilana duser`() {
        val reporter = LlmCostReporter.fromEnvironment(
            modelName = "test-model",
            env = mapOf("LLM_PRICE_INPUT_PER_MTOK" to "bu-sayi-degil"),
        )

        reporter.report(LlmUsageMetadata(promptTokenCount = 1_000_000, candidatesTokenCount = 0), 1, true)

        assertEquals(BigDecimal("0.100000"), reporter.snapshot().estimatedCostUsd)
    }
}
