package com.fridgewizard.app.di

import com.fridgewizard.app.data.remote.auth.AuthNonceResponseDto
import com.fridgewizard.app.data.remote.auth.AuthTokenRequestDto
import com.fridgewizard.app.data.remote.auth.AuthTokenResponseDto
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * BFF'in belirteç takas uç noktası (ADR-0008).
 *
 * Yanıt gövdesi doğrudan çözümlenir; 2xx dışı yanıt `retrofit2.HttpException`
 * olarak yükselir. Bu bir `RuntimeException`'dır ve **OkHttp sınırından
 * geçemez**: [com.fridgewizard.app.data.remote.auth.AuthHeaderInterceptor] ile
 * [com.fridgewizard.app.data.remote.auth.AccessTokenAuthenticator] onu
 * [com.fridgewizard.app.data.remote.auth.TokenExchangeException]'a çevirir.
 *
 * Bu yorum önceden "`AccessTokenManager` tarafından yakalanır" diyordu;
 * yakalanmıyordu ve `/auth/token`'ın her 4xx/5xx yanıtı uygulamayı çökertiyordu
 * (denetim bulgusu K1, 17 Kas 2026).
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

    /**
     * Play Integrity belirteci için sunucu nonce'u (denetim bulgusu K6).
     *
     * [nonce] ile aynı gerekçeyle **interceptor'sız** istemciye bağlıdır:
     * ana istemciye konsaydı belirteç yenileme kilidi altında takas çağrısını
     * yeniden tetiklerdi.
     */
    @POST("api/v1/auth/integrity-nonce")
    suspend fun integrityNonce(): AuthNonceResponseDto
}
