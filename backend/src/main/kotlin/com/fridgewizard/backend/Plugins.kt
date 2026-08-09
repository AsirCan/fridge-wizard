package com.fridgewizard.backend

import com.fridgewizard.backend.contract.ApiErrorBody
import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiErrorDetail
import com.fridgewizard.backend.contract.ApiException
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.header
import io.ktor.server.response.respond
import kotlinx.serialization.json.Json

fun Application.configureSerialization() {
    install(ContentNegotiation) {
        json(
            Json {
                // Kontratta olmayan alanlar isteği düşürmez; istemci sürümleri
                // arasında ileri/geri uyumluluk için.
                ignoreUnknownKeys = true
                explicitNulls = false
            },
        )
    }
}

/**
 * Erişim loglaması [RequestContext] eklentisindedir.
 *
 * Ktor'un `CallLogging` eklentisi bilinçli olarak **kullanılmıyor**:
 * `mdc { }` blokları çağrı başında değerlendirildiği için durum kodu ve
 * gecikme MDC'ye boş düşüyordu. p95 ölçümü `durationMs` alanına dayandığından
 * satır, yanıt gönderildikten sonra tek yerden yazılıyor.
 */

/**
 * Tüm hataları tek biçime indirger: `{ "error": { "code", "message" } }`.
 * Beklenmeyen istisnalarda iç detay sızmaz — yalnız `INTERNAL_ERROR`.
 */
fun Application.configureStatusPages() {
    install(StatusPages) {
        exception<ApiException> { call, cause ->
            cause.retryAfterSeconds?.let { call.response.header("Retry-After", it.toString()) }
            call.respond(cause.status, ApiErrorBody(ApiErrorDetail(cause.code, cause.message)))
        }
        exception<Throwable> { call, cause ->
            // İstek kimliği mesaja yazılır: kullanıcı bir hata bildirdiğinde
            // ilgili satır tek aramayla bulunabilsin. Yığın izi loglanır ama
            // istemciye sızmaz.
            call.application.log.error(
                "Beklenmeyen hata (requestId=${call.requestId()}): ${cause::class.simpleName}",
                cause,
            )
            call.respond(
                ApiErrorCode.INTERNAL_ERROR.status,
                ApiErrorBody(
                    ApiErrorDetail(
                        ApiErrorCode.INTERNAL_ERROR.name,
                        "An unexpected error occurred.",
                    ),
                ),
            )
        }
    }
}
