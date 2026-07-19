package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.data.remote.toDomain
import com.fridgewizard.app.data.remote.toDto
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeRequest
import com.fridgewizard.app.domain.repository.RecipeRepository
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Gerçek backend istemcisi. HTTP durum kodlarını ve taşıma hatalarını
 * ortak [AppError] modeline eşler (ROADMAP 10.4 dayanıklılık kuralları).
 */
class RemoteRecipeRepository(
    private val api: RecipeApiService,
    json: Json,
) : RecipeRepository {

    private val errorMapper = ApiErrorMapper(json)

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
            AppResult.failure(errorMapper.map(response))
        }
    }
}
