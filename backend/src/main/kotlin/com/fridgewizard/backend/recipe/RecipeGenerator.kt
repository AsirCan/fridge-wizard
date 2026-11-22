package com.fridgewizard.backend.recipe

import com.fridgewizard.backend.contract.AiMetadata
import com.fridgewizard.backend.contract.RecipeResponse
import com.fridgewizard.backend.contract.RecipeStep
import com.fridgewizard.backend.contract.UsedIngredient
import com.fridgewizard.backend.validation.ContentGuard
import com.fridgewizard.backend.validation.ValidatedRecipeRequest
import com.fridgewizard.shared.allergen.AllergenMatcher
import java.time.Instant

/**
 * Tarif üretim sağlayıcısı.
 *
 * **Kapsam sınırı:** gerçek Gemini entegrasyonu bu issue'nun (#1) değil, issue
 * #2'nin işidir — sürümlenmiş prompt, JSON Schema doğrulaması ve kontrollü
 * repair/retry orada gelir. Bu arayüz o entegrasyonun takılacağı yeri şimdiden
 * sabitler; BFF'in kimlik doğrulama, kota ve sözleşme sorumlulukları
 * sağlayıcıdan bağımsız olarak test edilebilir kalır.
 */
fun interface RecipeGenerator {
    suspend fun generate(request: ValidatedRecipeRequest): RecipeResponse
}

/**
 * Deterministik üretici: model çağırmaz, QA mock fikstürüyle aynı gövdeyi
 * kurar. Amaç kontratın (zorunlu güvenlik alanları, echo nötrleştirme, birim
 * normalizasyonu) gerçek modelden bağımsız olarak doğrulanabilmesidir.
 */
class DeterministicRecipeGenerator(
    private val clock: () -> Instant = Instant::now,
) : RecipeGenerator {

    override suspend fun generate(request: ValidatedRecipeRequest): RecipeResponse {
        val texts = RecipeTexts.forLanguage(request.language)
        // Yanıta gömülen tüm kullanıcı metni nötrleştirilir (issue #10).
        val mainName = ContentGuard.sanitizeEcho(request.ingredients.first().name)
        val allergens = request.allergens.map(ContentGuard::sanitizeEcho)
        val prep = 10
        val cook = 15

        val title = texts.title(mainName)
        val description = texts.description(mainName)
        val usedIngredients = request.ingredients.mapIndexed { index, ingredient ->
            UsedIngredient(
                id = "ing-$index",
                name = ContentGuard.sanitizeEcho(ingredient.name),
                quantity = ingredient.quantity,
                // Yanıt her zaman kanonik birimi taşır.
                unit = ingredient.unit?.canonical,
            )
        }
        // Kullanıcının zaten verdiği bir malzeme "eksik" diye geri
        // söylenmez (issue #11 altın seti bunu yakaladı): aynı şeyin hem
        // elinde olduğunu hem eksik olduğunu okumak, alışveriş listesine
        // sahte bir kalem eklerdi.
        val missingIngredients = texts.missing.filterNot { missing ->
            request.ingredients.any { it.name.equalsIgnoringCaseAndAccents(missing.name) }
        }
        val steps = texts.steps(mainName).mapIndexed { index, text ->
            RecipeStep(order = index + 1, text = text)
        }
        // Deterministik alerjen taraması (issue #233, ADR-0024): canlı LLM yoluyla
        // aynı `:shared` AllergenMatcher kullanılır; eşleşmeyen alerjenler için
        // "filtrelendi" satırı üretilmez.
        val allergenMatches = AllergenMatcher.findMatches(
            allergens = allergens,
            title = title,
            description = description,
            ingredients = (usedIngredients + missingIngredients).map { it.name },
            steps = steps.map { it.text },
        )
        val allergenWarnings = AllergenMatcher.mergeWarnings(
            existingWarnings = emptyList(),
            matches = allergenMatches,
            language = request.language,
        )

        return RecipeResponse(
            id = "rcp-" + mainName.lowercase().encodeToByteArray()
                .joinToString("") { "%02x".format(it) }.take(12),
            title = title,
            description = description,
            language = request.language,
            servings = request.servings,
            prepTimeMinutes = prep,
            cookTimeMinutes = cook,
            totalTimeMinutes = prep + cook,
            usedIngredients = usedIngredients,
            missingIngredients = missingIngredients,
            steps = steps,
            difficulty = "easy",
            cuisine = request.cuisine?.let(ContentGuard::sanitizeEcho) ?: texts.defaultCuisine,
            dietTags = request.dietTags,
            allergenWarnings = allergenWarnings,
            safetyNotes = texts.safetyNotes,
            disclaimer = texts.disclaimer,
            ai = AiMetadata(
                provider = PROVIDER,
                promptVersion = PROMPT_VERSION,
                schemaVersion = SCHEMA_VERSION,
                generatedAt = clock().toString(),
            ),
        )
    }

    companion object {
        const val PROVIDER = "deterministic"
        const val PROMPT_VERSION = "deterministic-1"
        const val SCHEMA_VERSION = "recipe-v1"
    }
}

/**
 * Malzeme adlarını karşılaştırır: büyük/küçük ve Türkçe aksan farkı aynı
 * malzemeyi iki ayrı şey göstermesin ("Zeytinyağı" ↔ "zeytinyagi").
 */
private fun String.equalsIgnoringCaseAndAccents(other: String): Boolean =
    foldForCompare() == other.foldForCompare()

private fun String.foldForCompare(): String = trim().lowercase()
    .replace('ı', 'i')
    .replace('ş', 's')
    .replace('ğ', 'g')
    .replace('ü', 'u')
    .replace('ö', 'o')
    .replace('ç', 'c')
