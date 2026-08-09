package com.fridgewizard.app.data.remote.auth

import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/** Belirteç takas uç noktası; kendi isteğine belirteç eklenmemeli. */
private const val AUTH_TOKEN_PATH = "/api/v1/auth/token"

private const val AUTHORIZATION_HEADER = "Authorization"
private const val BEARER_PREFIX = "Bearer "

/**
 * Korumalı isteklere `Authorization: Bearer` ekler (issue #7, ADR-0008).
 *
 * Belirteç takas uç noktasının kendisi **atlanır**: o çağrı bütünlük
 * belirteciyle kimliklenir, erişim belirteciyle değil. Atlanmasaydı ilk
 * çağrıda sonsuz döngü olurdu (belirteç almak için belirteç gerekirdi).
 *
 * Bütünlük kanıtı alınamazsa istek **başlıksız** gönderilir ve sunucu 401
 * döner; istemci bunu `AppError.Unauthorized` olarak gösterir. Alternatif —
 * isteği hiç göndermemek — kullanıcıya "ağ hatası" gibi görünürdü ve gerçek
 * sebebi gizlerdi.
 */
class AuthHeaderInterceptor(
    private val tokenManager: AccessTokenManager,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.encodedPath.endsWith(AUTH_TOKEN_PATH)) {
            return chain.proceed(request)
        }

        val token = try {
            runBlocking { tokenManager.accessToken() }
        } catch (_: IntegrityUnavailableException) {
            null
        } catch (_: IOException) {
            null
        }

        return chain.proceed(
            if (token == null) request else request.withBearer(token),
        )
    }
}

/**
 * 401 aldığında belirteci **bir kez** yeniler ve isteği tekrarlar.
 *
 * Belirteç ömrü 15 dakika olduğu için normal kullanımda süre dolması
 * kaçınılmaz; kullanıcının bunu hata olarak görmesi gerekmiyor.
 *
 * Tek denemeyle sınırlı: sunucu yenilenmiş belirteci de reddediyorsa sorun
 * belirteçte değildir (yanlış paket imzası, bütünlük reddi, saat kayması) ve
 * tekrar denemek yalnız kota harcar.
 */
class AccessTokenAuthenticator(
    private val tokenManager: AccessTokenManager,
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.request.url.encodedPath.endsWith(AUTH_TOKEN_PATH)) return null
        // `priorResponse` zinciri: bu istek zaten bir yeniden denemeyse dur.
        if (response.priorResponse != null) return null

        val stale = response.request.header(AUTHORIZATION_HEADER)
            ?.removePrefix(BEARER_PREFIX)
            ?.trim()

        val fresh = try {
            runBlocking { tokenManager.refresh(stale) }
        } catch (_: IntegrityUnavailableException) {
            return null
        } catch (_: IOException) {
            return null
        }

        // Sunucu aynı belirteci reddettiyse tekrar göndermek anlamsız.
        if (fresh == stale) return null

        return response.request.withBearer(fresh)
    }
}

private fun Request.withBearer(token: String): Request =
    newBuilder().header(AUTHORIZATION_HEADER, BEARER_PREFIX + token).build()
