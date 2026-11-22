package com.fridgewizard.backend.validation

import com.fridgewizard.backend.contract.ApiException
import com.fridgewizard.backend.contract.ReportRequest
import com.fridgewizard.shared.contract.ReportReason
import com.fridgewizard.shared.contract.ReportRequestLimits
import com.fridgewizard.shared.contract.ValidationCode
import io.ktor.http.HttpStatusCode

/** Doğrulanmış, anonimleştirilmiş içerik bildirimi — kullanıcı kimliği taşımaz. */
data class ValidatedContentReport(
    val reason: ReportReason,
    val comment: String?,
    val promptVersion: String,
    val schemaVersion: String,
    val language: String,
    val recipe: ValidatedReportedRecipe,
)

data class ValidatedReportedRecipe(
    val title: String,
    val description: String,
    val ingredients: List<ValidatedReportedIngredient>,
    val steps: List<String>,
    val allergenWarnings: List<String>,
)

data class ValidatedReportedIngredient(
    val name: String,
    val quantity: Double?,
    val unit: String?,
)

/**
 * `POST /api/v1/reports` gövdesini `:shared` sınırlarına
 * ([ReportRequestLimits]) göre doğrular (issue #235, ADR-0025).
 *
 * `comment` alanı isteğe bağlıdır: kontrol karakterlerinden temizlenir,
 * kırpılır ve [ReportRequestLimits.MAX_COMMENT_LENGTH] (500) karakterle
 * sınırlandırılır. Diğer alanlardaki eksiklikler ve boyut aşımı 400 ile
 * reddedilir.
 */
object ReportRequestValidator {

    private val supportedLanguages = setOf("tr", "en")

    fun validate(body: ReportRequest): ValidatedContentReport {
        val reason = ReportReason.fromWire(body.reason)
            ?: fail(
                ValidationCode.INVALID_REPORT_REASON,
                "reason must be one of ${ReportReason.entries.joinToString { it.name }}.",
            )

        val language = body.language?.trim()
        if (language == null || language !in supportedLanguages) {
            fail(ValidationCode.UNSUPPORTED_LANGUAGE, "language must be 'tr' or 'en'.")
        }

        val promptVersion = validateRequiredText(
            raw = body.promptVersion,
            maxLength = ReportRequestLimits.MAX_VERSION_LENGTH,
            field = "promptVersion",
        )
        val schemaVersion = validateRequiredText(
            raw = body.schemaVersion,
            maxLength = ReportRequestLimits.MAX_VERSION_LENGTH,
            field = "schemaVersion",
        )

        val comment = body.comment
            ?.let(::stripControlChars)
            ?.trim()
            ?.take(ReportRequestLimits.MAX_COMMENT_LENGTH)
            ?.trimEnd()
            ?.ifBlank { null }

        val rawRecipe = body.recipe
            ?: fail(ValidationCode.INVALID_REPORT_PAYLOAD, "recipe is required.")

        val title = validateRequiredText(
            raw = rawRecipe.title,
            maxLength = ReportRequestLimits.MAX_RECIPE_TITLE_LENGTH,
            field = "recipe.title",
        )

        val description = rawRecipe.description
            ?.let(::stripControlChars)
            ?.trim()
            .orEmpty()
        if (description.length > ReportRequestLimits.MAX_RECIPE_DESCRIPTION_LENGTH) {
            fail(
                ValidationCode.INVALID_REPORT_PAYLOAD,
                "recipe.description must be at most ${ReportRequestLimits.MAX_RECIPE_DESCRIPTION_LENGTH} characters.",
            )
        }

        val rawIngredients = rawRecipe.ingredients.orEmpty()
        if (rawIngredients.size > ReportRequestLimits.MAX_RECIPE_INGREDIENTS) {
            fail(
                ValidationCode.INVALID_REPORT_PAYLOAD,
                "recipe.ingredients must contain at most ${ReportRequestLimits.MAX_RECIPE_INGREDIENTS} items.",
            )
        }
        val ingredients = rawIngredients.map { item ->
            val name = validateRequiredText(
                raw = item.name,
                maxLength = ReportRequestLimits.MAX_RECIPE_INGREDIENT_NAME_LENGTH,
                field = "recipe.ingredients[].name",
            )
            val quantity = item.quantity
            if (quantity != null && (!quantity.isFinite() || quantity < 0.0)) {
                fail(
                    ValidationCode.INVALID_REPORT_PAYLOAD,
                    "recipe.ingredients[].quantity must be a non-negative finite number.",
                )
            }
            val unit = item.unit?.let(::stripControlChars)?.trim()?.ifBlank { null }
            if (unit != null && unit.length > ReportRequestLimits.MAX_RECIPE_UNIT_LENGTH) {
                fail(
                    ValidationCode.INVALID_REPORT_PAYLOAD,
                    "recipe.ingredients[].unit must be at most ${ReportRequestLimits.MAX_RECIPE_UNIT_LENGTH} characters.",
                )
            }
            ValidatedReportedIngredient(name = name, quantity = quantity, unit = unit)
        }

        val rawSteps = rawRecipe.steps.orEmpty()
        if (rawSteps.size > ReportRequestLimits.MAX_RECIPE_STEPS) {
            fail(
                ValidationCode.INVALID_REPORT_PAYLOAD,
                "recipe.steps must contain at most ${ReportRequestLimits.MAX_RECIPE_STEPS} items.",
            )
        }
        val steps = rawSteps.map { step ->
            validateRequiredText(
                raw = step,
                maxLength = ReportRequestLimits.MAX_RECIPE_STEP_LENGTH,
                field = "recipe.steps[]",
            )
        }

        val rawWarnings = rawRecipe.allergenWarnings.orEmpty()
        if (rawWarnings.size > ReportRequestLimits.MAX_ALLERGEN_WARNINGS) {
            fail(
                ValidationCode.INVALID_REPORT_PAYLOAD,
                "recipe.allergenWarnings must contain at most ${ReportRequestLimits.MAX_ALLERGEN_WARNINGS} items.",
            )
        }
        val allergenWarnings = rawWarnings.map { warning ->
            validateRequiredText(
                raw = warning,
                maxLength = ReportRequestLimits.MAX_ALLERGEN_WARNING_LENGTH,
                field = "recipe.allergenWarnings[]",
            )
        }

        return ValidatedContentReport(
            reason = reason,
            comment = comment,
            promptVersion = promptVersion,
            schemaVersion = schemaVersion,
            language = language,
            recipe = ValidatedReportedRecipe(
                title = title,
                description = description,
                ingredients = ingredients,
                steps = steps,
                allergenWarnings = allergenWarnings,
            ),
        )
    }

    private fun validateRequiredText(raw: String?, maxLength: Int, field: String): String {
        val cleaned = raw?.let(::stripControlChars)?.trim()
        if (cleaned.isNullOrEmpty() || cleaned.length > maxLength) {
            fail(
                ValidationCode.INVALID_REPORT_PAYLOAD,
                "$field must be 1-$maxLength characters.",
            )
        }
        return cleaned
    }

    /** Yeni satır ve sekme dışındaki ASCII kontrol karakterlerini temizler. */
    private fun stripControlChars(value: String): String =
        value.filter { ch -> ch == '\n' || ch == '\t' || (ch.code >= 0x20 && ch.code != 0x7F) }

    private fun fail(code: ValidationCode, message: String): Nothing =
        throw ApiException(code.name, HttpStatusCode.BadRequest, message)
}
