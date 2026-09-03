package com.fridgewizard.backend.eval

import com.fridgewizard.backend.recognition.LlmIngredientRecognizer
import com.fridgewizard.backend.recognition.RecognitionRequest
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
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assume
import org.junit.Test

/**
 * Tanıma hattının **canlı** koşusu (issue #3, #108).
 *
 * `LiveModelEvalTest`'in kardeşi ama başka bir şeyi denetliyor: o, metin
 * malzeme listesinden tarif üretimini ölçüyor; bu, **görselden malzeme
 * tanımayı**. İkisi ayrı model çağrıları, ayrı şemalar ve ayrı hata yolları.
 *
 * Bu yol bugüne kadar canlı **hiç** koşulmadı. Issue #3'ün kendi notu:
 * *"Anahtar olmadığı için canlı model çağrısı bu PR'da hiç koşulmadı; tüm
 * doğrulama MockEngine ile yapıldı."* Yani tel biçimi testliydi, **modelin ne
 * döndürdüğü** değil.
 *
 * ## Görsel neden depoya konmuyor
 *
 * Fikstür yolu ortamdan okunur ([IMAGE_ENV]); depoda görsel tutulmaz. İki
 * nedeni var:
 *
 * 1. **Lisans.** Değerlendirmeye uygun gerçek buzdolabı fotoğrafları çoğunlukla
 *    bir lisans taşır ve depoya girdikleri anda `docs/licenses.md`'nin konusu
 *    olurlar.
 * 2. **Ölçüm dürüstlüğü.** Tek bir fotoğraf doğruluk ölçmez. Bu test bir
 *    **duman testidir**: hattın uçtan uca çalıştığını gösterir, precision/recall
 *    vermez. Onun için etiketli bir set gerekir (issue #3, #11).
 *
 * ```
 * RECOGNITION_TEST_IMAGE=C:\...\fridge.jpg LLM_API_KEY=... \
 *   gradlew.bat :backend:test --tests "*LiveRecognitionEvalTest" --rerun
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
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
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

        /** `AndroidImageEncoder.MAX_DIMENSION_PX` ile aynı olmalı. */
        const val MAX_DIMENSION_PX = 1280
    }
}
