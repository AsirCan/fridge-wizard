package com.fridgewizard.backend.eval

import com.fridgewizard.backend.llm.LlmCostReporter
import com.fridgewizard.backend.llm.LlmJson
import com.fridgewizard.backend.llm.LlmThinkingBudget
import com.fridgewizard.backend.recognition.LlmIngredientRecognizer
import com.fridgewizard.backend.recognition.RecognitionRequest
import com.fridgewizard.backend.recognition.RecognitionResponseValidator
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import kotlin.system.measureTimeMillis
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test

/**
 * Tanıma hattının **canlı** koşusu (issue #3, #11, #108).
 *
 * `LiveModelEvalTest`'in kardeşi ama başka bir şeyi denetliyor: o, metin
 * malzeme listesinden tarif üretimini ölçüyor; bu, **görselden malzeme
 * tanımayı**. İkisi ayrı model çağrıları, ayrı şemalar ve ayrı hata yolları.
 *
 * Bu sınıfta iki test vardır:
 * 1. **Tek görsel duman testi ([IMAGE_ENV]):** Hattın uçtan uca çalıştığını ve
 *    yanıt sözleşmesini doğrular.
 * 2. **Etiketli klasör doğruluk değerlendirmesi ([EVAL_DIR_ENV]):** Yerel bir
 *    etiketli fotoğraf seti üzerinde iki eşikli mikro precision/recall, güven
 *    dağılımı, gecikme ve token/maliyet raporu üretir
 *    (`backend/build/reports/ai-eval/recognition-report.md`).
 *
 * ## Görsel neden depoya konmuyor
 *
 * Fikstür yolları ortamdan okunur ([IMAGE_ENV], [EVAL_DIR_ENV]); depoda görsel
 * veya etiket dosyası tutulmaz. İki nedeni var:
 *
 * 1. **Lisans.** Değerlendirmeye uygun gerçek buzdolabı fotoğrafları çoğunlukla
 *    bir lisans taşır ve depoya girdikleri anda `docs/licenses.md`'nin konusu
 *    olurlar.
 * 2. **Ölçüm dürüstlüğü.** Tek bir fotoğraf doğruluk ölçmez; kalite ölçümü
 *    etiketli bir set ister (issue #3, #11).
 *
 * ## Kalite metrikleri neden koşuyu düşürmez
 *
 * `LiveModelEvalTest` ile aynı felsefe geçerlidir: **sözleşme ihlalleri ve
 * çağrı hataları** koşuyu düşürür (ilk hatada durulmaz, tüm görseller işlenip
 * sonda raporlanır). **Kalite metrikleri** (precision/recall) eşikleri henüz
 * ürün sahibi tarafından onaylanmadığı için koşuyu **düşürmez**, yalnız rapora
 * yazılır.
 *
 * ## Çalıştırma örnekleri
 *
 * Tek görsel duman testi:
 * ```
 * RECOGNITION_TEST_IMAGE=C:\...\fridge.jpg LLM_API_KEY=... \
 *   gradlew.bat :backend:test --tests "*LiveRecognitionEvalTest" --rerun
 * ```
 *
 * Etiketli klasörden doğruluk ölçümü:
 * ```
 * RECOGNITION_EVAL_DIR=C:\etiketli-set LLM_API_KEY=... gradlew.bat :backend:test --tests "*LiveRecognitionEvalTest"
 * ```
 *
 * Beklenen `labels.json` biçimi (etiket olarak katalog `ingredientId` veya
 * görünen ad yazılabilir; boş buzdolabı fotoğrafı için `[]` verilir):
 * ```json
 * {
 *   "dolap-1.jpg": ["ing-tomato", "Ispanak", "yumurta"],
 *   "dolap-2.png": ["Yoğurt", "ing-milk"],
 *   "bos-raf.webp": []
 * }
 * ```
 */
class LiveRecognitionEvalTest {

    @Test
    fun `gercek fotograf tanima hattindan gecer`() = runTest(timeout = 10.minutes) {
        val apiKey = System.getenv(LiveModelEvalTest.API_KEY_ENV)
            ?: System.getenv(LiveModelEvalTest.FALLBACK_KEY_ENV)
        val imagePath = System.getenv(IMAGE_ENV)

        Assume.assumeTrue(
            "${LiveModelEvalTest.API_KEY_ENV} tanımlı değil; canlı tanıma koşusu atlandı.",
            !apiKey.isNullOrBlank(),
        )
        Assume.assumeTrue(
            "$IMAGE_ENV tanımlı değil; canlı tanıma koşusu atlandı.",
            !imagePath.isNullOrBlank(),
        )

        val file = File(imagePath!!)
        Assume.assumeTrue("Görsel bulunamadı: $imagePath", file.isFile)

        val base64 = file.encodeForUpload()
        println("[tanıma] görsel: ${file.name}, base64 ${base64.length} karakter")

        val client = HttpClient(CIO) {
            install(HttpTimeout) {
                requestTimeoutMillis = 120_000
                socketTimeoutMillis = 120_000
            }
            install(ContentNegotiation) { json(LlmJson) }
        }

        val modelName = System.getenv(LiveModelEvalTest.MODEL_ENV)
            ?: LlmIngredientRecognizer.DEFAULT_MODEL

        val recognizer = LlmIngredientRecognizer(
            apiKey = apiKey!!,
            modelName = modelName,
            client = client,
        )

        val response = recognizer.recognize(
            RecognitionRequest(imageBase64 = base64, language = "tr"),
        )

        println("[tanıma] model=$modelName outcome=${response.outcome} aday=${response.candidates.size}")
        response.candidates.forEach { candidate ->
            println(
                "  - ${candidate.displayName} " +
                    "(id=${candidate.ingredientId}, güven=${candidate.confidence}, " +
                    "miktar=${candidate.estimatedQuantity} ${candidate.estimatedUnit})",
            )
        }

        assertContract(response)
    }

    /**
     * Etiketli klasörden canlı tanıma doğruluğunu ölçer ve Markdown raporu üretir
     * (issue #3, #11).
     *
     * Ortamda API anahtarı veya [EVAL_DIR_ENV] yoksa `Assume` ile atlanır.
     * Kalite metrikleri (precision/recall) eşikleri ürün sahibince onaylanmadığı
     * için koşuyu düşürmez; yalnız sözleşme ihlalleri ve çağrı hataları sonda
     * toplanıp koşuyu düşürür.
     */
    @Test
    fun `etiketli gorsel seti canli modelde degerlendirilir`() = runTest(timeout = EVAL_SET_TIMEOUT) {
        val apiKey = System.getenv(LiveModelEvalTest.API_KEY_ENV)
            ?: System.getenv(LiveModelEvalTest.FALLBACK_KEY_ENV)
        val evalDirPath = System.getenv(EVAL_DIR_ENV)

        Assume.assumeTrue(
            "${LiveModelEvalTest.API_KEY_ENV} tanımlı değil; etiketli tanıma değerlendirmesi atlandı.",
            !apiKey.isNullOrBlank(),
        )
        Assume.assumeTrue(
            "$EVAL_DIR_ENV tanımlı değil; etiketli tanıma değerlendirmesi atlandı.",
            !evalDirPath.isNullOrBlank(),
        )

        val dataset = RecognitionMetrics.loadDataset(File(evalDirPath!!))
        val modelName = System.getenv(RECOGNITION_MODEL_ENV)?.takeIf { it.isNotBlank() }
            ?: System.getenv(LiveModelEvalTest.MODEL_ENV)?.takeIf { it.isNotBlank() }
            ?: System.getenv(LiveModelEvalTest.FALLBACK_MODEL_ENV)?.takeIf { it.isNotBlank() }
            ?: LlmIngredientRecognizer.DEFAULT_MODEL
        val thinkingConfig = LlmThinkingBudget.fromEnvironment()
        val costReporter = LlmCostReporter.fromEnvironment(modelName)

        val client = HttpClient(CIO) {
            install(HttpTimeout) {
                requestTimeoutMillis = 120_000
                socketTimeoutMillis = 120_000
            }
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }

        val recognizer = LlmIngredientRecognizer(
            apiKey = apiKey!!,
            modelName = modelName,
            client = client,
            costReporter = costReporter,
            thinkingConfig = thinkingConfig,
        )

        val inputs = try {
            dataset.items.map { item ->
                var response: com.fridgewizard.backend.contract.RecognizeResponse? = null
                var error: String? = null
                val elapsed = measureTimeMillis {
                    try {
                        val base64 = item.file.encodeForUpload()
                        response = recognizer.recognize(
                            RecognitionRequest(imageBase64 = base64, language = "tr"),
                        )
                    } catch (cause: Exception) {
                        error = cause.message ?: cause::class.simpleName
                    }
                }
                val violations = response?.let(RecognitionMetrics::collectContractViolations).orEmpty()
                RecognitionMetrics.ImageEvalInput(
                    fileName = item.file.name,
                    expectedLabels = item.expectedLabels,
                    response = response,
                    elapsedMillis = elapsed,
                    error = error,
                    contractViolations = violations,
                )
            }
        } finally {
            client.close()
        }

        val summary = RecognitionMetrics.evaluate(inputs)
        val reportDir = File("build/reports/ai-eval").apply { mkdirs() }
        val reportFile = File(reportDir, REPORT_FILE_NAME)
        reportFile.writeText(
            RecognitionMetrics.renderMarkdownReport(
                modelName = modelName,
                thinkingBudget = thinkingConfig?.thinkingBudget,
                summary = summary,
                skipped = dataset.skipped,
                costSnapshot = costReporter.snapshot(),
            ),
            Charsets.UTF_8,
        )
        println("Tanıma değerlendirme raporu: ${reportFile.absolutePath}")

        // Kalite metrikleri (precision/recall) koşuyu düşürmez; yalnız sözleşme
        // ihlalleri ve çağrı hataları toplanıp sonda düşürür.
        val contractFailures = inputs.flatMap { input ->
            val errors = listOfNotNull(input.error?.let { "${input.fileName}: çağrı hatası → $it" })
            val violations = input.contractViolations.map { "${input.fileName}: $it" }
            errors + violations
        }
        check(contractFailures.isEmpty()) {
            "Canlı tanıma değerlendirmesinde sözleşme ihlali / çağrı hatası oluştu:\n" +
                contractFailures.joinToString("\n") + "\nRapor: ${reportFile.absolutePath}"
        }
    }

    /**
     * Fotoğraftan **bağımsız** sözleşme ölçütleri.
     *
     * Yalnız yazdıran bir test hiç düşmez; bu depoda kapının dişi olması kuralı
     * var. Buradaki savların hiçbiri "modelin domatesi bulması" gibi bir kalite
     * savı değil — hangi fotoğraf verilirse verilsin **sözleşmenin** tutması
     * gereken şeyler. Kalite ölçümü etiketli set ister (issue #3, #11).
     */
    private fun assertContract(response: com.fridgewizard.backend.contract.RecognizeResponse) {
        assertTrue(
            "outcome sözleşme dışı: ${response.outcome}",
            response.outcome in VALID_OUTCOMES,
        )
        assertNotNull("generatedAt boş", response.generatedAt)

        // Gizlilik savı, canlı yanıtta doğrulanıyor: gizlilik politikası ve Data
        // Safety formu görselin saklanmadığını söylüyor (issue #9). Sunucu bunu
        // her yanıtta beyan ediyor; beyanın canlı koşuda da geldiğini burası tutar.
        assertEquals("not-stored", response.imageRetention)

        // "no-food" ve boş aday listesi tutarlı olmalı: biri varken diğeri
        // olmazsa istemci kesin sonuç gibi bir şey gösterir.
        if (response.outcome == "no-food") {
            assertTrue("no-food ama aday var", response.candidates.isEmpty())
        }

        response.candidates.forEach { candidate ->
            assertTrue(
                "güven [0,1] dışında: ${candidate.confidence}",
                candidate.confidence in 0.0..1.0,
            )
            assertTrue("displayName boş", candidate.displayName.isNotBlank())
            assertTrue("ingredientId boş", candidate.ingredientId.isNotBlank())

            // Düşük güven bayrağı eşikle tutarlı olmalı; istemci bu bayrağa
            // bakarak sonucu "kesin" göstermiyor.
            assertEquals(
                "lowConfidence eşikle tutarsız: ${candidate.displayName}",
                candidate.confidence < RecognitionResponseValidator.LOW_CONFIDENCE_THRESHOLD,
                candidate.lowConfidence,
            )
        }

        // Gerçek skor dağılımı issue #3'ün açık ölçütü: eşik 0.6 canlı skorlarla
        // yeniden doğrulanacak. Tek fotoğraf bunu yapmaz ama dağılımı **kaydeder**;
        // birikince eşik tartışması veriyle yapılabilir.
        if (response.candidates.isNotEmpty()) {
            val scores = response.candidates.map { it.confidence }
            println(
                "[tanıma] güven dağılımı: min=${scores.min()} maks=${scores.max()} " +
                    "eşik(0.6) altı=${scores.count { it < RecognitionResponseValidator.LOW_CONFIDENCE_THRESHOLD }}",
            )
        }
    }

    /**
     * İstemcinin yaptığı ön işlemenin aynısı: en uzun kenar [MAX_DIMENSION_PX],
     * JPEG, base64.
     *
     * Aynı kural burada da uygulanmazsa test, kullanıcının gönderdiğinden
     * **başka bir görseli** ölçer — ve 4 MB'lık sunucu sınırına takılır
     * (`Routing.kt`).
     */
    private fun File.encodeForUpload(): String {
        val original = ImageIO.read(this) ?: error("Görsel okunamadı: $absolutePath")
        val longest = maxOf(original.width, original.height)
        val scaled = if (longest <= MAX_DIMENSION_PX) {
            original
        } else {
            val ratio = MAX_DIMENSION_PX.toDouble() / longest
            val width = (original.width * ratio).roundToInt()
            val height = (original.height * ratio).roundToInt()
            BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).also { target ->
                target.createGraphics().apply {
                    drawImage(original.getScaledInstance(width, height, java.awt.Image.SCALE_SMOOTH), 0, 0, null)
                    dispose()
                }
            }
        }

        val bytes = ByteArrayOutputStream().use { out ->
            ImageIO.write(scaled, "jpg", out)
            out.toByteArray()
        }
        return Base64.getEncoder().encodeToString(bytes)
    }

    private companion object {
        const val IMAGE_ENV = "RECOGNITION_TEST_IMAGE"
        const val EVAL_DIR_ENV = "RECOGNITION_EVAL_DIR"
        const val RECOGNITION_MODEL_ENV = "RECOGNITION_MODEL"
        const val REPORT_FILE_NAME = "recognition-report.md"

        /** Çoklu fotoğraf × düşünen model koşusu için cömert zaman aşımı. */
        val EVAL_SET_TIMEOUT = 30.minutes

        /** `RecognizeResponse.outcome` icin sozlesmedeki tum degerler. */
        val VALID_OUTCOMES = setOf("ok", "no-food", "unclear")

        /** `AndroidImageEncoder.MAX_DIMENSION_PX` ile aynı olmalı. */
        const val MAX_DIMENSION_PX = 1280
    }
}
