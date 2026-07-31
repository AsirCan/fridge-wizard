package com.fridgewizard.backend

import com.fridgewizard.backend.contract.ApiErrorBody
import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiErrorDetail
import com.fridgewizard.backend.contract.ApiException
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.header
import io.ktor.server.response.respond
import kotlinx.serialization.json.Json
import org.slf4j.event.Level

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
 * Yalnız metot + yol + durum loglanır.
 *
 * Gövde, görsel, malzeme adı ve ham prompt **loglanmaz** (ROADMAP §8.2.5,
 * issue #1 kabul ölçütü). Bu alanlar kişisel veri içerebilir ve log'a düşerse
 * KVKK/Data Safety yüzeyini genişletir.
 */
fun Application.configureCallLogging() {
    install(CallLogging) {
        level = Level.INFO
        format { call ->
            "${call.request.httpMethod.value} ${call.request.path()} -> ${call.response.status()?.value}"
        }
    }
}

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
            call.application.log.error("Beklenmeyen hata: ${cause::class.simpleName}", cause)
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
