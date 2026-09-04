package com.fridgewizard.app.di

import com.fridgewizard.app.data.remote.auth.AuthNonceResponseDto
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

    /**
     * Giriş nonce'u (issue #103).
     *
     * Bu arayüzde tutulmasının sebebi kolayca yanlış yapılabilecek bir şeydir:
     * çağrı, `NetworkModule.provideAuthApi()`'deki **interceptor'sız** istemciye
     * bağlıdır. Ana istemciye konsaydı, nonce almak için `AuthHeaderInterceptor`
     * çalışır ve belirteç takası tetiklenirdi — sonsuz döngü değil ama her giriş
     * denemesinde bir fazladan takas.
     */
    @POST("api/v1/auth/nonce")
    suspend fun nonce(): AuthNonceResponseDto
}
