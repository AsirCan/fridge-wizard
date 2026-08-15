package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.data.remote.dto.RecognitionCandidateDto
import com.fridgewizard.app.data.remote.dto.RecognitionResponseDto
import com.fridgewizard.app.data.remote.dto.RecognizeRequestDto
import com.fridgewizard.app.data.remote.toAppError
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.core.model.IngredientSource
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.domain.repository.IngredientRecognitionRepository
import java.io.IOException
import java.security.MessageDigest
import kotlinx.serialization.SerializationException

/**
 * Tanıma servis istemcisi. Adaylar hiçbir zaman doğrulanmış sayılmaz
 * (userVerified=false); kullanıcı onayı tanıma ekranında verilir.
 *
 * **Oturum içi görsel önbelleği (issue #3).** Her tanıma isteği ücretli bir AI
 * çağrısıdır. Kullanıcı aynı fotoğrafı ikinci kez gönderdiğinde — geri gelip
 * tekrar denemek, yanlışlıkla iki kez dokunmak, süreç ölümünden sonra aynı
 * görseli seçmek — ikinci çağrı yeni bir bilgi üretmez ama aynı parayı harcar.
 * Anahtar görselin özeti: ham base64'ü anahtar yapmak, birkaç megabaytı bellek
 * içinde ikinci kez tutmak olurdu.
 *
 * Önbellek **yalnız sunucunun yanıtladığı** sonuçları tutar; ağ hatası
 * önbelleğe girmez, aksi halde geçici bir kesinti kalıcı bir hataya dönerdi.
 */
class RemoteIngredientRecognitionRepository(
    private val api: RecipeApiService,
    private val errorMapper: ApiErrorMapper,
    maxCachedImages: Int = DEFAULT_MAX_CACHED_IMAGES,
) : IngredientRecognitionRepository {

    private val cache = object : LinkedHashMap<String, AppResult<List<Ingredient>>>(
        CACHE_INITIAL_CAPACITY,
        CACHE_LOAD_FACTOR,
        // Erişim sırası: en son kullanılan en sonda kalır, en eskisi düşer.
        true,
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, AppResult<List<Ingredient>>>?,
        ): Boolean = size > maxCachedImages
    }

    override suspend fun recognize(
        imageBase64: String,
        language: RecipeLanguage,
    ): AppResult<List<Ingredient>> {
        val cacheKey = cacheKey(imageBase64, language)
        synchronized(cache) { cache[cacheKey] }?.let { return it }

        val response = try {
            api.recognizeIngredients(RecognizeRequestDto(imageBase64 = imageBase64, language = language.code))
        } catch (e: IOException) {
            return AppResult.failure(e.toAppError())
        } catch (e: SerializationException) {
            return AppResult.failure(AppError.InvalidResponse)
        }

        if (!response.isSuccessful) {
            return AppResult.failure(errorMapper.map(response))
        }

        val body = response.body() ?: return AppResult.failure(AppError.InvalidResponse)
        val result = body.toResult()
        synchronized(cache) { cache[cacheKey] = result }
        return result
    }

    /**
     * Boş aday listesi bir başarı değildir: kullanıcıya boş bir ekran
     * göstermek, "buzdolabın boş" demekle aynı şey olurdu. Sunucunun bildirdiği
     * neden, kullanıcının ne yapması gerektiğini söyleyen bir hataya çevrilir.
     */
    private fun RecognitionResponseDto.toResult(): AppResult<List<Ingredient>> {
        val ingredients = candidates.map { it.toDomain() }
        if (ingredients.isNotEmpty()) return AppResult.success(ingredients)

        return AppResult.failure(
            when (outcome) {
                OUTCOME_NO_FOOD -> AppError.NoFoodInImage
                else -> AppError.RecognitionUnclear
            },
        )
    }

    /**
     * Görselin ve dilin özeti. Dil anahtarın parçası: aynı fotoğraf farklı
     * dilde farklı görünen adlar döndürür.
     */
    private fun cacheKey(imageBase64: String, language: RecipeLanguage): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${language.code}:$imageBase64".toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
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

    private companion object {
        /**
         * Bir tarama oturumunda kullanıcı birkaç fotoğraf çeker; sınır bellek
         * için değil, sonsuz büyümeye karşı.
         */
        const val DEFAULT_MAX_CACHED_IMAGES = 8
        const val CACHE_INITIAL_CAPACITY = 16
        const val CACHE_LOAD_FACTOR = 0.75f
        const val OUTCOME_NO_FOOD = "no-food"
    }
}
