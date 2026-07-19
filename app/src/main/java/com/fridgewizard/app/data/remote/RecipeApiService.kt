package com.fridgewizard.app.data.remote

import com.fridgewizard.app.data.remote.dto.RecipeDto
import com.fridgewizard.app.data.remote.dto.RecipeRequestDto
import com.fridgewizard.app.data.remote.dto.RecognitionResponseDto
import com.fridgewizard.app.data.remote.dto.RecognizeRequestDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/** Backend API uç noktaları (kontrat: qa/mock-backend, Faz 4'te gerçek backend). */
interface RecipeApiService {

    @POST("api/v1/recipes/generate")
    suspend fun generateRecipe(@Body request: RecipeRequestDto): Response<RecipeDto>

    @POST("api/v1/ingredients/recognize")
    suspend fun recognizeIngredients(@Body request: RecognizeRequestDto): Response<RecognitionResponseDto>
}
