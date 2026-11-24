package com.fridgewizard.backend.eval

import com.fridgewizard.backend.eval.RolloutLatencyThresholds.Status
import com.fridgewizard.backend.llm.LlmCostReporter
import com.fridgewizard.backend.llm.LlmJson
import java.io.File
import java.math.BigDecimal
import java.nio.file.Files
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [RolloutLatencyThresholds] sınır değerleri ve `docs/rollout-izleme.md`
 * tutarlılık testleri (issue #238).
 */
class RolloutLatencyThresholdsTest {

    @Test
    fun `generate esikleri icin sinir degerleri dogru siniflandirilir`() {
        val gate = RolloutLatencyThresholds.GENERATE_GATE_MS
        val target = RolloutLatencyThresholds.GENERATE_TARGET_MS

        assertEquals(Status.OLCUM_YOK, RolloutLatencyThresholds.evaluate(null, gate, target))
        assertEquals(Status.HEDEFIN_ALTINDA, RolloutLatencyThresholds.evaluate(0L, gate, target))
        assertEquals(Status.HEDEFIN_ALTINDA, RolloutLatencyThresholds.evaluate(7_999L, gate, target))
        assertEquals(Status.KAPIDAN_GECTI_HEDEF_ASILDI, RolloutLatencyThresholds.evaluate(8_000L, gate, target))
        assertEquals(Status.KAPIDAN_GECTI_HEDEF_ASILDI, RolloutLatencyThresholds.evaluate(14_999L, gate, target))
        assertEquals(Status.KAPI_ASILDI, RolloutLatencyThresholds.evaluate(15_000L, gate, target))

        assertEquals(Status.OLCUM_YOK, RolloutLatencyThresholds.evaluateGenerate(null))
        assertEquals(Status.HEDEFIN_ALTINDA, RolloutLatencyThresholds.evaluateGenerate(7_999L))
        assertEquals(Status.KAPIDAN_GECTI_HEDEF_ASILDI, RolloutLatencyThresholds.evaluateGenerate(8_000L))
        assertEquals(Status.KAPIDAN_GECTI_HEDEF_ASILDI, RolloutLatencyThresholds.evaluateGenerate(14_999L))
        assertEquals(Status.KAPI_ASILDI, RolloutLatencyThresholds.evaluateGenerate(15_000L))
    }

    @Test
    fun `recognize esigi icin sinir degerleri dogru siniflandirilir`() {
        val gate = RolloutLatencyThresholds.RECOGNIZE_GATE_MS

        assertEquals(Status.OLCUM_YOK, RolloutLatencyThresholds.evaluate(null, gate, targetMs = null))
        assertEquals(Status.KAPIDAN_GECTI, RolloutLatencyThresholds.evaluate(0L, gate, targetMs = null))
        assertEquals(Status.KAPIDAN_GECTI, RolloutLatencyThresholds.evaluate(19_999L, gate, targetMs = null))
        assertEquals(Status.KAPI_ASILDI, RolloutLatencyThresholds.evaluate(20_000L, gate, targetMs = null))

        assertEquals(Status.OLCUM_YOK, RolloutLatencyThresholds.evaluateRecognize(null))
        assertEquals(Status.KAPIDAN_GECTI, RolloutLatencyThresholds.evaluateRecognize(19_999L))
        assertEquals(Status.KAPI_ASILDI, RolloutLatencyThresholds.evaluateRecognize(20_000L))
    }

    @Test
    fun `gecersiz esik veya negatif gecikme reddedilir`() {
        assertThrows(IllegalArgumentException::class.java) {
            RolloutLatencyThresholds.evaluate(p95Ms = 1_000L, gateMs = 0L, targetMs = null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RolloutLatencyThresholds.evaluate(p95Ms = 1_000L, gateMs = 15_000L, targetMs = 15_000L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RolloutLatencyThresholds.evaluate(p95Ms = -1L, gateMs = 15_000L, targetMs = 8_000L)
        }
    }

    @Test
    fun `tum durumlarin bos olmayan ve ayirt edilebilir turkce rapor etiketleri ile ascii adlari vardir`() {
        val labels = Status.entries.map { it.label }
        assertTrue(labels.all { it.isNotBlank() })
        assertEquals(Status.entries.size, labels.toSet().size)
        assertTrue(Status.entries.all { status -> status.name.all { it in 'A'..'Z' || it == '_' } })
    }

    @Test
    fun `generate raporu bos ve tamami hatali kosularda olcum yok durumunu korur`() {
        val tempDir = Files.createTempDirectory("ai-eval-rollout-empty").toFile()
        try {
            val zeroCost = LlmCostReporter.CostSnapshot(0, 0, 0, 0, BigDecimal.ZERO)
            val emptyMd = LiveModelEvalTest().writeReport(
                version = "golden-v1",
                modelName = "test-model",
                thinkingConfig = null,
                totalSnapshot = zeroCost,
                results = emptyList(),
                outputDir = tempDir,
            )
            val emptyText = emptyMd.readText()
            val emptyJson = LlmJson.decodeFromString<LiveModelEvalTest.EvalReportJson>(
                File(tempDir, "report.json").readText(),
            )

            assertTrue(emptyText.contains("| p95 — tümü | — | < 15000 ms | < 8000 ms | ölçüm yok |"))
            assertTrue(emptyText.contains("| p95 — yalnız başarılı | — | < 15000 ms | < 8000 ms | ölçüm yok |"))
            assertEquals("OLCUM_YOK", emptyJson.summary.p95RolloutStatus)
            assertEquals("OLCUM_YOK", emptyJson.summary.successfulP95RolloutStatus)
            assertEquals("OLCUM_YOK", emptyJson.summary.rolloutLatencyEvaluationAll)
            assertEquals("OLCUM_YOK", emptyJson.summary.rolloutLatencyEvaluationSuccessful)

            val failedCase = GoldenSetLoader.load().cases.first()
            val allErrorMd = LiveModelEvalTest().writeReport(
                version = "golden-v1",
                modelName = "test-model",
                thinkingConfig = null,
                totalSnapshot = zeroCost,
                results = listOf(
                    LiveModelEvalTest.CaseResult(
                        case = failedCase,
                        report = null,
                        error = "çağrı hatası",
                        elapsedMillis = 12_000L,
                        cost = zeroCost,
                    ),
                ),
                outputDir = tempDir,
            )
            val allErrorText = allErrorMd.readText()
            val allErrorJson = LlmJson.decodeFromString<LiveModelEvalTest.EvalReportJson>(
                File(tempDir, "report.json").readText(),
            )

            assertTrue(
                allErrorText.contains("| p95 — tümü | 12000 ms | < 15000 ms | < 8000 ms | kapıdan geçti, hedef aşıldı |"),
            )
            assertTrue(allErrorText.contains("| p95 — yalnız başarılı | — | < 15000 ms | < 8000 ms | ölçüm yok |"))
            assertEquals("KAPIDAN_GECTI_HEDEF_ASILDI", allErrorJson.summary.p95RolloutStatus)
            assertEquals("OLCUM_YOK", allErrorJson.summary.successfulP95RolloutStatus)
            assertEquals("KAPIDAN_GECTI_HEDEF_ASILDI", allErrorJson.summary.rolloutLatencyEvaluationAll)
            assertEquals("OLCUM_YOK", allErrorJson.summary.rolloutLatencyEvaluationSuccessful)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `recognize raporu p95 null ve esik asimi durumlarini dogru basar`() {
        val zeroCost = LlmCostReporter.CostSnapshot(0, 0, 0, 0, BigDecimal.ZERO)
        val generatedAt = Instant.parse("2026-11-24T12:00:00Z")

        val emptySummary = RecognitionMetrics.evaluate(emptyList())
        val emptyReport = RecognitionMetrics.renderMarkdownReport(
            modelName = "gemini-3.8-flash",
            thinkingBudget = 0,
            summary = emptySummary,
            skipped = emptyList(),
            costSnapshot = zeroCost,
            generatedAt = generatedAt,
        )
        assertEquals("OLCUM_YOK", emptySummary.rolloutLatencyEvaluation)
        assertTrue(emptyReport.contains("| p95 — tümü | — | < 20000 ms (öneri) | — | ölçüm yok |"))

        val slowSummary = RecognitionMetrics.evaluate(
            listOf(
                RecognitionMetrics.ImageEvalInput(
                    fileName = "slow.jpg",
                    expectedLabels = listOf("domates"),
                    response = null,
                    elapsedMillis = 25_000L,
                    error = "zaman aşımı",
                ),
            ),
        )
        val slowReport = RecognitionMetrics.renderMarkdownReport(
            modelName = "gemini-3.8-flash",
            thinkingBudget = 0,
            summary = slowSummary,
            skipped = emptyList(),
            costSnapshot = zeroCost,
            generatedAt = generatedAt,
        )
        assertEquals("KAPI_ASILDI", slowSummary.rolloutLatencyEvaluation)
        assertTrue(slowReport.contains("| p95 — tümü | 25000 ms | < 20000 ms (öneri) | — | kapı aşıldı |"))
    }

    @Test
    fun `sabit esikler docs rollout izleme belgesiyle tutarlidir`() {
        val rolloutDoc = listOf(
            File("../docs/rollout-izleme.md"),
            File("docs/rollout-izleme.md"),
        ).firstOrNull { it.isFile }
        if (rolloutDoc == null) {
            fail(
                "docs/rollout-izleme.md bulunamadı (çalışma dizini: ${File(".").absolutePath}); " +
                    "'../docs/rollout-izleme.md' ve 'docs/rollout-izleme.md' yolları denendi.",
            )
            return
        }

        assertEquals(15_000L, RolloutLatencyThresholds.GENERATE_GATE_MS)
        assertEquals(8_000L, RolloutLatencyThresholds.GENERATE_TARGET_MS)
        assertEquals(20_000L, RolloutLatencyThresholds.RECOGNIZE_GATE_MS)

        assertEquals(0L, RolloutLatencyThresholds.GENERATE_GATE_MS % 1_000L)
        assertEquals(0L, RolloutLatencyThresholds.GENERATE_TARGET_MS % 1_000L)
        assertEquals(0L, RolloutLatencyThresholds.RECOGNIZE_GATE_MS % 1_000L)

        val generateGateSec = RolloutLatencyThresholds.GENERATE_GATE_MS / 1_000L
        val generateTargetSec = RolloutLatencyThresholds.GENERATE_TARGET_MS / 1_000L
        val recognizeGateSec = RolloutLatencyThresholds.RECOGNIZE_GATE_MS / 1_000L

        val tableLines = rolloutDoc.readLines(Charsets.UTF_8)
            .filter { it.trimStart().startsWith("|") }
        val generateRows = tableLines.filter { it.contains("/api/v1/recipes/generate") }
        val recognizeRows = tableLines.filter { it.contains("/api/v1/ingredients/recognize") }

        assertTrue(
            "docs/rollout-izleme.md içinde `/api/v1/recipes/generate` tablo satırı bulunamadı.",
            generateRows.isNotEmpty(),
        )
        assertTrue(
            "docs/rollout-izleme.md içinde `/api/v1/ingredients/recognize` tablo satırı bulunamadı.",
            recognizeRows.isNotEmpty(),
        )

        generateRows.forEach { row ->
            assertTrue(
                "generate tablo satırında '< $generateGateSec sn' bulunamadı: $row",
                row.contains("< $generateGateSec sn"),
            )
            assertTrue(
                "generate tablo satırında '< $generateTargetSec sn' bulunamadı: $row",
                row.contains("< $generateTargetSec sn"),
            )
        }
        recognizeRows.forEach { row ->
            assertTrue(
                "recognize tablo satırında '< $recognizeGateSec sn' bulunamadı: $row",
                row.contains("< $recognizeGateSec sn"),
            )
        }
    }
}
