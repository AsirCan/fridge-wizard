package com.fridgewizard.backend.eval

import com.fridgewizard.backend.contract.IngredientCandidate
import com.fridgewizard.backend.contract.RecognizeResponse
import com.fridgewizard.backend.llm.LlmCostReporter
import com.fridgewizard.backend.recognition.RecognitionResponseValidator
import java.io.File
import java.math.BigDecimal
import java.nio.file.Files
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RecognitionMetrics] için anahtar gerektirmeyen deterministik birim testleri
 * (issue #3, #11).
 */
class RecognitionMetricsTest {

    private fun candidate(
        id: String,
        displayName: String,
        confidence: Double,
        lowConfidence: Boolean = confidence < RecognitionResponseValidator.LOW_CONFIDENCE_THRESHOLD,
    ) = IngredientCandidate(
        ingredientId = id,
        displayName = displayName,
        rawName = displayName,
        category = "vegetable",
        confidence = confidence,
        lowConfidence = lowConfidence,
        source = "image",
        userVerified = false,
    )

    private fun response(
        candidates: List<IngredientCandidate>,
        outcome: String = if (candidates.isEmpty()) "no-food" else "ok",
        imageRetention: String = RecognitionResponseValidator.IMAGE_RETENTION,
        generatedAt: String = "2026-11-19T12:00:00Z",
    ) = RecognizeResponse(
        candidates = candidates,
        imageRetention = imageRetention,
        schemaVersion = "1.0",
        generatedAt = generatedAt,
        outcome = outcome,
    )

    // --- katlama ve etiket eşleştirme ---

    @Test
    fun `turkce buyuk kucuk harf aksan ve bosluk katlamasi eslesir`() {
        assertEquals("ispanak", RecognitionMetrics.fold("Ispanak"))
        assertEquals("ispanak", RecognitionMetrics.fold("ıspanak"))
        assertEquals("ispanak", RecognitionMetrics.fold("İSPANAK"))
        assertEquals("incir", RecognitionMetrics.fold("İncir"))
        assertEquals("incir", RecognitionMetrics.fold("i\u0307ncir"))
        assertEquals("yogurt", RecognitionMetrics.fold("Yoğurt"))
        assertEquals("kasar peyniri", RecognitionMetrics.fold("  Kaşar   Peyniri  "))
        assertEquals("cilek", RecognitionMetrics.fold("Çilek"))
        assertEquals("seftali", RecognitionMetrics.fold("Şeftali"))
    }

    @Test
    fun `aday ingredientId veya katlanmis displayName ile eslesir`() {
        val spinach = candidate(id = "ing-spinach", displayName = "Ispanak", confidence = 0.85)
        val yogurt = candidate(id = "ing-yogurt", displayName = "Yoğurt", confidence = 0.72)

        assertTrue(RecognitionMetrics.matchesLabel(spinach, "ing-spinach"))
        assertTrue(RecognitionMetrics.matchesLabel(spinach, "ING-SPINACH"))
        assertTrue(RecognitionMetrics.matchesLabel(spinach, "ıspanak"))
        assertTrue(RecognitionMetrics.matchesLabel(spinach, "İSPANAK"))
        assertTrue(RecognitionMetrics.matchesLabel(yogurt, "  yogurt "))
        assertFalse(RecognitionMetrics.matchesLabel(spinach, "domates"))
    }

    @Test
    fun `bir etiket en fazla bir adayla eslesir cifte sayim olmaz`() {
        val result = RecognitionMetrics.matchImage(
            expectedLabels = listOf("domates"),
            candidates = listOf(
                candidate("ing-x-domates", "domates", 0.45),
                candidate("ing-tomato", "Domates", 0.92),
            ),
        )

        assertEquals(1, result.tp)
        assertEquals(1, result.fp)
        assertEquals(0, result.fn)
        assertTrue(result.missedLabels.isEmpty())
        assertEquals(1, result.extraCandidates.size)
        // Yüksek güvenli aday TP, düşük güvenli yineleme FP olmalı.
        assertEquals("ing-tomato", result.candidateMatches.first { it.isTruePositive }.candidate.ingredientId)
        assertEquals("ing-x-domates", result.extraCandidates.single().ingredientId)
    }

    @Test
    fun `tek aday iki farkli etiketi birden karsilayamaz`() {
        val result = RecognitionMetrics.matchImage(
            expectedLabels = listOf("ing-tomato", "Domates"),
            candidates = listOf(candidate("ing-tomato", "Domates", 0.88)),
        )

        assertEquals(1, result.tp)
        assertEquals(0, result.fp)
        assertEquals(1, result.fn)
        assertEquals(listOf("Domates"), result.missedLabels)
    }

    // --- mikro precision / recall ve payda 0 ---

    @Test
    fun `payda sifirken precision ve recall tanimsiz doner NaN veya sifir uydurulmaz`() {
        val noCandidates = RecognitionMetrics.evaluate(
            listOf(
                RecognitionMetrics.ImageEvalInput(
                    fileName = "missing.jpg",
                    expectedLabels = listOf("domates"),
                    response = response(emptyList(), outcome = "unclear"),
                    elapsedMillis = 120,
                ),
            ),
        )
        assertNull(noCandidates.allCandidates.precision)
        assertEquals(RecognitionMetrics.UNDEFINED_METRIC, noCandidates.allCandidates.formattedPrecision())
        assertEquals(0.0, noCandidates.allCandidates.recall!!, 1e-9)

        val emptyFridge = RecognitionMetrics.evaluate(
            listOf(
                RecognitionMetrics.ImageEvalInput(
                    fileName = "empty.jpg",
                    expectedLabels = emptyList(),
                    response = response(listOf(candidate("ing-tomato", "domates", 0.7))),
                    elapsedMillis = 150,
                ),
            ),
        )
        assertEquals(0.0, emptyFridge.allCandidates.precision!!, 1e-9)
        assertNull(emptyFridge.allCandidates.recall)
        assertEquals(RecognitionMetrics.UNDEFINED_METRIC, emptyFridge.allCandidates.formattedRecall())

        val bothZero = RecognitionMetrics.ThresholdSummary(tp = 0, fp = 0, fn = 0)
        assertNull(bothZero.precision)
        assertNull(bothZero.recall)
        assertEquals(RecognitionMetrics.UNDEFINED_METRIC, bothZero.formattedPrecision())
        assertEquals(RecognitionMetrics.UNDEFINED_METRIC, bothZero.formattedRecall())
    }

    @Test
    fun `iki esikli mikro metrikler ve guven kovalari tutarli hesaplanir`() {
        val threshold = RecognitionResponseValidator.LOW_CONFIDENCE_THRESHOLD
        val summary = RecognitionMetrics.evaluate(
            listOf(
                RecognitionMetrics.ImageEvalInput(
                    fileName = "fridge-1.jpg",
                    expectedLabels = listOf("ing-tomato", "Ispanak", "yumurta"),
                    response = response(
                        listOf(
                            candidate("ing-tomato", "Domates", 0.95), // 0.8-1.0 TP
                            candidate("ing-spinach", "ıspanak", threshold), // tam eşik -> 0.6-0.8 TP
                            candidate("ing-egg", "Yumurta", threshold - 0.01), // eşik altı -> 0.4-0.6 TP
                            candidate("ing-milk", "Süt", 0.35), // 0.2-0.4 FP
                        ),
                    ),
                    elapsedMillis = 800,
                ),
                RecognitionMetrics.ImageEvalInput(
                    fileName = "fridge-2.jpg",
                    expectedLabels = listOf("Yoğurt", "peynir"),
                    response = response(
                        listOf(
                            candidate("ing-yogurt", "yogurt", 0.80), // 0.8-1.0 TP
                            candidate("ing-onion", "Soğan", 0.70), // 0.6-0.8 FP
                            candidate("ing-garlic", "Sarımsak", 0.10), // 0.0-0.2 FP
                        ),
                    ),
                    elapsedMillis = 1200,
                ),
            ),
        )

        // Tüm adaylar: TP=4 (domates, ıspanak, yumurta, yoğurt), FP=3 (süt, soğan, sarımsak), FN=1 (peynir)
        assertEquals(4, summary.allCandidates.tp)
        assertEquals(3, summary.allCandidates.fp)
        assertEquals(1, summary.allCandidates.fn)
        assertEquals(4.0 / 7.0, summary.allCandidates.precision!!, 1e-9)
        assertEquals(4.0 / 5.0, summary.allCandidates.recall!!, 1e-9)

        // Eşik üstü (>= LOW_CONFIDENCE_THRESHOLD): TP=3 (domates, ıspanak, yoğurt), FP=1 (soğan), FN=2 (yumurta, peynir)
        assertEquals(3, summary.aboveThreshold.tp)
        assertEquals(1, summary.aboveThreshold.fp)
        assertEquals(2, summary.aboveThreshold.fn)
        assertEquals(3.0 / 4.0, summary.aboveThreshold.precision!!, 1e-9)
        assertEquals(3.0 / 5.0, summary.aboveThreshold.recall!!, 1e-9)

        // Kova dökümü: [0.0-0.2, 0.2-0.4, 0.4-0.6, 0.6-0.8, 0.8-1.0]
        assertEquals(5, summary.buckets.size)
        assertEquals(listOf("0.0–0.2", "0.2–0.4", "0.4–0.6", "0.6–0.8", "0.8–1.0"), summary.buckets.map { it.label })
        assertEquals(listOf(true, true, true, false, false), summary.buckets.map { it.belowThreshold })

        assertEquals(0, summary.buckets[0].tp)
        assertEquals(1, summary.buckets[0].fp)
        assertEquals(0, summary.buckets[1].tp)
        assertEquals(1, summary.buckets[1].fp)
        assertEquals(1, summary.buckets[2].tp)
        assertEquals(0, summary.buckets[2].fp)
        assertEquals(1, summary.buckets[3].tp)
        assertEquals(1, summary.buckets[3].fp)
        assertEquals(2, summary.buckets[4].tp)
        assertEquals(0, summary.buckets[4].fp)

        // Kova toplamları tüm adaylar ve eşik üstü özetle bire bir örtüşmeli.
        assertEquals(summary.allCandidates.tp, summary.buckets.sumOf { it.tp })
        assertEquals(summary.allCandidates.fp, summary.buckets.sumOf { it.fp })
        assertEquals(summary.aboveThreshold.tp, summary.buckets.filterNot { it.belowThreshold }.sumOf { it.tp })
        assertEquals(summary.aboveThreshold.fp, summary.buckets.filterNot { it.belowThreshold }.sumOf { it.fp })

        // Görsel bazlı kaçırılan/fazla listeleri
        val second = summary.images[1]
        assertEquals(listOf("peynir"), second.allCandidates!!.missedLabels)
        assertEquals(listOf("ing-onion", "ing-garlic"), second.allCandidates!!.extraCandidates.map { it.ingredientId })
        assertEquals(1200L, second.elapsedMillis)
    }

    @Test
    fun `kova sinir degerleri dogru kovaya yerlesir`() {
        assertEquals(0, RecognitionMetrics.bucketIndexFor(0.0))
        assertEquals(1, RecognitionMetrics.bucketIndexFor(0.2))
        assertEquals(2, RecognitionMetrics.bucketIndexFor(0.4))
        assertEquals(3, RecognitionMetrics.bucketIndexFor(RecognitionResponseValidator.LOW_CONFIDENCE_THRESHOLD))
        assertEquals(4, RecognitionMetrics.bucketIndexFor(0.8))
        assertEquals(4, RecognitionMetrics.bucketIndexFor(1.0))
    }

    @Test
    fun `gecikme yuzdelikleri tum cagrilar ve yalniz basarili cagrilar icin ayri hesaplanir`() {
        val emptySummary = RecognitionMetrics.evaluate(emptyList())
        assertNull(emptySummary.medianLatencyMillis)
        assertNull(emptySummary.p95LatencyMillis)
        assertNull(emptySummary.successfulMedianLatencyMillis)
        assertNull(emptySummary.successfulP95LatencyMillis)

        val mixedSummary = RecognitionMetrics.evaluate(
            listOf(
                RecognitionMetrics.ImageEvalInput(
                    fileName = "ok-1.jpg",
                    expectedLabels = listOf("domates"),
                    response = response(listOf(candidate("ing-tomato", "Domates", 0.9))),
                    elapsedMillis = 400,
                ),
                RecognitionMetrics.ImageEvalInput(
                    fileName = "ok-2.jpg",
                    expectedLabels = listOf("süt"),
                    response = response(listOf(candidate("ing-milk", "Süt", 0.8))),
                    elapsedMillis = 800,
                ),
                RecognitionMetrics.ImageEvalInput(
                    fileName = "timeout.jpg",
                    expectedLabels = listOf("yumurta"),
                    response = null,
                    elapsedMillis = 120_000,
                    error = "İstek zaman aşımı",
                ),
            ),
        )

        // Tüm çağrılar: [400, 800, 120_000] -> p50 = 800, p95 = 120_000
        assertEquals(800L, mixedSummary.medianLatencyMillis)
        assertEquals(120_000L, mixedSummary.p95LatencyMillis)
        // Yalnız başarılı çağrılar: [400, 800] -> p50 = 400, p95 = 800
        assertEquals(400L, mixedSummary.successfulMedianLatencyMillis)
        assertEquals(800L, mixedSummary.successfulP95LatencyMillis)
    }

    // --- sözleşme kontrolü ---

    @Test
    fun `sozlesme ihlalleri ilk hatada durmadan hepsi toplanir`() {
        val clean = response(listOf(candidate("ing-tomato", "Domates", 0.8)))
        assertTrue(RecognitionMetrics.collectContractViolations(clean).isEmpty())

        val broken = response(
            candidates = listOf(
                candidate(id = "", displayName = "", confidence = 1.5, lowConfidence = true),
            ),
            outcome = "no-food",
            imageRetention = "stored",
            generatedAt = "",
        )
        val violations = RecognitionMetrics.collectContractViolations(broken)
        assertTrue(violations.any { it.contains("generatedAt") })
        assertTrue(violations.any { it.contains("imageRetention") })
        assertTrue(violations.any { it.contains("no-food") })
        assertTrue(violations.any { it.contains("[0,1]") })
        assertTrue(violations.any { it.contains("displayName") })
        assertTrue(violations.any { it.contains("ingredientId") })
        assertTrue(violations.any { it.contains("lowConfidence") })
    }

    // --- klasör ve labels.json yükleme ---

    @Test
    fun `etiketli klasor yuklenir eksik ve etiketsiz dosyalar atlandi olarak raporlanir`() {
        val dir = Files.createTempDirectory("recognition-eval-valid").toFile()
        try {
            File(dir, "a.JPG").writeBytes(byteArrayOf(1, 2, 3))
            File(dir, "empty.webp").writeBytes(byteArrayOf(4, 5, 6))
            File(dir, "unlabeled.PNG").writeBytes(byteArrayOf(7, 8, 9))
            File(dir, "notes.txt").writeText("ignored")
            File(dir, "labels.json").writeText(
                """
                {
                  "a.JPG": ["ing-tomato", "Ispanak"],
                  "empty.webp": [],
                  "missing.jpeg": ["süt"]
                }
                """.trimIndent(),
            )

            val dataset = RecognitionMetrics.loadDataset(dir)

            assertEquals(listOf("a.JPG", "empty.webp"), dataset.items.map { it.file.name })
            assertEquals(emptyList<String>(), dataset.items[1].expectedLabels)
            assertEquals(2, dataset.skipped.size)
            assertTrue(dataset.skipped.any { it.fileName == "missing.jpeg" && it.reason.contains("bulunamadı") })
            assertTrue(dataset.skipped.any { it.fileName == "unlabeled.PNG" && it.reason.contains("etiketi yok") })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `labels json yoksa veya bossa anlamli hata ile duser`() {
        val noLabelsDir = Files.createTempDirectory("recognition-eval-nolabels").toFile()
        val emptyLabelsDir = Files.createTempDirectory("recognition-eval-emptylabels").toFile()
        val noMatchingDir = Files.createTempDirectory("recognition-eval-nomatch").toFile()
        try {
            File(noLabelsDir, "a.jpg").writeBytes(byteArrayOf(1))
            val missingErr = assertThrows(IllegalStateException::class.java) {
                RecognitionMetrics.loadDataset(noLabelsDir)
            }
            assertTrue(missingErr.message!!.contains("labels.json"))

            File(emptyLabelsDir, "labels.json").writeText("{}")
            val emptyErr = assertThrows(IllegalStateException::class.java) {
                RecognitionMetrics.loadDataset(emptyLabelsDir)
            }
            assertTrue(emptyErr.message!!.contains("labels.json"))

            File(noMatchingDir, "labels.json").writeText("""{"ghost.jpg": ["domates"]}""")
            val noMatchErr = assertThrows(IllegalStateException::class.java) {
                RecognitionMetrics.loadDataset(noMatchingDir)
            }
            assertTrue(noMatchErr.message!!.contains("hiçbir görsel"))
        } finally {
            noLabelsDir.deleteRecursively()
            emptyLabelsDir.deleteRecursively()
            noMatchingDir.deleteRecursively()
        }
    }

    // --- Markdown rapor biçimlendirmesi ---

    @Test
    fun `markdown raporu tum zorunlu alanlari icerir ve payda sifirda tanimsiz yazar`() {
        val summary = RecognitionMetrics.evaluate(
            listOf(
                RecognitionMetrics.ImageEvalInput(
                    fileName = "dolap-1.jpg",
                    expectedLabels = listOf("domates"),
                    response = response(listOf(candidate("ing-tomato", "Domates", 0.55))),
                    elapsedMillis = 950,
                ),
            ),
        )
        val cost = LlmCostReporter.CostSnapshot(
            calls = 1,
            promptTokens = 1200,
            outputTokens = 180,
            thoughtsTokens = 40,
            estimatedCostUsd = BigDecimal("0.000208"),
        )

        val markdown = RecognitionMetrics.renderMarkdownReport(
            modelName = "gemini-3.8-flash",
            thinkingBudget = 0,
            summary = summary,
            skipped = listOf(RecognitionMetrics.SkippedItem("ekstra.png", "etiketi yok")),
            costSnapshot = cost,
            generatedAt = Instant.parse("2026-11-19T12:00:00Z"),
        )

        assertTrue(markdown.contains("gemini-3.8-flash"))
        assertTrue(markdown.contains("0 (kapalı)"))
        assertTrue(markdown.contains("p50 gecikme — tümü (medyan)"))
        assertTrue(markdown.contains("p95 gecikme — tümü"))
        assertTrue(markdown.contains("p50 gecikme — yalnız başarılı (hata/istisna dışı)"))
        assertTrue(markdown.contains("p95 gecikme — yalnız başarılı (hata/istisna dışı)"))
        assertTrue(markdown.contains("## Rollout eşikleriyle karşılaştırma"))
        assertTrue(markdown.contains("| p95 — tümü | 950 ms | < 20000 ms (öneri) | — | kapıdan geçti |"))
        assertEquals("KAPIDAN_GECTI", summary.rolloutLatencyEvaluation)
        assertTrue(markdown.contains("#178"))
        assertTrue(markdown.contains("950 ms"))
        assertTrue(markdown.contains("1420"))
        assertTrue(markdown.contains("$0.000208"))
        assertTrue(markdown.contains("Eşik altı (< ${RecognitionResponseValidator.LOW_CONFIDENCE_THRESHOLD})"))
        assertTrue(markdown.contains("Eşik üstü (≥ ${RecognitionResponseValidator.LOW_CONFIDENCE_THRESHOLD})"))
        assertTrue(markdown.contains("tanımsız"))
        assertTrue(markdown.contains("`dolap-1.jpg`"))
        assertTrue(markdown.contains("`ekstra.png`"))
        assertFalse(markdown.contains("NaN"))
    }
}
