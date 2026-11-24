package com.fridgewizard.app.data.remote.auth

import com.fridgewizard.app.data.remote.dto.ErrorResponseDto
import java.io.IOException
import java.io.InterruptedIOException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import retrofit2.HttpException

/** Belirteç takas uç noktası; kendi isteğine belirteç eklenmemeli. */
private const val AUTH_TOKEN_PATH = "/api/v1/auth/token"

private const val AUTHORIZATION_HEADER = "Authorization"
private const val BEARER_PREFIX = "Bearer "
private const val RETRY_AFTER_HEADER = "Retry-After"

/**
 * Belirteç takası **sunucu tarafında** başarısız oldu: BFF 2xx dışında yanıt
 * verdi ya da yanıtı çözümlenemedi.
 *
 * ## Neden `IOException`
 *
 * OkHttp bir interceptor'dan yalnız `IOException` bekler. Başka bir istisna
 * kaçarsa `RealCall.AsyncCall.run()` önce `onFailure` çağırır, **sonra aynı
 * istisnayı yeniden fırlatır**; istisna dispatcher iş parçacığından yakalanmadan
 * çıkar ve Android süreci öldürür.
 *
 * Takas çağrısı Retrofit'in `suspend` fonksiyonu ve 2xx dışı yanıtta
 * `retrofit2.HttpException` fırlatıyor — bu bir `RuntimeException`. Yani
 * `/auth/token`'ın 403 (bütünlük reddi), 429 (kota) ya da 5xx (sunucu arızası)
 * döndüğü her durumda uygulama **çöküyordu**: backend'in her aksaması istemcide
 * kitlesel çökmeye dönüşürdü (denetim bulgusu K1, 17 Kas 2026).
 *
 * Fark edilmemesinin sebebi: JVM testinde yakalanmamış bir iş parçacığı
 * istisnası testi düşürmez ve sahte `AuthApi`'ler hep başarılı yanıt veriyordu.
 *
 * ## Neden durum kodu taşıyor
 *
 * Kullanıcıya doğru şeyi söyleyebilmek için: 403 "yetkisiz", 429 "biraz bekle",
 * 5xx "sunucu hatası" demek. Hepsini "ağ hatası"na indirmek, kullanıcıyı
 * internetini kontrol etmeye yollardı (bkz. `TransportErrors.toAppError`).
 */
class TokenExchangeException(
    /** BFF'in döndürdüğü durum kodu; yanıt hiç çözümlenemediyse `null`. */
    val httpStatus: Int?,
    /** 429'da sunucunun bildirdiği bekleme süresi. */
    val retryAfterSeconds: Int?,
    cause: Throwable,
    /** BFF hata zarfındaki makine kodu (ör. `UPGRADE_REQUIRED`, `FEATURE_DISABLED`); yoksa `null`. */
    val errorCode: String? = null,
) : IOException("Belirteç takası başarısız (${httpStatus ?: cause::class.simpleName})", cause)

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
 *
 * Takasın **sunucu tarafında** reddedilmesi ise ayrı bir durumdur: istek
 * gönderilmez ve çağrı [TokenExchangeException] ile biter. Başlıksız göndermek
 * orada yalnız iki boş istek daha üretirdi (asıl istek + authenticator'ın
 * ikinci takası) ve 429'u kullanıcıya "yetkisiz" diye gösterirdi.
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
        } catch (exchange: TokenExchangeException) {
            // 426 gibi sunucu retleri ağ hatası gibi yutulmamalı (issue #237).
            throw exchange
        } catch (_: IOException) {
            null
        } catch (failure: Exception) {
            throw failure.asTransportFailure()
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
        } catch (exchange: TokenExchangeException) {
            throw exchange
        } catch (_: IOException) {
            return null
        } catch (failure: Exception) {
            // Interceptor ile aynı sınır: buradan kaçan bir `RuntimeException`
            // da dispatcher iş parçacığını (ve süreci) düşürürdü.
            throw failure.asTransportFailure()
        }

        // Sunucu aynı belirteci reddettiyse tekrar göndermek anlamsız.
        if (fresh == stale) return null

        return response.request.withBearer(fresh)
    }
}

/**
 * OkHttp sınırından geçebilecek tek istisna türüne çevirir.
 *
 * `Error`'lar (ör. `OutOfMemoryError`) bilerek **yakalanmıyor**: onlar bir
 * yanıt değil, sürecin sağlığıyla ilgili bir sinyaldir ve örtülmemeli.
 */
internal fun Exception.asTransportFailure(): IOException {
    if (this is TokenExchangeException) return this
    if (this is InterruptedException) {
        // Kesme bayrağı yutulmaz: iş parçacığını bekleyen taraf onu görmeli.
        Thread.currentThread().interrupt()
        return InterruptedIOException("Belirteç takası kesildi.").also { it.initCause(this) }
    }
    val http = this as? HttpException
    return TokenExchangeException(
        httpStatus = http?.code(),
        retryAfterSeconds = http?.response()?.headers()?.get(RETRY_AFTER_HEADER)?.trim()?.toIntOrNull(),
        cause = this,
        errorCode = http?.extractErrorCode(),
    )
}

private val authErrorJson = Json { ignoreUnknownKeys = true }

private fun HttpException.extractErrorCode(): String? {
    val rawBody = runCatching { response()?.errorBody()?.string() }.getOrNull() ?: return null
    return runCatching {
        authErrorJson.decodeFromString<ErrorResponseDto>(rawBody).error.code
    }.getOrNull()
}

private fun Request.withBearer(token: String): Request =
    newBuilder().header(AUTHORIZATION_HEADER, BEARER_PREFIX + token).build()
