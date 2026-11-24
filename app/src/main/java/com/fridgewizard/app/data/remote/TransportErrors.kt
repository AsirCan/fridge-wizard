package com.fridgewizard.app.data.remote

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.data.remote.auth.TokenExchangeException
import java.io.IOException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlinx.serialization.SerializationException

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_UPGRADE_REQUIRED = 426
private const val HTTP_TOO_MANY_REQUESTS = 429
private const val HTTP_SERVICE_UNAVAILABLE = 503
private const val ERROR_CODE_UPGRADE_REQUIRED = "UPGRADE_REQUIRED"
private const val ERROR_CODE_FEATURE_DISABLED = "FEATURE_DISABLED"

/**
 * Taşıma katmanı istisnalarını ortak [AppError] modeline eşler (ROADMAP 10.4).
 *
 * Tek yerde tutulur: iki uzak repository de aynı sınıflandırmayı kullanmalı,
 * yoksa aynı ağ olayı tarif ekranında başka, tanıma ekranında başka görünürdü.
 *
 * TLS ayrımı (issue #37): [SSLPeerUnverifiedException] pin uyuşmazlığında,
 * konak adı eşleşmediğinde ve zincir doğrulanamadığında; [SSLHandshakeException]
 * el sıkışma tamamlanamadığında gelir. Üçü de "bağlantı yok" değil, "bu
 * bağlantıya güvenilmiyor" demektir. Daha geniş bir `SSLException` yakalaması
 * bilinçli olarak yapılmadı: sıradan bağlantı kopmaları da o sınıfa düşüp
 * kullanıcıya güvenlik uyarısı gibi görünürdü.
 *
 * Belirteç takası ayrımı (denetim bulgusu K1): [TokenExchangeException] bir
 * `IOException` olarak taşınır çünkü OkHttp sınırından başka türlü geçemez —
 * ama bir ağ hatası **değildir**. Sunucu konuştu ve hayır dedi; eşleme asıl
 * çağrılar için [ApiErrorMapper]'ın yaptığıyla aynı olmalı, yoksa aynı 429
 * tarif isteğinde "biraz bekle", belirteç takasında "internetini kontrol et"
 * diye görünürdü.
 */
fun IOException.toAppError(): AppError = when (this) {
    is TokenExchangeException -> when (httpStatus) {
        HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> AppError.Unauthorized
        // Zorunlu güncelleme kapısı (issue #237): `AppVersionInterceptor` ve
        // `ApiErrorMapper` ile tek kural — yalnız `UPGRADE_REQUIRED` gövdeli
        // 426 `UpdateRequired` olur; kodsuz/farklı kodlu 426 ara vekilden
        // gelebileceği için `Unknown` kalır.
        HTTP_UPGRADE_REQUIRED -> if (errorCode == ERROR_CODE_UPGRADE_REQUIRED) {
            AppError.UpdateRequired
        } else {
            AppError.Unknown()
        }
        HTTP_TOO_MANY_REQUESTS -> AppError.RateLimited(retryAfterSeconds)
        HTTP_SERVICE_UNAVAILABLE -> if (errorCode == ERROR_CODE_FEATURE_DISABLED) {
            AppError.FeatureTemporarilyUnavailable
        } else {
            AppError.Unknown()
        }
        // Durum kodu yoksa yanıt hiç çözümlenemedi (ör. gövde JSON değil).
        null -> if (cause is SerializationException) AppError.InvalidResponse else AppError.Unknown(cause)
        else -> AppError.Unknown()
    }
    is SSLPeerUnverifiedException, is SSLHandshakeException -> AppError.InsecureConnection
    is SocketTimeoutException -> AppError.Timeout
    else -> AppError.Network
}
