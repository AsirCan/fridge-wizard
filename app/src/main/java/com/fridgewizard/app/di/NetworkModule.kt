package com.fridgewizard.app.di

import com.fridgewizard.app.BuildConfig
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.data.repository.RemoteIngredientRecognitionRepository
import com.fridgewizard.app.domain.repository.IngredientRecognitionRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Ağ katmanı (ROADMAP 8.2.4). Debug'da QA mock backend'e (10.0.2.2:8090),
 * üretimde Faz 4 backend'ine yönlenir. API anahtarı istemcide tutulmaz;
 * kimlik doğrulama Faz 4 güvenli backend tasarımıyla eklenecektir.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .apply {
            // Yalnız QA mock fikstürü için debug anahtarı; release'te boş olduğundan
            // hiçbir başlık eklenmez. Üretim kimlik doğrulaması Faz 4'te tasarlanacak.
            if (BuildConfig.QA_MOCK_API_KEY.isNotEmpty()) {
                addInterceptor { chain ->
                    chain.proceed(
                        chain.request().newBuilder()
                            .header("X-API-Key", BuildConfig.QA_MOCK_API_KEY)
                            .build(),
                    )
                }
            }
        }
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideRecipeApiService(retrofit: Retrofit): RecipeApiService =
        retrofit.create(RecipeApiService::class.java)

    @Provides
    @Singleton
    fun provideApiErrorMapper(json: Json): ApiErrorMapper = ApiErrorMapper(json)

    @Provides
    @Singleton
    fun provideIngredientRecognitionRepository(
        api: RecipeApiService,
        errorMapper: ApiErrorMapper,
    ): IngredientRecognitionRepository = RemoteIngredientRecognitionRepository(api, errorMapper)
}
