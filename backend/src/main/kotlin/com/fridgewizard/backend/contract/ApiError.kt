package com.fridgewizard.backend.contract

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.Serializable

/**
 * Tüm hataların tel üzerindeki biçimi: `{ "error": { "code", "message" } }`.
 * QA mock fikstürüyle (`qa/mock-backend/server.mjs`) birebir aynıdır; istemci
 * `ApiErrorMapper` bu biçime göre yazılmıştır.
 */
@Serializable
data class ApiErrorBody(val error: ApiErrorDetail)

@Serializable
data class ApiErrorDetail(val code: String, val message: String)

/**
 * Doğrulama dışı protokol/altyapı hata kodları.
 *
 * 400 doğrulama kodları burada **tekrarlanmaz**: onlar
 * [com.fridgewizard.shared.contract.ValidationCode] içinde, istemciyle ortak
 * sözleşme olarak tanımlıdır (ADR-0006 Karar 3).
 */
enum class ApiErrorCode(val status: HttpStatusCode) {
    INVALID_JSON(HttpStatusCode.BadRequest),
    MISSING_API_KEY(HttpStatusCode.Unauthorized),
    INVALID_API_KEY(HttpStatusCode.Forbidden),

    // Kısa ömürlü belirteç akışı (issue #1, ADR-0006 Karar 4 / ADR-0008).
    // Üçü de bilerek 401/403 aralığında: istemci `ApiErrorMapper` bu iki
    // durumu `AppError.Unauthorized`'a eşliyor, yeni kod istemciyi kırmıyor.
    MISSING_AUTH_TOKEN(HttpStatusCode.Unauthorized),
    EXPIRED_AUTH_TOKEN(HttpStatusCode.Unauthorized),
    INVALID_AUTH_TOKEN(HttpStatusCode.Forbidden),
    INTEGRITY_VERIFICATION_FAILED(HttpStatusCode.Forbidden),

    // Google ile giriş (issue #103, ADR-0021). Aynı gerekçeyle 403: istemcinin
    // `ApiErrorMapper`'ı 401/403'ü `AppError.Unauthorized`'a eşliyor, yani bu
    // iki kod eski istemcileri kırmadan eklenebiliyor.
    GOOGLE_ID_TOKEN_INVALID(HttpStatusCode.Forbidden),
    GOOGLE_NONCE_INVALID(HttpStatusCode.Forbidden),
    NOT_FOUND(HttpStatusCode.NotFound),
    METHOD_NOT_ALLOWED(HttpStatusCode.MethodNotAllowed),
    PAYLOAD_TOO_LARGE(HttpStatusCode.PayloadTooLarge),
    UNSUPPORTED_MEDIA_TYPE(HttpStatusCode.UnsupportedMediaType),

    /** Gıda dışı/zararlı istek veya model safety reddi (issue #10). */
    CONTENT_BLOCKED(HttpStatusCode.UnprocessableEntity),

    /**
     * İstemci sürümü sunucunun zorunlu alt sınırının (`MIN_SUPPORTED_VERSION_CODE`)
     * altında veya `X-App-Version` başlığı eksik/geçersiz (issue #237).
     *
     * Durum kodu bilerek 426 (`UpgradeRequired`) ve ek yanıt başlığı yoktur:
     * kodu tanımayan eski istemciler 426'yı `AppError.Unknown`'a düşürür
     * (yetki hatası 401 ya da sunucu kesintisi 5xx ile karıştırılmaz ve
     * otomatik yeniden denenmez); güncel istemciler ise kullanıcıyı güncelleme
     * ekranına yönlendirir.
     */
    UPGRADE_REQUIRED(HttpStatusCode.UpgradeRequired),
    AI_GENERATION_FAILED(HttpStatusCode.BadGateway),
    RATE_LIMITED(HttpStatusCode.TooManyRequests),

    /**
     * Servis genelindeki günlük model çağrısı tavanı (`LLM_DAILY_REQUEST_LIMIT`)
     * doldu (issue #232).
     *
     * Çağıranın kendi hız sınırı veya hesap kotası ([RATE_LIMITED]) değil,
     * servisin toplam günlük bütçesi tükenmiştir. Durum kodu bilerek 429
     * (`TooManyRequests`): kodu tanımayan eski istemciler durum kodu üzerinden
     * `AppError.RateLimited`'a düşmeye devam eder; güncel istemciler ise
     * `error.code` alanına bakarak otomatik yeniden denemeyi atlar ve
     * kullanıcıya servise özgü mesaj gösterir.
     */
    SERVICE_CAPACITY_EXHAUSTED(HttpStatusCode.TooManyRequests),

    /**
     * Uç nokta yönetimsel kill switch (`DISABLED_FEATURES`) ile geçici olarak
     * kapatıldı (issue #237).
     *
     * Durum kodu bilerek 503 (`ServiceUnavailable`) ve `Retry-After` başlığı
     * gönderilmez: istemci `FEATURE_DISABLED` kodunu görünce otomatik yeniden
     * deneme yapmaz ve kullanıcıya özelliğin geçici olarak kapalı olduğunu
     * bildirir. Gerçek 5xx arızalarından ayrıştırılabilmesi için ayrı yapısal
     * olay logu bırakılır.
     */
    FEATURE_DISABLED(HttpStatusCode.ServiceUnavailable),
    UPSTREAM_TIMEOUT(HttpStatusCode.GatewayTimeout),
    INTERNAL_ERROR(HttpStatusCode.InternalServerError),
}

/**
 * İsteği sonlandıran hata. Mesaj kullanıcıya **doğrudan gösterilmez**; istemci
 * kendi yerelleştirilmiş metnini koda göre seçer (issue #10).
 */
class ApiException(
    val code: String,
    val status: HttpStatusCode,
    override val message: String,
    val retryAfterSeconds: Int? = null,
) : RuntimeException(message) {

    constructor(code: ApiErrorCode, message: String, retryAfterSeconds: Int? = null) :
        this(code.name, code.status, message, retryAfterSeconds)
}
