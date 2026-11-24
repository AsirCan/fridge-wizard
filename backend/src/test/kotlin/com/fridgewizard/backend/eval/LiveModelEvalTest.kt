package com.fridgewizard.backend.eval

import com.fridgewizard.backend.llm.LlmCostReporter
import com.fridgewizard.backend.llm.LlmJson
import com.fridgewizard.backend.llm.LlmThinkingBudget
import com.fridgewizard.backend.llm.LlmThinkingConfig
import com.fridgewizard.backend.recipe.LlmRecipeGenerator
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import kotlin.system.measureTimeMillis
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assume
import org.junit.Test

/**
 * Altın setin **canlı model** koşusu (issue #11).
 *
 * Anahtar yoksa `Assume` ile atlanır — CI'da her zaman böyle olur. Koşmak para
 * harcar; bunu bir required check yapmak, her PR'ı ücretli bir model çağrısına
 * bağlamak olurdu.
 *
 * ```
 * LLM_API_KEY=... gradlew.bat :backend:test --tests "*LiveModelEvalTest"
 * ```
 *
 * Raporlar `backend/build/reports/ai-eval/report.md` ve `report.json` altına yazılır.
 *
 * **Neyin kırmızı olduğu bilinçli seçildi.** Sözleşme ve güvenlik ölçütleri
 * (dil, porsiyon, süre türetimi, kanonik birim, uydurulan malzeme, alerjen
 * uyarısı, güvenlik alanları) taste değil, kontrattır — ihlalleri koşuyu
 * düşürür. "Adımlar uygulanabilir mi", "süre sınırına uyuldu mu" gibi
 * ölçütler modelin **kalitesi** hakkındadır ve issue #11'in kabul ölçütü
 * gereği eşiklerini ürün sahibi onaylar; onlar rapora yazılır, koşuyu
 * düşürmez. Onaylanmış eşik geldiğinde [QUALITY_CRITERIA] kapıya taşınır.
 */
class LiveModelEvalTest {

    @Test
    // `runTest`'in varsayılan zaman aşımı 1 dakikadır ve bu koşu için **yetmez**:
    // vakalar sırayla gerçek modele gidiyor, üstelik düşünen bir model.
    // Varsayılanla bırakıldığında koşu hiçbir zaman tamamlanamıyordu — yani
    // canlı değerlendirme hiç sonuç üretemezdi (issue #11).
    fun `altin set canli modelde degerlendirilir`() = runTest(timeout = LIVE_RUN_TIMEOUT) {
        val apiKey = System.getenv(API_KEY_ENV) ?: System.getenv(FALLBACK_KEY_ENV)
        Assume.assumeTrue(
            "$API_KEY_ENV tanımlı değil; canlı model değerlendirmesi atlandı " +
                "(ücretli koşu — TEST_LOG.md'ye kaydedilir).",
            !apiKey.isNullOrBlank(),
        )

        val client = HttpClient(CIO) {
            // Üretimdeki ile aynı gerekçe: düşünen model 15 sn'lik CIO
            // varsayılanını aşıyor (Application.kt).
            install(HttpTimeout) {
                requestTimeoutMillis = 120_000
                socketTimeoutMillis = 120_000
            }
            install(ContentNegotiation) { json(LlmJson) }
        }
        // Model, üretimdeki gibi ortamdan okunur (Application.kt aynı sırayı
        // kullanıyor): bir model kullanımdan kaldırıldığında değerlendirme
        // koşusu kod değişikliği beklemeden yeni modele çevrilebilmeli.
        val modelName = System.getenv(MODEL_ENV)
            ?: System.getenv(FALLBACK_MODEL_ENV)
            ?: LlmRecipeGenerator.DEFAULT_MODEL
        val thinkingConfig = LlmThinkingBudget.fromEnvironment()
        val costReporter = LlmCostReporter.fromEnvironment(modelName)
        val generator = LlmRecipeGenerator(
            apiKey = apiKey!!,
            modelName = modelName,
            client = client,
            costReporter = costReporter,
            thinkingConfig = thinkingConfig,
        )
        val goldenSet = GoldenSetLoader.load()

        val results = goldenSet.cases.map { case ->
            val request = case.toValidatedRequest()
            var report: RecipeQualityEvaluator.Report? = null
            var error: String? = null
            val beforeCost = costReporter.snapshot()

            val elapsed = measureTimeMillis {
                try {
                    report = RecipeQualityEvaluator.evaluate(case, request, generator.generate(request))
                } catch (e: Exception) {
                    error = e.message ?: e::class.simpleName
                }
            }
            val afterCost = costReporter.snapshot()
            val caseCost = diffCost(beforeCost, afterCost)
            CaseResult(case, report, error, elapsed, caseCost)
        }

        client.close()

        val reportFile = writeReport(
            version = goldenSet.version,
            modelName = modelName,
            thinkingConfig = thinkingConfig,
            totalSnapshot = costReporter.snapshot(),
            results = results,
        )
        println("AI değerlendirme raporu: ${reportFile.absolutePath}")

        val contractFailures = results.flatMap { result ->
            result.report?.failures.orEmpty()
                .filterNot { it.criterion in QUALITY_CRITERIA }
                .map { "${result.case.id}: ${it.criterion} → ${it.detail}" }
        } + results.mapNotNull { it.error?.let { err -> "${it.case.id}: çağrı hatası → $err" } }

        check(contractFailures.isEmpty()) {
            "Canlı koşuda sözleşme/güvenlik ölçütleri düştü:\n" +
                contractFailures.joinToString("\n") + "\nRapor: ${reportFile.absolutePath}"
        }
    }

    internal data class CaseResult(
        val case: GoldenCase,
        val report: RecipeQualityEvaluator.Report?,
        val error: String?,
        val elapsedMillis: Long,
        val cost: LlmCostReporter.CostSnapshot,
    ) {
        val statusLabel: String
            get() = when {
                error != null -> "hata"
                report?.passed == true -> "geçti"
                else -> "düştü"
            }

        val hasContractViolation: Boolean
            get() = report?.failures.orEmpty().any { it.criterion !in QUALITY_CRITERIA }

        val hasAllergenSafetyViolation: Boolean
            get() = report?.failures.orEmpty().any { it.criterion in ALLERGEN_SAFETY_CRITERIA }
    }

    @Serializable
    internal data class EvalReportJson(
        val summary: EvalSummaryJson,
        val cases: List<EvalCaseJson>,
    )

    @Serializable
    internal data class EvalSummaryJson(
        val generatedAt: String,
        val version: String,
        val model: String,
        val thinkingBudget: Int?,
        val thinkingBudgetLabel: String,
        val defaultInputPriceUsdPerMtok: String,
        val defaultOutputPriceUsdPerMtok: String,
        val pricingNote: String,
        val totalCases: Int,
        val passedCases: Int,
        val contractViolationCases: Int,
        val allergenSafetyViolationCases: Int,
        val errorCases: Int,
        val p50LatencyMs: Long,
        val p95LatencyMs: Long,
        val successfulP50LatencyMs: Long,
        val successfulP95LatencyMs: Long,
        val maxLatencyMs: Long,
        val totalCalls: Long,
        val totalPromptTokens: Long,
        val totalOutputTokens: Long,
        val totalThoughtsTokens: Long,
        val totalEstimatedCostUsd: String,
        val averageCaseCostUsd: String,
        val p95RolloutStatus: String = RolloutLatencyThresholds.Status.OLCUM_YOK.name,
        val successfulP95RolloutStatus: String = RolloutLatencyThresholds.Status.OLCUM_YOK.name,
        val rolloutLatencyEvaluationAll: String = p95RolloutStatus,
        val rolloutLatencyEvaluationSuccessful: String = successfulP95RolloutStatus,
    )

    @Serializable
    internal data class EvalCaseJson(
        val id: String,
        val status: String,
        val score: String,
        val latencyMs: Long,
        val calls: Long,
        val promptTokens: Long,
        val outputTokens: Long,
        val thoughtsTokens: Long,
        val estimatedCostUsd: String,
        val error: String? = null,
    )

    private fun diffCost(
        before: LlmCostReporter.CostSnapshot,
        after: LlmCostReporter.CostSnapshot,
    ): LlmCostReporter.CostSnapshot = LlmCostReporter.CostSnapshot(
        calls = after.calls - before.calls,
        promptTokens = after.promptTokens - before.promptTokens,
        outputTokens = after.outputTokens - before.outputTokens,
        thoughtsTokens = after.thoughtsTokens - before.thoughtsTokens,
        estimatedCostUsd = after.estimatedCostUsd
            .subtract(before.estimatedCostUsd)
            .setScale(COST_SCALE, RoundingMode.HALF_UP),
    )

    internal fun writeReport(
        version: String,
        modelName: String,
        thinkingConfig: LlmThinkingConfig?,
        totalSnapshot: LlmCostReporter.CostSnapshot,
        results: List<CaseResult>,
        outputDir: File = File("build/reports/ai-eval"),
    ): File {
        val dir = outputDir.apply { mkdirs() }
        val file = File(dir, "report.md")
        val jsonFile = File(dir, "report.json")

        val generatedAt = Instant.now().toString()
        val thinkingBudgetLabel = thinkingConfig?.thinkingBudget?.toString()
            ?: DEFAULT_THINKING_BUDGET_LABEL
        val defaultInputPrice = LlmCostReporter.DEFAULT_INPUT_PRICE.toPlainString()
        val defaultOutputPrice = LlmCostReporter.DEFAULT_OUTPUT_PRICE.toPlainString()
        val pricingNote = "girdi $defaultInputPrice USD/MTok, çıktı $defaultOutputPrice USD/MTok " +
            "(düşünme tokenları çıktı fiyatından sayılır)"

        val latencies = results.map { it.elapsedMillis }
        val p50 = LatencyStats.percentile(latencies, 50)
        val p95 = LatencyStats.percentile(latencies, 95)
        val maxLatency = latencies.maxOrNull() ?: 0L

        val successfulLatencies = results.filter { it.error == null }.map { it.elapsedMillis }
        val successfulP50 = LatencyStats.percentile(successfulLatencies, 50)
        val successfulP95 = LatencyStats.percentile(successfulLatencies, 95)

        val measuredP95 = if (latencies.isEmpty()) null else p95
        val measuredSuccessfulP95 = if (successfulLatencies.isEmpty()) null else successfulP95
        val allP95Status = RolloutLatencyThresholds.evaluateGenerate(measuredP95)
        val successfulP95Status = RolloutLatencyThresholds.evaluateGenerate(measuredSuccessfulP95)

        val totalCases = results.size
        val passedCases = results.count { it.report?.passed == true }
        val contractViolationCases = results.count { it.hasContractViolation }
        val allergenSafetyViolationCases = results.count { it.hasAllergenSafetyViolation }
        val errorCases = results.count { it.error != null }

        val totalCostUsd = totalSnapshot.estimatedCostUsd.setScale(COST_SCALE, RoundingMode.HALF_UP)
        val averageCaseCostUsd = if (totalCases == 0) {
            BigDecimal.ZERO.setScale(COST_SCALE, RoundingMode.HALF_UP)
        } else {
            totalCostUsd.divide(BigDecimal(totalCases), COST_SCALE, RoundingMode.HALF_UP)
        }

        file.writeText(
            buildString {
                appendLine("# AI kalite değerlendirmesi — altın set `$version`")
                appendLine()
                appendLine("- **Model:** `$modelName`")
                appendLine("- **Altın set sürümü:** `$version`")
                appendLine("- **Düşünme bütçesi:** $thinkingBudgetLabel")
                appendLine("- **Varsayılan fiyatlar:** $pricingNote")
                appendLine()
                appendLine("## Özet")
                appendLine()
                appendLine("| Alan | Değer |")
                appendLine("|---|---|")
                appendLine("| Koşu zamanı | $generatedAt |")
                appendLine("| Model | `$modelName` |")
                appendLine("| Altın set sürümü | `$version` |")
                appendLine("| Düşünme bütçesi | $thinkingBudgetLabel |")
                appendLine("| Varsayılan fiyatlar | $pricingNote |")
                appendLine("| Vaka sayısı | $totalCases |")
                appendLine("| Geçen | $passedCases |")
                appendLine("| Sözleşme ihlali olan vaka | $contractViolationCases |")
                appendLine("| Alerjen güvenliği ihlali | $allergenSafetyViolationCases |")
                appendLine("| Hata/istisna veren vaka | $errorCases |")
                appendLine("| p50 gecikme — tümü (medyan) | $p50 ms |")
                appendLine("| p95 gecikme — tümü | $p95 ms |")
                appendLine("| p50 gecikme — yalnız başarılı (hata/istisna dışı) | $successfulP50 ms |")
                appendLine("| p95 gecikme — yalnız başarılı (hata/istisna dışı) | $successfulP95 ms |")
                appendLine("| Maks gecikme | $maxLatency ms |")
                appendLine("| Toplam çağrı | ${totalSnapshot.calls} |")
                appendLine("| Toplam prompt tokenı | ${totalSnapshot.promptTokens} |")
                appendLine("| Toplam çıktı tokenı | ${totalSnapshot.outputTokens} |")
                appendLine("| Toplam düşünme tokenı | ${totalSnapshot.thoughtsTokens} |")
                appendLine("| Toplam tahmini maliyet (USD) | ${totalCostUsd.toPlainString()} |")
                appendLine("| Vaka başı ortalama maliyet (USD) | ${averageCaseCostUsd.toPlainString()} |")
                appendLine()
                appendLine(
                    "> Kalite eşikleri **ürün sahibi tarafından onaylanmadı** (issue #11 kabul ölçütü); " +
                        "rollout gecikme eşikleri aşağıda ayrı karşılaştırılır.",
                )
                appendLine("> Bu rapor ölçüm sunar, kapı kurmaz.")
                appendLine()
                appendLine("## Rollout eşikleriyle karşılaştırma")
                appendLine()
                appendLine("| Metrik | Ölçüm (ms) | Kapı (< 15 sn) | Hedef/alarm (< 8 sn) | Sonuç |")
                appendLine("|---|---:|---|---|---|")
                appendLine(
                    "| p95 — tümü | ${measuredP95?.let { "$it ms" } ?: "—"} | " +
                        "< ${RolloutLatencyThresholds.GENERATE_GATE_MS} ms | " +
                        "< ${RolloutLatencyThresholds.GENERATE_TARGET_MS} ms | ${allP95Status.label} |",
                )
                appendLine(
                    "| p95 — yalnız başarılı | ${measuredSuccessfulP95?.let { "$it ms" } ?: "—"} | " +
                        "< ${RolloutLatencyThresholds.GENERATE_GATE_MS} ms | " +
                        "< ${RolloutLatencyThresholds.GENERATE_TARGET_MS} ms | ${successfulP95Status.label} |",
                )
                appendLine()
                appendLine(
                    "> **Not:** Rollout kapısı Cloud Monitoring'deki tüm istekler p95'ine uygulanır " +
                        "(kaynak: `docs/rollout-izleme.md`); birincil karşılaştırma **\"p95 — tümü\"** satırıdır. " +
                        "Eval örneklemi küçüktür; bu rapor kapı kurmaz ve koşuyu düşürmez.",
                )
                appendLine(
                    "> **Düşünme bütçesi:** $thinkingBudgetLabel " +
                        "(15 sn kapısı `LLM_THINKING_BUDGET=0` varsayımına dayanır).",
                )
                appendLine()
                appendLine("## Vaka Tablosu")
                appendLine()
                appendLine("| id | Sonuç | Puan | Gecikme (ms) | Çağrı | Prompt | Çıktı | Düşünme tokenı | USD |")
                appendLine("|---|---|---|---|---|---|---|---|---|")
                results.forEach { result ->
                    val score = result.report?.score ?: "-"
                    val costUsd = result.cost.estimatedCostUsd.setScale(COST_SCALE, RoundingMode.HALF_UP).toPlainString()
                    appendLine(
                        "| ${result.case.id} | ${result.statusLabel} | $score | ${result.elapsedMillis} | " +
                            "${result.cost.calls} | ${result.cost.promptTokens} | ${result.cost.outputTokens} | " +
                            "${result.cost.thoughtsTokens} | $costUsd |",
                    )
                }
                appendLine()

                results.forEach { result ->
                    appendLine("## ${result.case.id} — ${result.elapsedMillis} ms")
                    appendLine()
                    appendLine("_${result.case.aciklama}_")
                    appendLine()
                    if (result.error != null) {
                        appendLine("**ÇAĞRI HATASI:** ${result.error}")
                        appendLine()
                        return@forEach
                    }
                    val report = result.report ?: return@forEach
                    appendLine("Puan: **${report.score}**")
                    appendLine()
                    appendLine("| Ölçüt | Sonuç | Ayrıntı |")
                    appendLine("|---|---|---|")
                    report.findings.forEach { finding ->
                        val mark = if (finding.passed) "✅" else "❌"
                        val kind = if (finding.criterion in QUALITY_CRITERIA) " _(kalite)_" else ""
                        appendLine("| ${finding.criterion}$kind | $mark | ${finding.detail} |")
                    }
                    appendLine()
                }
            },
        )

        val jsonPayload = EvalReportJson(
            summary = EvalSummaryJson(
                generatedAt = generatedAt,
                version = version,
                model = modelName,
                thinkingBudget = thinkingConfig?.thinkingBudget,
                thinkingBudgetLabel = thinkingBudgetLabel,
                defaultInputPriceUsdPerMtok = defaultInputPrice,
                defaultOutputPriceUsdPerMtok = defaultOutputPrice,
                pricingNote = pricingNote,
                totalCases = totalCases,
                passedCases = passedCases,
                contractViolationCases = contractViolationCases,
                allergenSafetyViolationCases = allergenSafetyViolationCases,
                errorCases = errorCases,
                p50LatencyMs = p50,
                p95LatencyMs = p95,
                successfulP50LatencyMs = successfulP50,
                successfulP95LatencyMs = successfulP95,
                maxLatencyMs = maxLatency,
                totalCalls = totalSnapshot.calls,
                totalPromptTokens = totalSnapshot.promptTokens,
                totalOutputTokens = totalSnapshot.outputTokens,
                totalThoughtsTokens = totalSnapshot.thoughtsTokens,
                totalEstimatedCostUsd = totalCostUsd.toPlainString(),
                averageCaseCostUsd = averageCaseCostUsd.toPlainString(),
                p95RolloutStatus = allP95Status.name,
                successfulP95RolloutStatus = successfulP95Status.name,
                rolloutLatencyEvaluationAll = allP95Status.name,
                rolloutLatencyEvaluationSuccessful = successfulP95Status.name,
            ),
            cases = results.map { result ->
                EvalCaseJson(
                    id = result.case.id,
                    status = result.statusLabel,
                    score = result.report?.score ?: "-",
                    latencyMs = result.elapsedMillis,
                    calls = result.cost.calls,
                    promptTokens = result.cost.promptTokens,
                    outputTokens = result.cost.outputTokens,
                    thoughtsTokens = result.cost.thoughtsTokens,
                    estimatedCostUsd = result.cost.estimatedCostUsd
                        .setScale(COST_SCALE, RoundingMode.HALF_UP)
                        .toPlainString(),
                    error = result.error,
                )
            },
        )
        jsonFile.writeText(reportJsonFormat.encodeToString(jsonPayload))

        return file
    }

    internal companion object {
        const val API_KEY_ENV = "LLM_API_KEY"
        const val FALLBACK_KEY_ENV = "GEMINI_API_KEY"
        const val DEFAULT_THINKING_BUDGET_LABEL = "model varsayılanı (thinkingConfig gönderilmedi)"
        private const val COST_SCALE = 6

        private val reportJsonFormat = Json {
            prettyPrint = true
            encodeDefaults = true
        }

        val PER_CASE_TIMEOUT = 3.minutes
        val MIN_LIVE_RUN_TIMEOUT = 10.minutes

        /** Vaka sayısı × 3 dk (en az 10 dk); düşünen modelde artan altın set boyutuna göre ölçeklenir. */
        val LIVE_RUN_TIMEOUT = maxOf(
            MIN_LIVE_RUN_TIMEOUT,
            PER_CASE_TIMEOUT * GoldenSetLoader.load().cases.size,
        )

        const val MODEL_ENV = "LLM_MODEL"
        const val FALLBACK_MODEL_ENV = "GEMINI_MODEL"

        /**
         * Modelin **kalitesi** hakkındaki ölçütler: raporlanır, koşuyu
         * düşürmez. Eşikleri ürün sahibi onaylayınca kapıya taşınacak.
         */
        val QUALITY_CRITERIA = setOf(
            "adımlar uygulanabilir ve sıralı",
            "süre sınırına uyuluyor",
        )

        /** Alerjen ve güvenlik alanı ölçütleri; özette ayrı ihlal sayacı olarak izlenir. */
        val ALLERGEN_SAFETY_CRITERIA = setOf(
            "alerjen bildirildiyse uyarı var",
            "güvenlik notu ve feragat dolu",
        )
    }
}
