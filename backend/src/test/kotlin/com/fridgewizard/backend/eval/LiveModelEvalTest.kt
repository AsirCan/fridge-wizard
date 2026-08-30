package com.fridgewizard.backend.eval

import com.fridgewizard.backend.recipe.LlmRecipeGenerator
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import java.io.File
import java.time.Instant
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.test.runTest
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
 * Rapor `backend/build/reports/ai-eval/report.md` altına yazılır.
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
    fun `altin set canli modelde degerlendirilir`() = runTest {
        val apiKey = System.getenv(API_KEY_ENV) ?: System.getenv(FALLBACK_KEY_ENV)
        Assume.assumeTrue(
            "$API_KEY_ENV tanımlı değil; canlı model değerlendirmesi atlandı " +
                "(ücretli koşu — TEST_LOG.md'ye kaydedilir).",
            !apiKey.isNullOrBlank(),
        )

        val client = HttpClient(CIO) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        val generator = LlmRecipeGenerator(apiKey = apiKey!!, client = client)
        val goldenSet = GoldenSetLoader.load()

        val results = goldenSet.cases.map { case ->
            val request = case.toValidatedRequest()
            var report: RecipeQualityEvaluator.Report? = null
            var error: String? = null

            val elapsed = measureTimeMillis {
                try {
                    report = RecipeQualityEvaluator.evaluate(case, request, generator.generate(request))
                } catch (e: Exception) {
                    error = e.message ?: e::class.simpleName
                }
            }
            CaseResult(case, report, error, elapsed)
        }

        client.close()

        val reportFile = writeReport(goldenSet.version, results)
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

    private data class CaseResult(
        val case: GoldenCase,
        val report: RecipeQualityEvaluator.Report?,
        val error: String?,
        val elapsedMillis: Long,
    )

    private fun writeReport(version: String, results: List<CaseResult>): File {
        val dir = File("build/reports/ai-eval").apply { mkdirs() }
        val file = File(dir, "report.md")

        val latencies = results.map { it.elapsedMillis }.sorted()
        val p95 = latencies.getOrNull(((latencies.size - 1) * 95) / 100) ?: 0L

        file.writeText(
            buildString {
                appendLine("# AI kalite değerlendirmesi — altın set `$version`")
                appendLine()
                appendLine("| Alan | Değer |")
                appendLine("|---|---|")
                appendLine("| Koşu zamanı | ${Instant.now()} |")
                appendLine("| Vaka sayısı | ${results.size} |")
                appendLine("| Geçen | ${results.count { it.report?.passed == true }} |")
                appendLine("| p95 gecikme | $p95 ms |")
                appendLine("| Medyan gecikme | ${latencies.getOrNull(latencies.size / 2) ?: 0} ms |")
                appendLine()
                appendLine("> Eşikler **ürün sahibi tarafından onaylanmadı** (issue #11 kabul ölçütü).")
                appendLine("> Bu rapor ölçüm sunar, kapı kurmaz.")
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
        return file
    }

    private companion object {
        const val API_KEY_ENV = "LLM_API_KEY"
        const val FALLBACK_KEY_ENV = "GEMINI_API_KEY"

        /**
         * Modelin **kalitesi** hakkındaki ölçütler: raporlanır, koşuyu
         * düşürmez. Eşikleri ürün sahibi onaylayınca kapıya taşınacak.
         */
        val QUALITY_CRITERIA = setOf(
            "adımlar uygulanabilir ve sıralı",
            "süre sınırına uyuluyor",
        )
    }
}
