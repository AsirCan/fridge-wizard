package com.fridgewizard.app.data.remote

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.app.data.remote.dto.ErrorResponseDto
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * HTTP hata yanıtlarını ortak [AppError] modeline eşler (ROADMAP 10.4).
 * Tarif ve tanıma repository'leri tarafından paylaşılır.
 */
class ApiErrorMapper(private val json: Json) {

    fun map(response: Response<*>): AppError = when (response.code()) {
        400 -> parseValidationError(response)
        401, 403 -> AppError.Unauthorized
        413 -> AppError.PayloadTooLarge
        422 -> parseUnprocessable(response)
        426 -> parseUpgradeRequired(response)
        429 -> parseTooManyRequests(response)
        503 -> parseServiceUnavailable(response)
        else -> AppError.Unknown()
    }

    /**
     * 426'nın sürüm kapısı anlamı (issue #237):
     * - `UPGRADE_REQUIRED`: BFF istemci sürümünü reddetti; [AppVersionInterceptor]
     *   ve `TransportErrors` ile aynı tek kural uygulanır.
     * - Kodsuz veya farklı kodlu 426: bir ara vekilden (proxy) gelebileceği için
     *   [AppError.Unknown] olarak eşlenir.
     */
    private fun parseUpgradeRequired(response: Response<*>): AppError =
        when (errorCode(response)) {
            "UPGRADE_REQUIRED" -> AppError.UpdateRequired
            else -> AppError.Unknown()
        }

    /**
     * 503'ün kill switch anlamı (issue #237):
     * - `FEATURE_DISABLED`: sunucu tarafında ilgili özellik geçici olarak
     *   kapatılmıştır (`Retry-After` yoktur, otomatik yeniden deneme yapılmaz).
     * - Diğer veya kodsuz 503: geçici altyapı arızası olarak mevcut
     *   [AppError.Unknown] davranışı korunur.
     */
    private fun parseServiceUnavailable(response: Response<*>): AppError =
        when (errorCode(response)) {
            "FEATURE_DISABLED" -> AppError.FeatureTemporarilyUnavailable
            else -> AppError.Unknown()
        }

    /**
     * 429'un iki ayrı anlamı vardır (issue #232):
     * - `SERVICE_CAPACITY_EXHAUSTED`: servis genelindeki günlük LLM tavanı
     *   doldu; otomatik yeniden deneme yapılmaz ve kullanıcıya servisin
     *   bugünlük yoğun olduğu söylenir.
     * - `RATE_LIMITED` (veya gövdesiz/bilinmeyen 429): çağıran bazlı hız sınırı
     *   ya da hesap kotası; `Retry-After` başlığıyla [AppError.RateLimited]'a
     *   düşer.
     */
    private fun parseTooManyRequests(response: Response<*>): AppError =
        when (errorCode(response)) {
            "SERVICE_CAPACITY_EXHAUSTED" -> AppError.ServiceCapacityExhausted
            else -> AppError.RateLimited(response.headers()["Retry-After"]?.toIntOrNull())
        }

    /**
     * 422'nin **iki ayrı anlamı** var ve ikisi kullanıcıya farklı şey söyler:
     *
     * | Kod | Anlam | Kullanıcının yapabileceği |
     * |---|---|---|
     * | `CONTENT_BLOCKED` (issue #10) | İçerik güvenliği reddi | İsteği değiştirmek |
     * | `NO_RECIPE_FOUND` (issue #150) | Sayfa açıldı, tarif verisi yok | Başka bir site denemek |
     *
     * `NO_RECIPE_FOUND` bu ayrım yapılmadan önce `InvalidResponse`'a
     * düşüyordu — yani sunucu "bu sayfada tarif yok" derken kullanıcı
     * "sunucudan geçersiz yanıt geldi" görürdü. Sunucu tarafı #174'te
     * yayımlandığında istemcide karşılığı yoktu; boşluk bu uç nokta istemciye
     * bağlanırken görüldü.
     *
     * Sunucu mesajı her iki durumda da bilerek yok sayılır: kullanıcı yalnız
     * istemcinin yerelleştirilmiş metnini görür (issue #10).
     */
    private fun parseUnprocessable(response: Response<*>): AppError =
        when (errorCode(response)) {
            "CONTENT_BLOCKED" -> AppError.ContentBlocked
            ValidationCode.NO_RECIPE_FOUND.name -> AppError.NoRecipeAtLink
            // Sayfanın hiç okunamadığı üç ayrı hâl. Hepsini NO_RECIPE_FOUND'a
            // toplamak kullanıcıya yanlış bir cümle söylemek olurdu: sayfa
            // okunmadı, dolayısıyla "sayfada tarif yok" bilinmiyor (issue #150).
            ValidationCode.IMPORT_REFUSED_BY_SITE.name -> AppError.ImportRefusedBySite
            ValidationCode.IMPORT_PAGE_NOT_FOUND.name -> AppError.ImportPageNotFound
            ValidationCode.IMPORT_SITE_ERROR.name -> AppError.ImportSiteError
            else -> AppError.InvalidResponse
        }

    /** Hata gövdesindeki kod; gövde yoksa ya da çözümlenemezse `null`. */
    private fun errorCode(response: Response<*>): String? {
        val rawBody = response.errorBody()?.string() ?: return null
        return try {
            json.decodeFromString<ErrorResponseDto>(rawBody).error.code
        } catch (e: SerializationException) {
            null
        }
    }

    private fun parseValidationError(response: Response<*>): AppError {
        val code = errorCode(response) ?: return AppError.InvalidResponse
        val validationCode = ValidationCode.entries.firstOrNull { it.name == code }
            ?: return AppError.InvalidResponse
        return AppError.Validation(validationCode)
    }
}
