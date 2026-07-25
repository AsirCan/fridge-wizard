package com.fridgewizard.app.data.remote

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.ValidationCode
import com.fridgewizard.app.data.remote.dto.ErrorResponseDto
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * HTTP hata yanıtlarını ortak [AppError] modeline eşler (ROADMAP 10.4).
 * Tarif ve tanıma repository'leri tarafından paylaşılır.
 */
class ApiErrorMapper(private val json: Json) {

    fun map(response: Response<*>): AppError = when (response.code()) {
        400 -> parseValidationError(response)
        401, 403 -> AppError.Unauthorized
        422 -> parseContentBlocked(response)
        429 -> AppError.RateLimited(response.headers()["Retry-After"]?.toIntOrNull())
        else -> AppError.Unknown()
    }

    /**
     * 422 = içerik güvenliği reddi (issue #10). Sunucu mesajı bilerek yok
     * sayılır: kullanıcı yalnız istemcinin yerelleştirilmiş metnini görür.
     */
    private fun parseContentBlocked(response: Response<*>): AppError {
        val rawBody = response.errorBody()?.string() ?: return AppError.InvalidResponse
        val code = try {
            json.decodeFromString<ErrorResponseDto>(rawBody).error.code
        } catch (e: SerializationException) {
            return AppError.InvalidResponse
        }
        return if (code == "CONTENT_BLOCKED") AppError.ContentBlocked else AppError.InvalidResponse
    }

    private fun parseValidationError(response: Response<*>): AppError {
        val rawBody = response.errorBody()?.string() ?: return AppError.InvalidResponse
        val code = try {
            json.decodeFromString<ErrorResponseDto>(rawBody).error.code
        } catch (e: SerializationException) {
            return AppError.InvalidResponse
        }
        val validationCode = ValidationCode.entries.firstOrNull { it.name == code }
            ?: return AppError.InvalidResponse
        return AppError.Validation(validationCode)
    }
}
