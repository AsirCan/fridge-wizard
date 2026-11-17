package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.app.core.common.UuidIdGenerator
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.data.remote.toAppError
import com.fridgewizard.app.data.remote.toDomain
import com.fridgewizard.app.data.remote.toDto
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeRequest
import com.fridgewizard.app.domain.repository.RecipeRepository
import java.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Gerçek backend istemcisi. HTTP durum kodlarını ve taşıma hatalarını
 * ortak [AppError] modeline eşler (ROADMAP 10.4 dayanıklılık kuralları).
 */
class RemoteRecipeRepository(
    private val api: RecipeApiService,
    json: Json,
    private val idGenerator: IdGenerator = UuidIdGenerator(),
) : RecipeRepository {

    private val errorMapper = ApiErrorMapper(json)

    override suspend fun generateRecipe(request: RecipeRequest): AppResult<Recipe> {
        val response = try {
            api.generateRecipe(request.toDto())
        } catch (e: IOException) {
            return AppResult.failure(e.toAppError())
        } catch (e: SerializationException) {
            return AppResult.failure(AppError.InvalidResponse)
        }
        return if (response.isSuccessful) {
            val body = response.body() ?: return AppResult.failure(AppError.InvalidResponse)
            try {
                // Yerel kimlik Room birincil anahtarı ve saved-state geri yükleme
                // anahtarı olarak kullanılır; böylece sunucu (veya eski bir sunucu
                // sürümü) aynı kimliği tekrar etse bile iki farklı tarif asla aynı
                // birincil anahtarı paylaşmaz.
                val recipe = body.toDomain().copy(id = idGenerator.newId())
                // Guardrail (issue #10): gıda güvenliği notları kontratta zorunludur;
                // bunları düşüren bir backend yanıtı şema ihlali sayılır ve tarif
                // uyarısız gösterilmek yerine kontrollü hataya çevrilir.
                if (recipe.safetyNotes.isEmpty()) {
                    return AppResult.failure(AppError.InvalidResponse)
                }
                AppResult.success(recipe)
            } catch (e: IllegalArgumentException) {
                AppResult.failure(AppError.InvalidResponse)
            }
        } else {
            AppResult.failure(errorMapper.map(response))
        }
    }
}
