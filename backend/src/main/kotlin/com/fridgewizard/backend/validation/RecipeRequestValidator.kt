package com.fridgewizard.backend.validation

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import com.fridgewizard.backend.contract.GenerateRecipeRequest
import com.fridgewizard.shared.contract.RecipeRequestLimits
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.shared.measurement.MeasurementUnit
import io.ktor.http.HttpStatusCode

/** Doğrulanmış, normalize edilmiş istek — rota katmanı yalnız bunu görür. */
data class ValidatedRecipeRequest(
    val ingredients: List<ValidatedIngredient>,
    val language: String,
    val servings: Int,
    val maxTimeMinutes: Int?,
    val allergens: List<String>,
    val dietTags: List<String>,
    val cuisine: String?,
)

data class ValidatedIngredient(
    val name: String,
    val quantity: Double?,
    /** Kanonik birim; ham girdi TR/EN serbest metin olabilir. */
    val unit: MeasurementUnit?,
)

/**
 * Tarif isteği doğrulaması. Sınırlar ve hata kodları `:shared` sözleşmesinden
 * gelir (ADR-0006 Karar 3) — istemci aynı sınırları uyguladığı için sunucu ve
 * istemci **aynı cevabı** verir.
 *
 * Sıra QA mock fikstürüyle birebir aynıdır; hata kodu önceliği kontratın
 * parçasıdır (ör. boş liste, uzunluk kontrolünden önce gelir).
 */
object RecipeRequestValidator {

    private val supportedLanguages = setOf("tr", "en")

    fun validate(body: GenerateRecipeRequest): ValidatedRecipeRequest {
        val ingredients = body.ingredients
        if (ingredients.isNullOrEmpty()) {
            fail(ValidationCode.EMPTY_INGREDIENTS, "ingredients must be a non-empty array.")
        }
        if (ingredients.size > RecipeRequestLimits.MAX_INGREDIENTS) {
            fail(
                ValidationCode.TOO_MANY_INGREDIENTS,
                "A maximum of ${RecipeRequestLimits.MAX_INGREDIENTS} ingredients is allowed.",
            )
        }

        val validatedIngredients = ingredients.map { ingredient ->
            val name = ingredient.name
            if (name == null || name.isBlank() || name.length > RecipeRequestLimits.MAX_INGREDIENT_NAME_LENGTH) {
                fail(
                    ValidationCode.INVALID_INGREDIENT_NAME,
                    "Each ingredient needs a name of 1-${RecipeRequestLimits.MAX_INGREDIENT_NAME_LENGTH} characters.",
                )
            }
            // Injection guardrail'i: talimat/yapısal içerik prompt'a girmeden reddedilir.
            if (ContentGuard.isSuspicious(name)) {
                fail(
                    ValidationCode.SUSPICIOUS_INGREDIENT_NAME,
                    "Ingredient names must be plain food names; instruction-like or structural content is not accepted.",
                )
            }
            val quantity = ingredient.quantity
            if (quantity != null && (!quantity.isFinite() || quantity <= 0.0)) {
                fail(ValidationCode.NEGATIVE_QUANTITY, "Ingredient quantity must be a positive number.")
            }
            val unit = ingredient.unit?.let { raw ->
                MeasurementUnit.fromRaw(raw)
                    ?: fail(ValidationCode.UNKNOWN_UNIT, "Unknown unit '$raw'.")
            }
            ValidatedIngredient(name = name, quantity = quantity, unit = unit)
        }

        val language = body.language
        // Not: `!in` kontrolü null-daraltma yapmaz; null denetimi ayrıca gerekir.
        if (language == null || language !in supportedLanguages) {
            fail(ValidationCode.UNSUPPORTED_LANGUAGE, "language must be 'tr' or 'en'.")
        }

        val servings = body.servings
        if (servings == null || servings !in RecipeRequestLimits.SERVINGS_RANGE) {
            fail(
                ValidationCode.INVALID_SERVINGS,
                "servings must be an integer between ${RecipeRequestLimits.SERVINGS_RANGE.first} " +
                    "and ${RecipeRequestLimits.SERVINGS_RANGE.last}.",
            )
        }

        val maxTime = body.maxTimeMinutes
        if (maxTime != null && maxTime !in RecipeRequestLimits.MAX_TIME_RANGE) {
            fail(
                ValidationCode.INVALID_MAX_TIME,
                "maxTimeMinutes must be an integer between ${RecipeRequestLimits.MAX_TIME_RANGE.first} " +
                    "and ${RecipeRequestLimits.MAX_TIME_RANGE.last}.",
            )
        }

        val allergens = body.allergens.orEmpty()
        if (allergens.size > RecipeRequestLimits.MAX_ALLERGENS) {
            fail(
                ValidationCode.TOO_MANY_ALLERGENS,
                "A maximum of ${RecipeRequestLimits.MAX_ALLERGENS} allergens is allowed.",
            )
        }
        allergens.forEach { validatePreference(it, ValidationCode.INVALID_ALLERGEN, "allergen") }
        val dietTags = body.dietTags.orEmpty()
        dietTags.forEach { validatePreference(it, ValidationCode.INVALID_DIET_TAG, "diet tag") }

        val rawCuisine = body.cuisine
        if (rawCuisine != null) {
            validatePreference(rawCuisine, ValidationCode.INVALID_CUISINE, "cuisine")
        }

        return ValidatedRecipeRequest(
            ingredients = validatedIngredients,
            language = language,
            servings = servings,
            maxTimeMinutes = maxTime,
            allergens = allergens,
            dietTags = dietTags,
            cuisine = rawCuisine,
        )
    }

    /**
     * Alerjen / diyet etiketi / mutfak alanları aynı kurallara tabidir: uzunluk
     * sınırı ve injection denetimi. Bu metinler yanıta geri yansıdığı için
     * guardrail burada da zorunludur.
     */
    private fun validatePreference(value: String, code: ValidationCode, label: String) {
        if (value.isBlank() || value.length > RecipeRequestLimits.MAX_PREFERENCE_LENGTH) {
            fail(code, "Each $label must be 1-${RecipeRequestLimits.MAX_PREFERENCE_LENGTH} characters.")
        }
        if (ContentGuard.isSuspicious(value)) {
            fail(code, "The $label field must contain a plain name.")
        }
    }

    /**
     * Gıda dışı/zararlı içerik denetimi: tüm serbest metin alanları taranır.
     * Doğrulamadan **sonra** çağrılır; mock ile aynı sıra (400'ler 422'den önce).
     */
    fun assertContentAllowed(request: ValidatedRecipeRequest) {
        val texts = request.ingredients.map { it.name } +
            request.allergens +
            request.dietTags +
            listOfNotNull(request.cuisine)
        if (texts.none { ContentGuard.isBlocked(it) }) return
        val message = if (request.language == "tr") {
            "İstek gıda ile ilgili görünmüyor veya güvenlik ilkelerine takıldı; lütfen farklı malzemelerle deneyin."
        } else {
            "This request does not look food-related or was blocked by safety policy; please try different ingredients."
        }
        throw ApiException(ApiErrorCode.CONTENT_BLOCKED, message)
    }

    private fun fail(code: ValidationCode, message: String): Nothing =
        throw ApiException(code.name, HttpStatusCode.BadRequest, message)
}
