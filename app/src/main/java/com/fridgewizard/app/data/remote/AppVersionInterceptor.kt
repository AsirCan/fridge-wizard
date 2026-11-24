package com.fridgewizard.app.data.remote

import com.fridgewizard.app.data.remote.dto.ErrorResponseDto
import com.fridgewizard.app.domain.update.UpdateRequiredState
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Her API isteğine `X-App-Version: <versionCode>` başlığını ekleyen ve
 * sunucudan 426 `UPGRADE_REQUIRED` döndüğünde süreç genelindeki
 * [UpdateRequiredState]'i tetikleyen ortak OkHttp interceptor'ı (issue #237).
 *
 * Hem ana istemciye hem de `AuthTokenService` istemcisine kimlik doğrulama
 * interceptor'ından **önce** eklenir: sunucu sürüm kapısını kimlik doğrulama
 * ve kotadan önce uygular (`/api/v1/auth` altındaki uçlar dahil), dolayısıyla
 * başlık `/api/v1` altındaki uçlara giden tüm çağrılarda bulunmalıdır.
 *
 * Yanıt gövdesi [Response.peekBody] ile sınırlı baytta okunur ki alt katman
 * (Retrofit / [ApiErrorMapper] / `HttpException`) gövdeyi tüketilmemiş hâlde
 * okuyabilsin ve dev gövdeler bellek taşmasına yol açmasın.
 */
class AppVersionInterceptor(
    private val versionCode: Int,
    private val updateRequiredState: UpdateRequiredState,
    private val json: Json,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder()
            // `header` (addHeader değil): aynı başlığın birden fazla kez
            // yazılmasını önler; sunucu çoklu başlığı 426 ile reddeder.
            .header(HEADER_APP_VERSION, versionCode.toString())
            .build()

        val response = chain.proceed(request)
        // Kodsuz veya farklı kodlu 426 bir ara vekilden gelebileceği için tüm
        // katmanlarda (`AppVersionInterceptor`, `ApiErrorMapper`, `TransportErrors`)
        // tek kural uygulanır: yalnız `UPGRADE_REQUIRED` gövdeli 426 sürüm kapısıdır.
        if (response.code == HTTP_UPGRADE_REQUIRED && isUpgradeRequiredBody(response)) {
            updateRequiredState.notifyUpdateRequired()
        }
        return response
    }

    private fun isUpgradeRequiredBody(response: Response): Boolean {
        val rawBody = runCatching { response.peekBody(MAX_PEEK_BYTES).string() }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: return false
        return try {
            json.decodeFromString<ErrorResponseDto>(rawBody).error.code == ERROR_CODE_UPGRADE_REQUIRED
        } catch (_: SerializationException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    companion object {
        const val HEADER_APP_VERSION = "X-App-Version"
        const val HTTP_UPGRADE_REQUIRED = 426
        const val ERROR_CODE_UPGRADE_REQUIRED = "UPGRADE_REQUIRED"

        /** Hata zarfı küçük bir JSON'dır; üst sınır bellek güvenliği sağlar. */
        private const val MAX_PEEK_BYTES = 4_096L
    }
}
