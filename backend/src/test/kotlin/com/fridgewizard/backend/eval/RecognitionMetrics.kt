package com.fridgewizard.backend.eval

import com.fridgewizard.backend.contract.IngredientCandidate
import com.fridgewizard.backend.contract.RecognizeResponse
import com.fridgewizard.backend.llm.LlmCostReporter
import com.fridgewizard.backend.llm.LlmThinkingBudget
import com.fridgewizard.backend.recognition.RecognitionResponseValidator
import java.io.File
import java.text.Normalizer
import java.time.Instant
import java.util.Locale
import kotlinx.serialization.json.Json

/**
 * Etiketli görsel seti üzerinde malzeme tanıma doğruluğunu hesaplayan saf,
 * deterministik yardımcı (issue #3, #11).
 *
 * Ağ çağrısı veya API anahtarı gerektirmez; eşleştirme, iki eşikli mikro
 * precision/recall, güven kovaları, sözleşme kontrolü ve Markdown rapor
 * biçimlendirmesi birim testleriyle doğrudan doğrulanır.
 */
object RecognitionMetrics {

    /** Payda 0 olduğunda NaN veya 0 uydurmak yerine gösterilen metin. */
    const val UNDEFINED_METRIC = "tanımsız"

    /** Etiketli klasörde beklenen etiket haritası dosyası. */
    const val LABELS_FILE_NAME = "labels.json"

    /** Desteklenen görsel uzantıları (büyük-küçük harf duyarsız). */
    val SUPPORTED_IMAGE_EXTENSIONS: Set<String> = setOf("jpg", "jpeg", "png", "webp")

    /** `RecognizeResponse.outcome` için sözleşmedeki geçerli değerler. */
    val VALID_OUTCOMES: Set<String> = setOf("ok", "no-food", "unclear")

    private val labelsJson = Json { ignoreUnknownKeys = false }

    /** Etiketli bir görsel girdisi. */
    data class LabeledImage(
        val file: File,
        val expectedLabels: List<String>,
    )

    /** Değerlendirmeye alınmayan (eksik veya etiketsiz) dosya kaydı. */
    data class SkippedItem(
        val fileName: String,
        val reason: String,
    )

    /** Klasörden yüklenen veri seti. */
    data class LoadedDataset(
        val items: List<LabeledImage>,
        val skipped: List<SkippedItem>,
    )

    /** Tek bir adayın eşleştirme sonucu. */
    data class CandidateMatch(
        val candidate: IngredientCandidate,
        val isTruePositive: Boolean,
    )

    /** Tek bir görselin belirli bir eşikteki eşleştirme dökümü. */
    data class ImageMatchResult(
        val tp: Int,
        val fp: Int,
        val fn: Int,
        val missedLabels: List<String>,
        val extraCandidates: List<IngredientCandidate>,
        val candidateMatches: List<CandidateMatch>,
    )

    /** Bir eşikteki toplu (mikro) metrik özeti. */
    data class ThresholdSummary(
        val tp: Int,
        val fp: Int,
        val fn: Int,
    ) {
        /** Mikro precision = TP / (TP + FP); payda 0 ise `null`. */
        val precision: Double?
            get() = if (tp + fp == 0) null else tp.toDouble() / (tp + fp)

        /** Mikro recall = TP / (TP + FN); payda 0 ise `null`. */
        val recall: Double?
            get() = if (tp + fn == 0) null else tp.toDouble() / (tp + fn)

        fun formattedPrecision(): String = formatRatio(precision)
        fun formattedRecall(): String = formatRatio(recall)
    }

    /** Güven dağılımı kovası. */
    data class ConfidenceBucket(
        val label: String,
        val belowThreshold: Boolean,
        val tp: Int,
        val fp: Int,
    ) {
        val total: Int get() = tp + fp

        val precision: Double?
            get() = if (tp + fp == 0) null else tp.toDouble() / (tp + fp)

        fun formattedPrecision(): String = formatRatio(precision)
    }

    /** Canlı (veya sahte) model koşusundan gelen görsel bazlı ham girdi. */
    data class ImageEvalInput(
        val fileName: String,
        val expectedLabels: List<String>,
        val response: RecognizeResponse?,
        val elapsedMillis: Long,
        val error: String? = null,
        val contractViolations: List<String> = emptyList(),
    )

    /** Görsel bazlı hesaplanmış değerlendirme satırı. */
    data class ImageEvalResult(
        val fileName: String,
        val expectedLabels: List<String>,
        val outcome: String?,
        val elapsedMillis: Long,
        val error: String?,
        val contractViolations: List<String>,
        val allCandidates: ImageMatchResult?,
        val aboveThreshold: ImageMatchResult?,
    )

    /** Tüm setin birleşik değerlendirme özeti. */
    data class EvaluationSummary(
        val images: List<ImageEvalResult>,
        val allCandidates: ThresholdSummary,
        val aboveThreshold: ThresholdSummary,
        val buckets: List<ConfidenceBucket>,
        val p95LatencyMillis: Long?,
        val medianLatencyMillis: Long?,
        val successfulP95LatencyMillis: Long? = null,
        val successfulMedianLatencyMillis: Long? = null,
        val rolloutLatencyEvaluation: String? = null,
    ) {
        val evaluatedCount: Int get() = images.count { it.error == null && it.allCandidates != null }
        val errorCount: Int get() = images.count { it.error != null }
    }

    /**
     * Etiketli değerlendirme klasörünü okur ve doğrular.
     *
     * Sessiz yeşil önlenir: klasör yoksa, `labels.json` eksik/bozuk/boşsa ya
     * da eşleşen tek bir görsel bile bulunamazsa açıklayıcı bir hata fırlatır.
     * `labels.json`'da olup klasörde olmayan veya klasörde olup etiketi olmayan
     * görseller [LoadedDataset.skipped] listesine kaydedilir.
     */
    fun loadDataset(evalDir: File): LoadedDataset {
        check(evalDir.exists() && evalDir.isDirectory) {
            "RECOGNITION_EVAL_DIR geçerli bir klasör değil: ${evalDir.absolutePath}"
        }

        val labelsFile = File(evalDir, LABELS_FILE_NAME)
        check(labelsFile.isFile) {
            "$LABELS_FILE_NAME bulunamadı: ${labelsFile.absolutePath}"
        }

        val rawText = labelsFile.readText(Charsets.UTF_8).trim()
        check(rawText.isNotEmpty()) {
            "$LABELS_FILE_NAME boş: ${labelsFile.absolutePath}"
        }

        val parsedLabels: Map<String, List<String>> = try {
            labelsJson.decodeFromString(rawText)
        } catch (cause: Exception) {
            throw IllegalStateException(
                "$LABELS_FILE_NAME JSON olarak çözümlenemedi (${labelsFile.absolutePath}): ${cause.message}",
                cause,
            )
        }

        check(parsedLabels.isNotEmpty()) {
            "$LABELS_FILE_NAME içinde hiç görsel etiketi yok: ${labelsFile.absolutePath}"
        }

        val allRegularFilesByName = evalDir.listFiles()
            ?.filter { it.isFile }
            ?.associateBy { it.name }
            .orEmpty()

        val imageFilesByName = allRegularFilesByName.filterValues { file ->
            file.extension.lowercase(Locale.ROOT) in SUPPORTED_IMAGE_EXTENSIONS
        }

        val items = mutableListOf<LabeledImage>()
        val skipped = mutableListOf<SkippedItem>()

        parsedLabels.entries
            .sortedBy { it.key }
            .forEach { (fileName, labels) ->
                val imageFile = imageFilesByName[fileName]
                when {
                    imageFile != null -> items += LabeledImage(file = imageFile, expectedLabels = labels)
                    fileName in allRegularFilesByName -> skipped += SkippedItem(
                        fileName = fileName,
                        reason = "$LABELS_FILE_NAME içinde var ama desteklenmeyen görsel uzantısı",
                    )
                    else -> skipped += SkippedItem(
                        fileName = fileName,
                        reason = "$LABELS_FILE_NAME içinde var ama klasörde bulunamadı",
                    )
                }
            }

        imageFilesByName.keys
            .filterNot { it in parsedLabels }
            .sorted()
            .forEach { fileName ->
                skipped += SkippedItem(
                    fileName = fileName,
                    reason = "klasörde var ama $LABELS_FILE_NAME içinde etiketi yok",
                )
            }

        check(items.isNotEmpty()) {
            "$LABELS_FILE_NAME içindeki hiçbir görsel klasörde bulunamadı " +
                "(toplam etiket kaydı: ${parsedLabels.size}, klasördeki görsel: ${imageFilesByName.size})."
        }

        return LoadedDataset(items = items, skipped = skipped)
    }

    /**
     * `LiveRecognitionEvalTest.assertContract` ile aynı sözleşme ölçütlerini
     * uygular ama ilk hatada durmak yerine tüm ihlalleri toplar.
     */
    fun collectContractViolations(response: RecognizeResponse): List<String> = buildList {
        if (response.outcome !in VALID_OUTCOMES) {
            add("outcome sözleşme dışı: ${response.outcome}")
        }
        if (response.generatedAt.isBlank()) {
            add("generatedAt boş")
        }
        if (response.imageRetention != RecognitionResponseValidator.IMAGE_RETENTION) {
            add(
                "imageRetention sözleşme dışı: ${response.imageRetention} " +
                    "(beklenen: ${RecognitionResponseValidator.IMAGE_RETENTION})",
            )
        }
        if (response.outcome == "no-food" && response.candidates.isNotEmpty()) {
            add("no-food ama ${response.candidates.size} aday var")
        }

        response.candidates.forEach { candidate ->
            if (candidate.confidence !in 0.0..1.0) {
                add("güven [0,1] dışında (${candidate.displayName}): ${candidate.confidence}")
            }
            if (candidate.displayName.isBlank()) {
                add("displayName boş (id=${candidate.ingredientId})")
            }
            if (candidate.ingredientId.isBlank()) {
                add("ingredientId boş (ad=${candidate.displayName})")
            }
            val expectedLow = candidate.confidence < RecognitionResponseValidator.LOW_CONFIDENCE_THRESHOLD
            if (candidate.lowConfidence != expectedLow) {
                add(
                    "lowConfidence eşikle tutarsız (${candidate.displayName}): " +
                        "güven=${candidate.confidence}, lowConfidence=${candidate.lowConfidence}",
                )
            }
        }
    }

    /**
     * Ortam locale'inden bağımsız metin katlama: küçük harf, Türkçe `İ`/`I`/`ı`/`i`
     * eşitlemesi, birleşik/aksanlı işaretlerin temizlenmesi ve boşluk normalizasyonu.
     */
    fun fold(raw: String): String {
        val turkishNormalized = buildString(raw.length) {
            raw.forEach { ch ->
                when (ch) {
                    'İ', 'I', 'ı', 'i' -> append('i')
                    else -> append(ch)
                }
            }
        }

        val decomposed = Normalizer.normalize(turkishNormalized, Normalizer.Form.NFD)
        val cleaned = buildString(decomposed.length) {
            decomposed.forEach { ch ->
                when {
                    Character.getType(ch) == Character.NON_SPACING_MARK.toInt() -> Unit
                    ch.isLetterOrDigit() -> append(ch.lowercaseChar())
                    else -> append(' ')
                }
            }
        }
        return cleaned.split(' ').filter { it.isNotBlank() }.joinToString(" ")
    }

    /**
     * Adayın bir beklenen etiketle eşleşip eşleşmediğini belirler.
     *
     * Kural: aday `ingredientId` etiketle eşitse ya da aday `displayName` ile
     * etiket katlanmış ([fold]) biçimde eşitse eşleşir.
     */
    fun matchesLabel(candidate: IngredientCandidate, label: String): Boolean {
        val trimmedLabel = label.trim()
        if (trimmedLabel.isEmpty()) return false
        if (candidate.ingredientId.equals(trimmedLabel, ignoreCase = true)) return true
        val foldedLabel = fold(trimmedLabel)
        if (foldedLabel.isEmpty()) return false
        return fold(candidate.displayName) == foldedLabel
    }

    /**
     * Tek bir görselin aday listesini beklenen etiketlerle bire bir eşleştirir.
     *
     * Adaylar güven skoruna göre azalan sırada işlenir; böylece aynı etikete
     * düşen iki adaydan en yüksek güvenlisi TP sayılır, ikincisi çifte sayımı
     * önlemek için FP olur. Ayrıca bu sıralama, güven kovalarındaki `>= eşik`
     * TP/FP toplamlarının eşik üstü özetle bire bir tutarlı kalmasını sağlar.
     */
    fun matchImage(
        expectedLabels: List<String>,
        candidates: List<IngredientCandidate>,
    ): ImageMatchResult {
        val normalizedLabels = expectedLabels.map { it.trim() }.filter { it.isNotEmpty() }
        val remainingIndices = normalizedLabels.indices.toMutableList()

        var tp = 0
        val extraCandidates = mutableListOf<IngredientCandidate>()
        val candidateMatches = mutableListOf<CandidateMatch>()

        // Güven skoruna göre azalan sıra: yüksek güvenli aday önce eşleşir.
        val orderedCandidates = candidates.sortedByDescending { it.confidence }

        orderedCandidates.forEach { candidate ->
            // Önce doğrudan ingredientId eşleşmesi, yoksa katlanmış displayName eşleşmesi.
            val matchedIndex = remainingIndices.firstOrNull { idx ->
                candidate.ingredientId.equals(normalizedLabels[idx], ignoreCase = true)
            } ?: remainingIndices.firstOrNull { idx ->
                matchesLabel(candidate, normalizedLabels[idx])
            }

            if (matchedIndex != null) {
                remainingIndices.remove(matchedIndex)
                tp++
                candidateMatches += CandidateMatch(candidate = candidate, isTruePositive = true)
            } else {
                extraCandidates += candidate
                candidateMatches += CandidateMatch(candidate = candidate, isTruePositive = false)
            }
        }

        val missedLabels = remainingIndices.map { normalizedLabels[it] }
        return ImageMatchResult(
            tp = tp,
            fp = extraCandidates.size,
            fn = missedLabels.size,
            missedLabels = missedLabels,
            extraCandidates = extraCandidates,
            candidateMatches = candidateMatches,
        )
    }

    /**
     * Tüm görsel sonuçlarından iki eşikli mikro metrikleri, güven kovalarını
     * ve gecikme yüzdeliklerini hesaplar.
     */
    fun evaluate(inputs: List<ImageEvalInput>): EvaluationSummary {
        val threshold = RecognitionResponseValidator.LOW_CONFIDENCE_THRESHOLD

        var allTp = 0
        var allFp = 0
        var allFn = 0
        var highTp = 0
        var highFp = 0
        var highFn = 0

        val bucketTp = IntArray(BUCKET_SPECS.size)
        val bucketFp = IntArray(BUCKET_SPECS.size)

        val imageResults = inputs.map { input ->
            val response = input.response
            if (response == null || input.error != null) {
                ImageEvalResult(
                    fileName = input.fileName,
                    expectedLabels = input.expectedLabels,
                    outcome = response?.outcome,
                    elapsedMillis = input.elapsedMillis,
                    error = input.error ?: "Yanıt alınamadı",
                    contractViolations = input.contractViolations,
                    allCandidates = null,
                    aboveThreshold = null,
                )
            } else {
                val allMatch = matchImage(input.expectedLabels, response.candidates)
                val highCandidates = response.candidates.filter { it.confidence >= threshold }
                val highMatch = matchImage(input.expectedLabels, highCandidates)

                allTp += allMatch.tp
                allFp += allMatch.fp
                allFn += allMatch.fn

                highTp += highMatch.tp
                highFp += highMatch.fp
                highFn += highMatch.fn

                allMatch.candidateMatches.forEach { match ->
                    val bucketIndex = bucketIndexFor(match.candidate.confidence)
                    if (match.isTruePositive) {
                        bucketTp[bucketIndex]++
                    } else {
                        bucketFp[bucketIndex]++
                    }
                }

                ImageEvalResult(
                    fileName = input.fileName,
                    expectedLabels = input.expectedLabels,
                    outcome = response.outcome,
                    elapsedMillis = input.elapsedMillis,
                    error = null,
                    contractViolations = input.contractViolations,
                    allCandidates = allMatch,
                    aboveThreshold = highMatch,
                )
            }
        }

        val buckets = BUCKET_SPECS.mapIndexed { index, spec ->
            ConfidenceBucket(
                label = spec.label,
                belowThreshold = spec.belowThreshold,
                tp = bucketTp[index],
                fp = bucketFp[index],
            )
        }

        val latencies = imageResults.map { it.elapsedMillis }
        val successfulLatencies = imageResults.filter { it.error == null }.map { it.elapsedMillis }
        val p95 = latencies.takeIf { it.isNotEmpty() }?.let { LatencyStats.percentile(it, 95) }
        val rolloutStatus = RolloutLatencyThresholds.evaluateRecognize(p95)

        return EvaluationSummary(
            images = imageResults,
            allCandidates = ThresholdSummary(tp = allTp, fp = allFp, fn = allFn),
            aboveThreshold = ThresholdSummary(tp = highTp, fp = highFp, fn = highFn),
            buckets = buckets,
            p95LatencyMillis = p95,
            medianLatencyMillis = latencies.takeIf { it.isNotEmpty() }?.let { LatencyStats.percentile(it, 50) },
            successfulP95LatencyMillis = successfulLatencies.takeIf { it.isNotEmpty() }?.let { LatencyStats.percentile(it, 95) },
            successfulMedianLatencyMillis = successfulLatencies.takeIf { it.isNotEmpty() }?.let { LatencyStats.percentile(it, 50) },
            rolloutLatencyEvaluation = rolloutStatus.name,
        )
    }

    /** Oranı yüzde + ondalık olarak biçimlendirir; `null` ise [UNDEFINED_METRIC]. */
    fun formatRatio(value: Double?): String =
        if (value == null) UNDEFINED_METRIC
        else String.format(Locale.US, "%.3f (%.1f%%)", value, value * 100.0)

    /**
     * Değerlendirme sonucunu Markdown raporu olarak üretir.
     *
     * Görsel dosya adları rapora yazılır; görsel içeriği (ham bayt / base64)
     * hiçbir zaman rapora girmez.
     */
    fun renderMarkdownReport(
        modelName: String,
        thinkingBudget: Int?,
        summary: EvaluationSummary,
        skipped: List<SkippedItem>,
        costSnapshot: LlmCostReporter.CostSnapshot,
        generatedAt: Instant = Instant.now(),
    ): String {
        val threshold = RecognitionResponseValidator.LOW_CONFIDENCE_THRESHOLD
        val totalTokens = costSnapshot.promptTokens + costSnapshot.outputTokens + costSnapshot.thoughtsTokens
        val thinkingLabel = when (thinkingBudget) {
            null -> "varsayılan (gönderilmiyor)"
            LlmThinkingBudget.MIN_BUDGET -> "0 (kapalı)"
            LlmThinkingBudget.DYNAMIC_BUDGET -> "-1 (dinamik)"
            else -> "$thinkingBudget"
        }

        val belowBuckets = summary.buckets.filter { it.belowThreshold }
        val aboveBuckets = summary.buckets.filterNot { it.belowThreshold }
        val belowSummary = ThresholdSummary(
            tp = belowBuckets.sumOf { it.tp },
            fp = belowBuckets.sumOf { it.fp },
            fn = 0,
        )
        val aboveBucketSummary = ThresholdSummary(
            tp = aboveBuckets.sumOf { it.tp },
            fp = aboveBuckets.sumOf { it.fp },
            fn = 0,
        )

        return buildString {
            appendLine("# Malzeme tanıma canlı doğruluk değerlendirmesi")
            appendLine()
            appendLine("## Koşu özeti")
            appendLine()
            appendLine("| Alan | Değer |")
            appendLine("|---|---|")
            appendLine("| Koşu zamanı | $generatedAt |")
            appendLine("| Model | `$modelName` |")
            appendLine("| Düşünme bütçesi (`${LlmThinkingBudget.ENV}`) | $thinkingLabel |")
            appendLine("| Değerlendirilen görsel sayısı | ${summary.evaluatedCount} |")
            appendLine("| Çağrı hatası alan görsel | ${summary.errorCount} |")
            appendLine("| Atlanan dosya sayısı | ${skipped.size} |")
            appendLine("| p50 gecikme — tümü (medyan) | ${summary.medianLatencyMillis?.let { "$it ms" } ?: UNDEFINED_METRIC} |")
            appendLine("| p95 gecikme — tümü | ${summary.p95LatencyMillis?.let { "$it ms" } ?: UNDEFINED_METRIC} |")
            appendLine(
                "| p50 gecikme — yalnız başarılı (hata/istisna dışı) | " +
                    "${summary.successfulMedianLatencyMillis?.let { "$it ms" } ?: UNDEFINED_METRIC} |",
            )
            appendLine(
                "| p95 gecikme — yalnız başarılı (hata/istisna dışı) | " +
                    "${summary.successfulP95LatencyMillis?.let { "$it ms" } ?: UNDEFINED_METRIC} |",
            )
            appendLine("| LLM çağrı sayısı | ${costSnapshot.calls} |")
            appendLine(
                "| Toplam token | $totalTokens " +
                    "(giriş: ${costSnapshot.promptTokens}, çıkış: ${costSnapshot.outputTokens}, " +
                    "düşünme: ${costSnapshot.thoughtsTokens}) |",
            )
            appendLine("| Tahmini maliyet (USD) | $${costSnapshot.estimatedCostUsd.toPlainString()} |")
            appendLine()
            appendLine(
                "> Kalite metriklerinin (precision/recall) eşikleri **ürün sahibi tarafından onaylanmadı** " +
                    "(issue #3, #11). Bu metrikler koşuyu düşürmez; yalnızca sözleşme ihlalleri ve çağrı hataları düşürür.",
            )
            appendLine()

            val p95Status = RolloutLatencyThresholds.evaluateRecognize(summary.p95LatencyMillis)
            val measuredP95Text = summary.p95LatencyMillis?.let { "$it ms" } ?: "—"

            appendLine("## Rollout eşikleriyle karşılaştırma")
            appendLine()
            appendLine("| Metrik | Ölçüm (ms) | Kapı (< 20 sn, öneri) | Hedef/alarm | Sonuç |")
            appendLine("|---|---:|---|---|---|")
            appendLine(
                "| p95 — tümü | $measuredP95Text | < ${RolloutLatencyThresholds.RECOGNIZE_GATE_MS} ms (öneri) | — | ${p95Status.label} |",
            )
            appendLine()
            appendLine(
                "> **Not:** 20 sn kapısı **öneridir** ve ilk staging ölçümüyle (#178) doğrulanacaktır " +
                    "(kaynak: `docs/rollout-izleme.md`). Rollout kapısı Cloud Monitoring'deki tüm istekler p95'ine uygulanır; " +
                    "eval örneklemi küçüktür, bu rapor kapı kurmaz ve koşuyu düşürmez. " +
                    "Düşünme bütçesi (`${LlmThinkingBudget.ENV}`): $thinkingLabel.",
            )
            appendLine()

            appendLine("## Özet metrikler (mikro)")
            appendLine()
            appendLine("| Eşik | TP | FP | FN | Mikro Precision | Mikro Recall |")
            appendLine("|---|---:|---:|---:|---|---|")
            appendLine(
                "| Tüm adaylar | ${summary.allCandidates.tp} | ${summary.allCandidates.fp} | " +
                    "${summary.allCandidates.fn} | ${summary.allCandidates.formattedPrecision()} | " +
                    "${summary.allCandidates.formattedRecall()} |",
            )
            appendLine(
                "| Güven ≥ $threshold (`LOW_CONFIDENCE_THRESHOLD`) | ${summary.aboveThreshold.tp} | " +
                    "${summary.aboveThreshold.fp} | ${summary.aboveThreshold.fn} | " +
                    "${summary.aboveThreshold.formattedPrecision()} | ${summary.aboveThreshold.formattedRecall()} |",
            )
            appendLine()

            appendLine("## Güven dağılımı (eşik: $threshold)")
            appendLine()
            appendLine("| Kova | Eşik konumu | TP | FP | Toplam | Kova Precision |")
            appendLine("|---|---|---:|---:|---:|---|")
            summary.buckets.forEach { bucket ->
                val zone = if (bucket.belowThreshold) "Eşik altı (< $threshold)" else "Eşik üstü (≥ $threshold)"
                appendLine(
                    "| ${bucket.label} | $zone | ${bucket.tp} | ${bucket.fp} | " +
                        "${bucket.total} | ${bucket.formattedPrecision()} |",
                )
            }
            appendLine(
                "| **Ara toplam** | **Eşik altı (< $threshold)** | **${belowSummary.tp}** | " +
                    "**${belowSummary.fp}** | **${belowSummary.tp + belowSummary.fp}** | " +
                    "**${belowSummary.formattedPrecision()}** |",
            )
            appendLine(
                "| **Ara toplam** | **Eşik üstü (≥ $threshold)** | **${aboveBucketSummary.tp}** | " +
                    "**${aboveBucketSummary.fp}** | **${aboveBucketSummary.tp + aboveBucketSummary.fp}** | " +
                    "**${aboveBucketSummary.formattedPrecision()}** |",
            )
            appendLine()

            appendLine("## Görsel bazlı sonuçlar")
            appendLine()
            appendLine(
                "| Görsel | Durum | Gecikme (ms) | TP / FP / FN (tümü) | TP / FP / FN (≥ $threshold) | " +
                    "Kaçırılan etiketler | Fazla adaylar |",
            )
            appendLine("|---|---|---:|---|---|---|---|")
            summary.images.forEach { image ->
                val safeName = image.fileName.escapeMarkdownCell()
                if (image.error != null || image.allCandidates == null || image.aboveThreshold == null) {
                    appendLine(
                        "| `$safeName` | HATA: ${image.error.orEmpty().escapeMarkdownCell()} | " +
                            "${image.elapsedMillis} | - | - | - | - |",
                    )
                } else {
                    val all = image.allCandidates
                    val high = image.aboveThreshold
                    val missed = all.missedLabels
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString(", ") { it.escapeMarkdownCell() }
                        ?: "-"
                    val extras = all.extraCandidates
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString(", ") { candidate ->
                            val score = String.format(Locale.US, "%.2f", candidate.confidence)
                            "${candidate.displayName.escapeMarkdownCell()} ($score)"
                        }
                        ?: "-"
                    appendLine(
                        "| `$safeName` | ${image.outcome ?: "-"} | ${image.elapsedMillis} | " +
                            "${all.tp} / ${all.fp} / ${all.fn} | ${high.tp} / ${high.fp} / ${high.fn} | " +
                            "$missed | $extras |",
                    )
                }
            }
            appendLine()

            appendLine("## Atlanan dosyalar")
            appendLine()
            if (skipped.isEmpty()) {
                appendLine("Atlanan dosya yok.")
            } else {
                appendLine("| Dosya | Neden |")
                appendLine("|---|---|")
                skipped.forEach { item ->
                    appendLine("| `${item.fileName.escapeMarkdownCell()}` | ${item.reason.escapeMarkdownCell()} |")
                }
            }
            appendLine()

            val allViolations = summary.images.flatMap { image ->
                val errors = listOfNotNull(image.error?.let { "${image.fileName}: çağrı hatası → $it" })
                val violations = image.contractViolations.map { "${image.fileName}: $it" }
                errors + violations
            }
            if (allViolations.isNotEmpty()) {
                appendLine("## Sözleşme ihlalleri ve çağrı hataları")
                appendLine()
                allViolations.forEach { line ->
                    appendLine("- ${line.escapeMarkdownCell()}")
                }
                appendLine()
            }
        }
    }

    internal fun bucketIndexFor(confidence: Double): Int {
        val threshold = RecognitionResponseValidator.LOW_CONFIDENCE_THRESHOLD
        return when {
            confidence < 0.2 -> 0
            confidence < 0.4 -> 1
            confidence < threshold -> 2
            confidence < 0.8 -> 3
            else -> 4
        }
    }

    private fun String.escapeMarkdownCell(): String =
        replace("|", "\\|").replace("\r", " ").replace("\n", " ")

    private data class BucketSpec(
        val label: String,
        val belowThreshold: Boolean,
    )

    private val BUCKET_SPECS: List<BucketSpec> = listOf(
        BucketSpec(label = "0.0–0.2", belowThreshold = true),
        BucketSpec(label = "0.2–0.4", belowThreshold = true),
        BucketSpec(label = "0.4–0.6", belowThreshold = true),
        BucketSpec(label = "0.6–0.8", belowThreshold = false),
        BucketSpec(label = "0.8–1.0", belowThreshold = false),
    )
}
