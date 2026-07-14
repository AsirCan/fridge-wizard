package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.ValidationCode
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.data.remote.dto.ErrorResponseDto
import com.fridgewizard.app.data.remote.toDomain
import com.fridgewizard.app.data.remote.toDto
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeRequest
import com.fridgewizard.app.domain.repository.RecipeRepository
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * Gerçek backend istemcisi. HTTP durum kodlarını ve taşıma hatalarını
 * ortak [AppError] modeline eşler (ROADMAP 10.4 dayanıklılık kuralları).
 * Faz 4'te AppModule'deki RecipeRepository bağlaması buna geçirilecektir.
 */
class RemoteRecipeRepository(
    private val api: RecipeApiService,
    private val json: Json,
) : RecipeRepository {

    override suspend fun generateRecipe(request: RecipeRequest): AppResult<Recipe> {
        val response = try {
            api.generateRecipe(request.toDto())
        } catch (e: SocketTimeoutException) {
            return AppResult.failure(AppError.Timeout)
        } catch (e: IOException) {
            return AppResult.failure(AppError.Network)
        } catch (e: SerializationException) {
            return AppResult.failure(AppError.InvalidResponse)
        }
        return if (response.isSuccessful) {
            val body = response.body() ?: return AppResult.failure(AppError.InvalidResponse)
            try {
                AppResult.success(body.toDomain())
            } catch (e: IllegalArgumentException) {
                AppResult.failure(AppError.InvalidResponse)
            }
        } else {
            AppResult.failure(mapHttpError(response))
        }
    }

    private fun mapHttpError(response: Response<*>): AppError = when (response.code()) {
        400 -> parseValidationError(response)
        401, 403 -> AppError.Unauthorized
        429 -> AppError.RateLimited(response.headers()["Retry-After"]?.toIntOrNull())
        else -> AppError.Unknown()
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
