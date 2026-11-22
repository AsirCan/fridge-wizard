package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.data.remote.dto.ReportRequestDto
import com.fridgewizard.app.data.remote.dto.ReportedRecipeDto
import com.fridgewizard.app.data.remote.dto.ReportedRecipeIngredientDto
import com.fridgewizard.app.data.remote.toAppError
import com.fridgewizard.app.domain.repository.RecipeReportRepository
import com.fridgewizard.shared.contract.ReportReason
import com.fridgewizard.shared.contract.ReportRequestLimits
import com.fridgewizard.shared.contract.ValidationCode
import java.io.IOException
import kotlinx.serialization.SerializationException

/**
 * AI içerik bildirimi uç noktasının (`POST /api/v1/reports`) uzak istemcisi
 * (issue #235, ADR-0025).
 *
 * Gönderilen gövde yalnızca ADR-0025 Karar 2'de izin verilen alanları taşır:
 * `reason`, isteğe bağlı `comment`, `promptVersion`, `schemaVersion`, `language`
 * ve bildirilen tarif metni (`title`, `description`, tarifin kendi `ingredients`
 * listesi, `steps`, `allergenWarnings`). Kullanıcının buzdolabı malzemeleri,
 * alerjen profili, diyet/mutfak tercihleri, kişisel ad/notu ve kimliği hiç
 * eklenmez.
 *
 * Eski yerel kayıtlarda veya mock yanıtlarda `promptVersion` / `schemaVersion`
 * bulunmadığında sunucu doğrulayıcısının (`1..64` karakter zorunluluğu) kabul
 * ettiği [UNKNOWN_VERSION] yer tutucusu gönderilir.
 */
class RemoteRecipeReportRepository(
    private val api: RecipeApiService,
    private val errorMapper: ApiErrorMapper,
) : RecipeReportRepository {

    override suspend fun report(
        recipe: Recipe,
        reason: ReportReason,
        comment: String?,
    ): AppResult<String> {
        val title = sanitizeText(recipe.title, ReportRequestLimits.MAX_RECIPE_TITLE_LENGTH)
        if (title.isEmpty()) {
            return AppResult.failure(AppError.Validation(ValidationCode.INVALID_REPORT_PAYLOAD))
        }

        val normalizedComment = comment
            ?.let { sanitizeText(it, ReportRequestLimits.MAX_COMMENT_LENGTH) }
            ?.ifBlank { null }

        val promptVersion = recipe.promptVersion
            ?.let { sanitizeText(it, ReportRequestLimits.MAX_VERSION_LENGTH) }
            ?.ifBlank { null }
            ?: UNKNOWN_VERSION

        val schemaVersion = recipe.schemaVersion
            ?.let { sanitizeText(it, ReportRequestLimits.MAX_VERSION_LENGTH) }
            ?.ifBlank { null }
            ?: UNKNOWN_VERSION

        // Tarifin kendi malzeme listesi (kullanıcının buzdolabı girdisi değil).
        val reportedIngredients = (recipe.usedIngredients + recipe.missingIngredients)
            .asSequence()
            .mapNotNull { item ->
                val name = sanitizeText(item.name, ReportRequestLimits.MAX_RECIPE_INGREDIENT_NAME_LENGTH)
                if (name.isEmpty()) return@mapNotNull null
                val quantity = item.quantity?.takeIf { it.isFinite() && it >= 0.0 }
                val unit = item.unit?.canonical
                    ?.let { sanitizeText(it, ReportRequestLimits.MAX_RECIPE_UNIT_LENGTH) }
                    ?.ifBlank { null }
                ReportedRecipeIngredientDto(
                    name = name,
                    quantity = quantity,
                    unit = unit,
                )
            }
            .take(ReportRequestLimits.MAX_RECIPE_INGREDIENTS)
            .toList()

        val reportedSteps = recipe.steps
            .sortedBy { it.order }
            .asSequence()
            .mapNotNull { step ->
                sanitizeText(step.text, ReportRequestLimits.MAX_RECIPE_STEP_LENGTH).ifBlank { null }
            }
            .take(ReportRequestLimits.MAX_RECIPE_STEPS)
            .toList()

        val reportedWarnings = recipe.allergenWarnings
            .asSequence()
            .mapNotNull { warning ->
                sanitizeText(warning, ReportRequestLimits.MAX_ALLERGEN_WARNING_LENGTH).ifBlank { null }
            }
            .take(ReportRequestLimits.MAX_ALLERGEN_WARNINGS)
            .toList()

        val request = ReportRequestDto(
            reason = reason.name,
            comment = normalizedComment,
            promptVersion = promptVersion,
            schemaVersion = schemaVersion,
            language = recipe.language.code,
            recipe = ReportedRecipeDto(
                title = title,
                description = sanitizeText(
                    recipe.description,
                    ReportRequestLimits.MAX_RECIPE_DESCRIPTION_LENGTH,
                ),
                ingredients = reportedIngredients,
                steps = reportedSteps,
                allergenWarnings = reportedWarnings,
            ),
        )

        val response = try {
            api.submitContentReport(request)
        } catch (e: IOException) {
            return AppResult.failure(e.toAppError())
        } catch (e: SerializationException) {
            return AppResult.failure(AppError.InvalidResponse)
        }

        if (!response.isSuccessful) {
            return AppResult.failure(errorMapper.map(response))
        }

        val body = response.body() ?: return AppResult.failure(AppError.InvalidResponse)
        if (body.reportId.isBlank()) {
            return AppResult.failure(AppError.InvalidResponse)
        }
        return AppResult.success(body.reportId)
    }

    /** Sunucuyla aynı kontrol karakteri temizliğini uygular, kırpar ve sınıra indirger. */
    private fun sanitizeText(raw: String, maxLength: Int): String =
        ReportRequestLimits.stripControlChars(raw)
            .trim()
            .take(maxLength)
            .trimEnd()

    companion object {
        /**
         * Eski yerel kayıtlarda veya sürüm alanı dönmeyen mock yanıtlarda
         * kullanılan sürüm yer tutucusu (`ReportRequestValidator` 1..64
         * karakterlik boş olmayan metin şartı koşar).
         */
        const val UNKNOWN_VERSION = "unknown"
    }
}
