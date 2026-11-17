package com.fridgewizard.backend.validation

import com.fridgewizard.backend.contract.AiMetadata
import com.fridgewizard.backend.contract.RecipeResponse
import com.fridgewizard.backend.contract.RecipeStep
import com.fridgewizard.backend.contract.UsedIngredient
import com.fridgewizard.backend.llm.LlmRecipeSchema
import com.fridgewizard.backend.llm.RawLlmRecipeDto
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID

/**
 * LLM'den gelen ham JSON yanıtını doğrulama ve etki alanına ([RecipeResponse]) dönüştürme zinciri.
 */
object LlmResponseValidator {

    private val jsonDecoder = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    sealed interface ValidationResult {
        data class Success(val response: RecipeResponse) : ValidationResult
        data class Failure(val reason: String) : ValidationResult
    }

    /**
     * Ham LLM JSON çıktısını doğrular ve [RecipeResponse] kontratına dönüştürür.
     *
     * Tarif kimliği başlıktan türetilmez; [idGenerator] ile her üretimde
     * benzersiz atanır. Eski yaklaşımda başlığın ilk 6 baytı kullanıldığı için
     * "Fırında Tavuk", "Fırında Makarna" ve "Fırın Sütlaç" aynı kimliği
     * (`rcp-llm-66c4b172c4b1`), "Tavuklu Pilav" ve "Tavuklu Makarna" ise
     * `rcp-llm-746176756b6c` kimliğini üretip istemci tarafında birbirini
     * sessizce eziyordu.
     */
    fun validateAndMap(
        jsonString: String,
        provider: String,
        promptVersion: String,
        clock: () -> Instant = Instant::now,
        idGenerator: () -> String = { UUID.randomUUID().toString() },
    ): ValidationResult {
        val dto = try {
            jsonDecoder.decodeFromString<RawLlmRecipeDto>(jsonString)
        } catch (e: Exception) {
            return ValidationResult.Failure("JSON çözümleme hatası: ${e.localizedMessage}")
        }

        if (dto.title.isNullOrBlank()) {
            return ValidationResult.Failure("Tarif başlığı 'title' boş olamaz.")
        }

        if (dto.steps.isNullOrEmpty()) {
            return ValidationResult.Failure("Tarif adımları 'steps' en az 1 adım içermelidir.")
        }

        val servings = dto.servings ?: 2
        if (servings <= 0) {
            return ValidationResult.Failure("Porsiyon sayısı 'servings' pozitif olmalıdır.")
        }

        val prep = (dto.prepTimeMinutes ?: 10).coerceAtLeast(1)
        val cook = (dto.cookTimeMinutes ?: 15).coerceAtLeast(0)

        val usedIngredients = dto.usedIngredients?.mapIndexed { idx, ing ->
            UsedIngredient(
                id = ing.id.ifNullOrBlank { "ing-used-$idx" },
                name = ContentGuard.sanitizeEcho(ing.name ?: "Malzeme"),
                quantity = ing.quantity?.takeIf { it > 0 },
                unit = TurkishUnitNormalizer.normalize(ing.unit),
            )
        } ?: emptyList()

        if (usedIngredients.isEmpty()) {
            return ValidationResult.Failure("Kullanılan malzemeler 'usedIngredients' boş olamaz.")
        }

        val missingIngredients = dto.missingIngredients?.mapIndexed { idx, ing ->
            UsedIngredient(
                id = ing.id.ifNullOrBlank { "ing-missing-$idx" },
                name = ContentGuard.sanitizeEcho(ing.name ?: "Eksik Malzeme"),
                quantity = ing.quantity?.takeIf { it > 0 },
                unit = TurkishUnitNormalizer.normalize(ing.unit),
            )
        } ?: emptyList()

        val steps = dto.steps.mapIndexed { idx, step ->
            RecipeStep(
                order = step.order ?: (idx + 1),
                text = ContentGuard.sanitizeEcho(step.text ?: ""),
            )
        }.filter { it.text.isNotBlank() }

        if (steps.isEmpty()) {
            return ValidationResult.Failure("Geçerli tarif adımı bulunamadı.")
        }

        // Başlıktan türetilen kimlikler ilk 6 baytta çakıştığı için ("Fırında Tavuk" /
        // "Fırında Makarna" → rcp-llm-66c4b172c4b1) her üretimde benzersiz kimlik üretilir.
        val recipeId = "rcp-llm-" + idGenerator()

        val response = RecipeResponse(
            id = recipeId,
            title = ContentGuard.sanitizeEcho(dto.title),
            description = ContentGuard.sanitizeEcho(dto.description ?: ""),
            language = dto.language ?: "tr",
            servings = servings,
            prepTimeMinutes = prep,
            cookTimeMinutes = cook,
            totalTimeMinutes = prep + cook,
            usedIngredients = usedIngredients,
            missingIngredients = missingIngredients,
            steps = steps,
            difficulty = dto.difficulty ?: "easy",
            cuisine = dto.cuisine?.let(ContentGuard::sanitizeEcho) ?: "Türk mutfağı",
            dietTags = dto.dietTags ?: emptyList(),
            allergenWarnings = dto.allergenWarnings?.map(ContentGuard::sanitizeEcho) ?: emptyList(),
            safetyNotes = dto.safetyNotes?.map(ContentGuard::sanitizeEcho) ?: emptyList(),
            disclaimer = dto.disclaimer ?: "Bu uygulama tıbbi veya diyetetik tavsiye vermez.",
            ai = AiMetadata(
                provider = provider,
                promptVersion = promptVersion,
                schemaVersion = LlmRecipeSchema.SCHEMA_VERSION,
                generatedAt = clock().toString(),
            ),
        )

        return ValidationResult.Success(response)
    }

    private fun String?.ifNullOrBlank(defaultSupplier: () -> String): String {
        return if (this.isNullOrBlank()) defaultSupplier() else this
    }
}
