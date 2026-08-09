package com.fridgewizard.app.di

import com.fridgewizard.app.data.remote.auth.AuthTokenRequestDto
import com.fridgewizard.app.data.remote.auth.AuthTokenResponseDto
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * BFF'in belirteç takas uç noktası (ADR-0008).
 *
 * Yanıt gövdesi doğrudan çözümlenir; hata durumları HTTP istisnası olarak
 * yükselir ve [com.fridgewizard.app.data.remote.auth.AccessTokenManager]
 * tarafından yakalanır.
 */
interface AuthTokenService {
    @POST("api/v1/auth/token")
    suspend fun exchange(@Body request: AuthTokenRequestDto): AuthTokenResponseDto
}
