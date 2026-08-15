package com.fridgewizard.backend.recognition

import com.fridgewizard.backend.contract.IngredientCandidate
import com.fridgewizard.backend.contract.RecognizeResponse
import com.fridgewizard.backend.validation.ContentGuard
import com.fridgewizard.backend.validation.TurkishUnitNormalizer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant

/**
 * Model yanıtını sözleşmeye çevirir ve **güvenmez** (issue #3, issue #10).
 *
 * Structured Outputs alan adlarını garanti eder, değerlerin anlamlı olduğunu
 * değil. Gerçekte görülen kusurlar burada karşılanıyor:
 *
 * | Kusur | Davranış |
 * |---|---|
 * | Güven skoru aralık dışı (`7.4`, `-1`) | 0..1 aralığına kırpılır |
 * | Aynı malzeme iki kez | En yüksek skorlu tekil kayıt kalır |
 * | Boş / aşırı uzun ad | Aday düşer |
 * | Gıda dışı, zararlı madde adı (çamaşır suyu) | Aday düşer |
 * | Talimat kalıbı içeren ad (prompt injection yankısı) | Aday düşer |
 * | Tanınmayan birim | Birim düşer, miktar korunur |
 * | Negatif/absürt miktar | Miktar düşer |
 *
 * **Ham model metni hiçbir zaman doğrudan yanıta girmez**; ad önce
 * [ContentGuard.sanitizeEcho] ile nötrleştirilir. Görsel, kullanıcı metni gibi
 * kontrol edilemeyen bir girdidir: buzdolabı kapağına yapıştırılmış bir not
 * modele talimat gibi okunabilir.
 */
object RecognitionResponseValidator {

    private val json = Json { ignoreUnknownKeys = true }

    sealed interface Result {
        data class Success(val response: RecognizeResponse) : Result
        data class Failure(val reason: String) : Result
    }

    @Serializable
    private data class RawRecognition(
        val outcome: String? = null,
        val candidates: List<RawCandidate>? = null,
    )

    @Serializable
    private data class RawCandidate(
        val name: String? = null,
        val confidence: Double? = null,
        @SerialName("estimatedQuantity")
        val estimatedQuantity: Double? = null,
        @SerialName("estimatedUnit")
        val estimatedUnit: String? = null,
    )

    fun validateAndMap(
        rawJson: String,
        language: String,
        clock: () -> Instant = Instant::now,
    ): Result {
        val parsed = try {
            json.decodeFromString<RawRecognition>(rawJson)
        } catch (cause: Exception) {
            return Result.Failure("Yanıt JSON olarak çözümlenemedi: ${cause.message}")
        }

        val rawCandidates = parsed.candidates.orEmpty()
        if (rawCandidates.size > MAX_CANDIDATES) {
            // Şişirilmiş liste model kusurudur; ilk N tanesi alınır, istek
            // düşürülmez — kullanıcının fotoğrafı gerçekten kalabalık olabilir.
            return Result.Success(
                build(rawCandidates.take(MAX_CANDIDATES), parsed.outcome, language, clock),
            )
        }

        return Result.Success(build(rawCandidates, parsed.outcome, language, clock))
    }

    private fun build(
        rawCandidates: List<RawCandidate>,
        rawOutcome: String?,
        language: String,
        clock: () -> Instant,
    ): RecognizeResponse {
        val candidates = rawCandidates
            .mapNotNull { it.toCandidate(language) }
            .deduplicateByIngredient()
            .sortedByDescending { it.confidence }

        // Modelin "ok" demesi aday ürettiği anlamına gelmiyor; iki sinyal
        // çeliştiğinde **gerçekte ne olduğu** kazanır.
        val outcome = when {
            candidates.isNotEmpty() -> RecognitionOutcome.OK
            else -> RecognitionOutcome.fromWire(rawOutcome).takeIf { it != RecognitionOutcome.OK }
                ?: RecognitionOutcome.UNCLEAR
        }

        return RecognizeResponse(
            candidates = candidates,
            imageRetention = IMAGE_RETENTION,
            schemaVersion = RecognitionSchema.SCHEMA_VERSION,
            generatedAt = clock().toString(),
            outcome = outcome.wireValue,
        )
    }

    private fun RawCandidate.toCandidate(language: String): IngredientCandidate? {
        val rawName = name?.let(ContentGuard::sanitizeEcho)?.trim().orEmpty()
        if (rawName.isEmpty()) return null

        // Görselden gelen ad da kontrol edilemeyen bir girdidir: buzdolabına
        // yapıştırılmış bir not ya da paket üzerindeki metin modele talimat
        // gibi okunabilir (issue #10).
        if (ContentGuard.isSuspicious(rawName) || ContentGuard.isBlocked(rawName)) return null

        val normalized = IngredientNormalizer.normalize(rawName, language) ?: return null
        val score = (confidence ?: 0.0).coerceIn(0.0, 1.0)

        return IngredientCandidate(
            ingredientId = normalized.id,
            displayName = normalized.displayName,
            rawName = normalized.rawName,
            category = normalized.category.wireValue,
            confidence = score,
            lowConfidence = score < LOW_CONFIDENCE_THRESHOLD,
            estimatedQuantity = estimatedQuantity?.takeIf { it > 0 && it <= MAX_QUANTITY },
            estimatedUnit = estimatedUnit?.let(TurkishUnitNormalizer::normalize),
            source = SOURCE_IMAGE,
            // Tanıma hiçbir zaman doğrulanmış sayılmaz; onay kullanıcınındır.
            userVerified = false,
        )
    }

    /** Aynı kanonik malzemeyi bir kez, en yüksek skoruyla tutar. */
    private fun List<IngredientCandidate>.deduplicateByIngredient(): List<IngredientCandidate> =
        groupBy { it.ingredientId }
            .map { (_, duplicates) -> duplicates.maxBy { it.confidence } }

    /**
     * Düşük güven eşiği. İstemcinin kuralıyla **aynı** olmak zorunda
     * (ROADMAP §9.3.4): eşikler ayrışırsa sunucunun "düşük güvenli" dediğini
     * istemci kesin sonuç gibi seçili getirir.
     *
     * Değer bugün 0,6 ve **gerçek skor dağılımıyla henüz doğrulanmadı** —
     * issue #3'ün açık kalan maddesi; doğrulama gerçek anahtar ve etiketli
     * görsel seti gerektiriyor.
     */
    const val LOW_CONFIDENCE_THRESHOLD = 0.6

    /** Yanıtta taşınan saklama beyanı; görsel sunucuda tutulmaz. */
    const val IMAGE_RETENTION = "not-stored"

    private const val SOURCE_IMAGE = "image"

    /** Tek fotoğraftan makul aday sayısı üst sınırı. */
    private const val MAX_CANDIDATES = 40

    /** Absürt miktar model kusurudur; miktar düşer, aday kalır. */
    private const val MAX_QUANTITY = 10_000.0
}
