package com.fridgewizard.backend.recognition

import com.fridgewizard.backend.contract.RecognizeResponse
import java.time.Instant

/**
 * Model çağrısı yapmadan sabit aday listesi döner (issue #1'den devralındı).
 *
 * Bu sınıf issue #3'ten **önce** `Routing.kt` içinde gömülüydü ve tek tanıma
 * yolu oydu — yani ürünün ana vaadi sahteydi. Artık gerçek tanıma
 * [LlmIngredientRecognizer]'da; bu uygulama üç yerde kalıyor:
 *
 * 1. LLM anahtarı olmayan ortamlar (yerel geliştirme, CI kontrat testleri),
 * 2. QA mock fikstürüyle parite,
 * 3. Sözleşmenin (güven skoru, düşük güven işareti, saklama beyanı) model
 *    olmadan doğrulanabilmesi.
 *
 * Adaylar kataloğa **normalizasyon üzerinden** bağlanıyor: fikstür ile gerçek
 * servis aynı kanonik kimlikleri üretmezse, istemcide fikstürle çalışan bir
 * kiler eşleştirmesi üretimde sessizce bozulurdu.
 */
class DeterministicIngredientRecognizer(
    private val clock: () -> Instant = Instant::now,
) : IngredientRecognizer {

    override suspend fun recognize(request: RecognitionRequest): RecognizeResponse {
        val language = if (request.language == "tr") "tr" else "en"
        val candidates = FIXTURE
            .mapNotNull { (rawName, confidence) ->
                IngredientNormalizer.normalize(rawName, language)?.let { it to confidence }
            }
            .map { (normalized, confidence) ->
                com.fridgewizard.backend.contract.IngredientCandidate(
                    ingredientId = normalized.id,
                    displayName = normalized.displayName,
                    rawName = normalized.rawName,
                    category = normalized.category.wireValue,
                    confidence = confidence,
                    lowConfidence = confidence < RecognitionResponseValidator.LOW_CONFIDENCE_THRESHOLD,
                    source = "image",
                    userVerified = false,
                )
            }

        return RecognizeResponse(
            candidates = candidates,
            imageRetention = RecognitionResponseValidator.IMAGE_RETENTION,
            schemaVersion = RecognitionSchema.SCHEMA_VERSION,
            generatedAt = clock().toString(),
            outcome = RecognitionOutcome.OK.wireValue,
        )
    }

    private companion object {
        /**
         * Skorlar bilinçli olarak eşiğin iki yanına dağılıyor: maydanoz (0,42)
         * düşük güvenli, süt (0,71) sınırın hemen üstünde. Fikstür böylece
         * "düşük güvenli sonuç seçili gelmez" kuralını gerçekten sınıyor.
         */
        val FIXTURE = listOf(
            "domates" to 0.94,
            "yumurta" to 0.88,
            "süt" to 0.71,
            "maydanoz" to 0.42,
        )
    }
}
