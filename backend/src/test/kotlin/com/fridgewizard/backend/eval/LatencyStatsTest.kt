package com.fridgewizard.backend.eval

import com.fridgewizard.backend.llm.LlmCostReporter
import com.fridgewizard.backend.llm.LlmJson
import java.io.File
import java.math.BigDecimal
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LatencyStats.percentile] tamsayı en-yakın-sıra (nearest-rank) yüzdelik hesabı testleri (issue #11).
 */
class LatencyStatsTest {

    @Test
    fun `bos listede sifir doner`() {
        assertEquals(0L, LatencyStats.percentile(emptyList(), 50))
        assertEquals(0L, LatencyStats.percentile(emptyList(), 95))
    }

    @Test
    fun `tek ve iki elemanli listede p50 ve p95 dogru elemani verir`() {
        val single = listOf(420L)
        assertEquals(420L, LatencyStats.percentile(single, 50))
        assertEquals(420L, LatencyStats.percentile(single, 95))

        val pair = listOf(100L, 900L)
        assertEquals(100L, LatencyStats.percentile(pair, 50))
        assertEquals(900L, LatencyStats.percentile(pair, 95))
    }

    /**
     * Eski `((n - 1) * 95) / 100` hesabı n=8 için indeks 6 (7. eleman = 700)
     * veriyordu; en-yakın-sıra yöntemi indeks `(8 * 95 + 99) / 100 - 1 = 7` ile
     * maksimumu (800) döndürmelidir.
     */
    @Test
    fun `sekiz elemanli listede p95 yedinciyi degil maksimumu verir`() {
        val values = listOf(800L, 100L, 400L, 200L, 700L, 300L, 600L, 500L)
        assertEquals(800L, LatencyStats.percentile(values, 95))
    }

    @Test
    fun `yirmi elemanli listede p95 on dokuzuncu elemani verir`() {
        val values = (20L downTo 1L).map { it * 100L }
        assertEquals(1_900L, LatencyStats.percentile(values, 95))
    }

    /**
     * Kayan noktalı `ceil((7 / 100.0) * 100)` IEEE 754 hatasıyla `ceil(7.000000000000001) = 8`
     * üretip 8. elemanı döndürür; tamsayı `(100 * 7 + 99) / 100 - 1 = 6` formülü
     * tam olarak 7. elemanı vermelidir.
     */
    @Test
    fun `yuz elemanli listede p7 kayan nokta sapmasi olmadan yedinci elemani verir`() {
        val values = (1L..100L).toList()
        assertEquals(7L, LatencyStats.percentile(values, 7))
    }

    @Test
    fun `p50 medyan degeri verir`() {
        val oddValues = listOf(500L, 100L, 300L, 200L, 400L)
        assertEquals(300L, LatencyStats.percentile(oddValues, 50))

        val evenValues = listOf(100L, 200L, 300L, 400L, 500L, 600L, 700L, 800L)
        assertEquals(400L, LatencyStats.percentile(evenValues, 50))
    }

    @Test
    fun `canli eval raporu tum cagrilar ve yalniz basarili cagrilar icin ayri gecikme yazar`() {
        val tempDir = Files.createTempDirectory("ai-eval-latency-report").toFile()
        try {
            val cases = GoldenSetLoader.load().cases.take(3)
            val zeroCost = LlmCostReporter.CostSnapshot(0, 0, 0, 0, BigDecimal.ZERO)
            val results = listOf(
                LiveModelEvalTest.CaseResult(cases[0], report = null, error = null, elapsedMillis = 500L, cost = zeroCost),
                LiveModelEvalTest.CaseResult(cases[1], report = null, error = null, elapsedMillis = 900L, cost = zeroCost),
                LiveModelEvalTest.CaseResult(cases[2], report = null, error = "timeout", elapsedMillis = 120_000L, cost = zeroCost),
            )

            val reportMd = LiveModelEvalTest().writeReport(
                version = "golden-v1",
                modelName = "test-model",
                thinkingConfig = null,
                totalSnapshot = zeroCost,
                results = results,
                outputDir = tempDir,
            )
            val markdown = reportMd.readText()
            val jsonPayload = LlmJson.decodeFromString<LiveModelEvalTest.EvalReportJson>(
                File(tempDir, "report.json").readText(),
            )

            assertTrue(markdown.contains("| p50 gecikme — tümü (medyan) | 900 ms |"))
            assertTrue(markdown.contains("| p95 gecikme — tümü | 120000 ms |"))
            assertTrue(markdown.contains("| p50 gecikme — yalnız başarılı (hata/istisna dışı) | 500 ms |"))
            assertTrue(markdown.contains("| p95 gecikme — yalnız başarılı (hata/istisna dışı) | 900 ms |"))
            assertTrue(markdown.contains("## Rollout eşikleriyle karşılaştırma"))
            assertTrue(markdown.contains("| p95 — tümü | 120000 ms | < 15000 ms | < 8000 ms | kapı aşıldı |"))
            assertTrue(markdown.contains("| p95 — yalnız başarılı | 900 ms | < 15000 ms | < 8000 ms | hedefin altında |"))
            assertTrue(markdown.contains("15 sn kapısı `LLM_THINKING_BUDGET=0` varsayımına dayanır"))

            assertEquals(900L, jsonPayload.summary.p50LatencyMs)
            assertEquals(120_000L, jsonPayload.summary.p95LatencyMs)
            assertEquals(500L, jsonPayload.summary.successfulP50LatencyMs)
            assertEquals(900L, jsonPayload.summary.successfulP95LatencyMs)
            assertEquals("KAPI_ASILDI", jsonPayload.summary.p95RolloutStatus)
            assertEquals("HEDEFIN_ALTINDA", jsonPayload.summary.successfulP95RolloutStatus)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
