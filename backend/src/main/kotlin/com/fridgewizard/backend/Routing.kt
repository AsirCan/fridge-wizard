package com.fridgewizard.backend

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import com.fridgewizard.backend.contract.GenerateRecipeRequest
import com.fridgewizard.backend.contract.HealthResponse
import com.fridgewizard.backend.contract.IngredientCandidate
import com.fridgewizard.backend.contract.RecognizeRequest
import com.fridgewizard.backend.contract.RecognizeResponse
import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.recipe.RecipeGenerator
import com.fridgewizard.backend.security.ClientAuthenticator
import com.fridgewizard.backend.security.ClientIdentity
import com.fridgewizard.backend.security.RateLimiter
import com.fridgewizard.backend.validation.RecipeRequestValidator
import com.fridgewizard.shared.contract.ValidationCode
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.contentType
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.Instant

private const val MAX_JSON_BODY_BYTES = 100 * 1024
private const val MAX_IMAGE_BYTES = 4 * 1024 * 1024
private const val RECOGNITION_SCHEMA_VERSION = "recognition-v1"

/** Düşük güven eşiği; istemcinin kuralıyla aynı (ROADMAP §9.3.4). */
private const val LOW_CONFIDENCE_THRESHOLD = 0.6

private val bodyJson = Json { ignoreUnknownKeys = true }

fun Application.configureRouting(
    authenticator: ClientAuthenticator,
    rateLimiter: RateLimiter,
    recipeGenerator: RecipeGenerator,
) {
    routing {
        get("/health") {
            call.respond(
                HealthResponse(
                    status = "ok",
                    service = "fridge-wizard-bff",
                    schemaVersion = DeterministicRecipeGenerator.SCHEMA_VERSION,
                ),
            )
        }

        post("/api/v1/recipes/generate") {
            call.guard(authenticator, rateLimiter)
            val body = call.receiveJson<GenerateRecipeRequest>(MAX_JSON_BODY_BYTES)
            val validated = RecipeRequestValidator.validate(body)
            // 400'ler 422'den önce: hata kodu önceliği kontratın parçası.
            RecipeRequestValidator.assertContentAllowed(validated)
            call.respond(recipeGenerator.generate(validated))
        }

        post("/api/v1/ingredients/recognize") {
            call.guard(authenticator, rateLimiter)
            // Base64 genişlemesi (~%37) nedeniyle ham gövde sınırı daha yüksek.
            val body = call.receiveJson<RecognizeRequest>((MAX_IMAGE_BYTES * 1.4).toInt())
            val image = body.imageBase64
            if (image.isNullOrEmpty()) {
                throw ApiException(
                    ValidationCode.MISSING_IMAGE.name,
                    HttpStatusCode.BadRequest,
                    "imageBase64 is required.",
                )
            }
            if (!BASE64_PATTERN.matches(image)) {
                throw ApiException(
                    ValidationCode.INVALID_BASE64.name,
                    HttpStatusCode.BadRequest,
                    "imageBase64 must be valid base64 data.",
                )
            }
            if ((image.length * 0.75).toInt() > MAX_IMAGE_BYTES) {
                throw ApiException(ApiErrorCode.PAYLOAD_TOO_LARGE, "Decoded image exceeds the 4 MB limit.")
            }
            val language = if (body.language == "tr") "tr" else "en"
            call.respond(recognitionResponse(language))
        }
    }
}

private val BASE64_PATTERN = Regex("""[A-Za-z0-9+/=\r\n]+""")

/** Kimlik doğrulama + kota; her korumalı rotanın ilk adımı. */
private fun ApplicationCall.guard(
    authenticator: ClientAuthenticator,
    rateLimiter: RateLimiter,
): ClientIdentity {
    val identity = authenticator.authenticate(request.headers["X-API-Key"])
    rateLimiter.checkRetryAfterSeconds(identity.id)?.let { retryAfter ->
        throw ApiException(
            ApiErrorCode.RATE_LIMITED,
            "Rate limit exceeded. Retry after $retryAfter seconds.",
            retryAfterSeconds = retryAfter,
        )
    }
    return identity
}

/**
 * Gövdeyi okur ve çözümler.
 *
 * `receiveText` yerine boyut kontrolü elle yapılır: sınır aşımı bağlantı
 * koparmadan 413 ile yanıtlanmalıdır (QA koşusu №2 bulgusu — koparılan bağlantı
 * istemcide "connection aborted" üretiyordu).
 */
private suspend inline fun <reified T> ApplicationCall.receiveJson(limitBytes: Int): T {
    val contentType = request.contentType().withoutParameters()
    if (contentType != ContentType.Application.Json) {
        throw ApiException(ApiErrorCode.UNSUPPORTED_MEDIA_TYPE, "Content-Type must be application/json.")
    }
    val raw = receiveText()
    if (raw.toByteArray(Charsets.UTF_8).size > limitBytes) {
        throw ApiException(ApiErrorCode.PAYLOAD_TOO_LARGE, "Request body exceeds the allowed size.")
    }
    return try {
        bodyJson.decodeFromString<T>(raw)
    } catch (_: SerializationException) {
        throw ApiException(ApiErrorCode.INVALID_JSON, "Request body must be valid JSON.")
    } catch (_: IllegalArgumentException) {
        throw ApiException(ApiErrorCode.INVALID_JSON, "Request body must be a JSON object.")
    }
}

/**
 * Deterministik tanıma yanıtı. Gerçek ML Kit + Gemini multimodal görev paylaşımı
 * issue #3'ün kapsamıdır; buradaki sabit aday listesi kontratın (güven skoru,
 * düşük güven işareti, saklama politikası) doğrulanabilmesi içindir.
 */
private fun recognitionResponse(language: String): RecognizeResponse {
    val candidates = listOf(
        Triple("ing-tomato", "domates" to "tomato", "vegetable") to 0.94,
        Triple("ing-egg", "yumurta" to "egg", "dairy-eggs") to 0.88,
        Triple("ing-milk", "süt" to "milk", "dairy-eggs") to 0.71,
        Triple("ing-parsley", "maydanoz" to "parsley", "herb") to 0.42,
    ).map { (info, confidence) ->
        val (id, names, category) = info
        IngredientCandidate(
            ingredientId = id,
            displayName = if (language == "tr") names.first else names.second,
            rawName = names.second,
            category = category,
            confidence = confidence,
            lowConfidence = confidence < LOW_CONFIDENCE_THRESHOLD,
            source = "image",
            userVerified = false,
        )
    }
    return RecognizeResponse(
        candidates = candidates,
        // Görsel sunucuda saklanmaz; gizlilik beyanının tel üzerindeki karşılığı.
        imageRetention = "not-stored",
        schemaVersion = RECOGNITION_SCHEMA_VERSION,
        generatedAt = Instant.now().toString(),
    )
}
