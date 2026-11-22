package com.fridgewizard.backend.validation

import com.fridgewizard.backend.contract.AiMetadata
import com.fridgewizard.backend.contract.RecipeResponse
import com.fridgewizard.backend.contract.RecipeStep
import com.fridgewizard.backend.contract.UsedIngredient
import com.fridgewizard.backend.llm.LlmRecipeSchema
import com.fridgewizard.backend.llm.RawLlmRecipeDto
import com.fridgewizard.backend.recipe.RecipeTexts
import com.fridgewizard.shared.allergen.AllergenMatcher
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
        requestLanguage: String? = null,
        requestedAllergens: List<String> = emptyList(),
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

        // İstek dili esastır; modelin tutarsız ya da bölge etiketli ("en-US")
        // dil alanı istemcide karışık dil veya şema hatası üretmesin diye yalnız
        // desteklenen kanonik kodlar (`tr` / `en`) kabul edilir.
        val resolvedLanguage = normalizeSupportedLanguage(requestLanguage)
            ?: normalizeSupportedLanguage(dto.language)
            ?: "tr"
        val texts = RecipeTexts.forLanguage(resolvedLanguage)

        val usedIngredients = dto.usedIngredients?.mapIndexed { idx, ing ->
            UsedIngredient(
                id = ing.id.ifNullOrBlank { "ing-used-$idx" },
                name = ContentGuard.sanitizeEcho(
                    ing.name?.takeIf { it.isNotBlank() } ?: texts.defaultIngredientName,
                ),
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
                name = ContentGuard.sanitizeEcho(
                    ing.name?.takeIf { it.isNotBlank() } ?: texts.defaultMissingIngredientName,
                ),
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
        val sanitizedTitle = ContentGuard.sanitizeEcho(dto.title)
        val sanitizedDescription = ContentGuard.sanitizeEcho(dto.description ?: "")
        val modelAllergenWarnings = dto.allergenWarnings
            ?.map(ContentGuard::sanitizeEcho)
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        // Deterministik alerjen taraması (issue #233, ADR-0024): model uyarı listesini
        // boş döndürse bile tarif metnindeki eşleşmeler için uyarı enjekte edilir.
        val allergenMatches = AllergenMatcher.findMatches(
            allergens = requestedAllergens,
            title = sanitizedTitle,
            description = sanitizedDescription,
            ingredients = (usedIngredients + missingIngredients).map { it.name },
            steps = steps.map { it.text },
        )
        val allergenWarnings = AllergenMatcher.mergeWarnings(
            existingWarnings = modelAllergenWarnings,
            matches = allergenMatches,
            language = resolvedLanguage,
        )

        val response = RecipeResponse(
            id = recipeId,
            title = sanitizedTitle,
            description = sanitizedDescription,
            language = resolvedLanguage,
            servings = servings,
            prepTimeMinutes = prep,
            cookTimeMinutes = cook,
            totalTimeMinutes = prep + cook,
            usedIngredients = usedIngredients,
            missingIngredients = missingIngredients,
            steps = steps,
            difficulty = dto.difficulty?.takeIf { it.isNotBlank() } ?: "easy",
            cuisine = dto.cuisine?.takeIf { it.isNotBlank() }?.let(ContentGuard::sanitizeEcho)
                ?: texts.defaultCuisine,
            dietTags = dto.dietTags ?: emptyList(),
            allergenWarnings = allergenWarnings,
            safetyNotes = dto.safetyNotes?.map(ContentGuard::sanitizeEcho) ?: emptyList(),
            disclaimer = dto.disclaimer?.takeIf { it.isNotBlank() }?.let(ContentGuard::sanitizeEcho)
                ?: texts.disclaimer,
            ai = AiMetadata(
                provider = provider,
                promptVersion = promptVersion,
                schemaVersion = LlmRecipeSchema.SCHEMA_VERSION,
                generatedAt = clock().toString(),
            ),
        )

        return ValidationResult.Success(response)
    }

    private val SUPPORTED_LANGUAGES = setOf("tr", "en")

    private fun normalizeSupportedLanguage(raw: String?): String? {
        val tag = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        val primary = tag.substringBefore('-').substringBefore('_')
        return primary.takeIf { it in SUPPORTED_LANGUAGES }
    }

    private fun String?.ifNullOrBlank(defaultSupplier: () -> String): String {
        return if (this.isNullOrBlank()) defaultSupplier() else this
    }
}
