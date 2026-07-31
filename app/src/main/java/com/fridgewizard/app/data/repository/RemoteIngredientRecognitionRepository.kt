package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.data.remote.dto.RecognitionCandidateDto
import com.fridgewizard.app.data.remote.dto.RecognizeRequestDto
import com.fridgewizard.app.domain.model.Ingredient
import com.fridgewizard.app.domain.model.IngredientSource
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.repository.IngredientRecognitionRepository
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.serialization.SerializationException

/**
 * Tanıma servis istemcisi. Adaylar hiçbir zaman doğrulanmış sayılmaz
 * (userVerified=false); kullanıcı onayı tanıma ekranında verilir.
 */
class RemoteIngredientRecognitionRepository(
    private val api: RecipeApiService,
    private val errorMapper: ApiErrorMapper,
) : IngredientRecognitionRepository {

    override suspend fun recognize(
        imageBase64: String,
        language: RecipeLanguage,
    ): AppResult<List<Ingredient>> {
        val response = try {
            api.recognizeIngredients(RecognizeRequestDto(imageBase64 = imageBase64, language = language.code))
        } catch (e: SocketTimeoutException) {
            return AppResult.failure(AppError.Timeout)
        } catch (e: IOException) {
            return AppResult.failure(AppError.Network)
        } catch (e: SerializationException) {
            return AppResult.failure(AppError.InvalidResponse)
        }
        return if (response.isSuccessful) {
            val body = response.body() ?: return AppResult.failure(AppError.InvalidResponse)
            AppResult.success(body.candidates.map { it.toDomain() })
        } else {
            AppResult.failure(errorMapper.map(response))
        }
    }

    private fun RecognitionCandidateDto.toDomain(): Ingredient = Ingredient(
        id = ingredientId ?: "ing-${displayName.trim().lowercase().hashCode()}",
        name = displayName,
        quantity = estimatedQuantity,
        unit = estimatedUnit?.let(MeasurementUnit::fromRaw),
        source = IngredientSource.IMAGE,
        confidence = confidence,
        userVerified = false,
    )
}
