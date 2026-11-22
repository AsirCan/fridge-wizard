package com.fridgewizard.app.data.remote

import com.fridgewizard.app.data.remote.dto.ImportRecipeRequestDto
import com.fridgewizard.app.data.remote.dto.ImportedRecipeDto
import com.fridgewizard.app.data.remote.dto.RecipeDto
import com.fridgewizard.app.data.remote.dto.RecipeRequestDto
import com.fridgewizard.app.data.remote.dto.RecognitionResponseDto
import com.fridgewizard.app.data.remote.dto.RecognizeRequestDto
import com.fridgewizard.app.data.remote.dto.ReportRequestDto
import com.fridgewizard.app.data.remote.dto.ReportResponseDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/** Backend API uç noktaları (kontrat: qa/mock-backend, Faz 4'te gerçek backend). */
interface RecipeApiService {

    @POST("api/v1/recipes/generate")
    suspend fun generateRecipe(@Body request: RecipeRequestDto): Response<RecipeDto>

    @POST("api/v1/ingredients/recognize")
    suspend fun recognizeIngredients(@Body request: RecognizeRequestDto): Response<RecognitionResponseDto>

    /**
     * Bağlantıdan tarif içe aktarır (issue #150, ADR-0023).
     *
     * Uç nokta sunucuda **varsayılan olarak kapalı**: `recipeImporter` değeri
     * verilmemiş bir dağıtımda yayımlanmıyor ve 404 dönüyor. İstemci bunu
     * özel olarak ele almıyor — kapalı bir uç nokta, olmayan bir uç noktadan
     * ayırt edilemez ve ayırt edilmemeli.
     */
    @POST("api/v1/recipes/import")
    suspend fun importRecipe(@Body request: ImportRecipeRequestDto): Response<ImportedRecipeDto>

    /**
     * Yapay zekâ ile üretilen bir tarifi bildirir (issue #235, ADR-0025).
     *
     * Başarı yanıtı `202 Accepted` ve `{ reportId, status: "accepted" }` döner.
     */
    @POST("api/v1/reports")
    suspend fun submitContentReport(@Body request: ReportRequestDto): Response<ReportResponseDto>
}
