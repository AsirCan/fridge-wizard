package com.fridgewizard.backend

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import com.fridgewizard.backend.contract.AuthNonceResponse
import com.fridgewizard.backend.contract.AuthTokenRequest
import com.fridgewizard.backend.contract.AuthTokenResponse
import com.fridgewizard.backend.contract.GenerateRecipeRequest
import com.fridgewizard.backend.contract.HealthResponse
import com.fridgewizard.backend.contract.RecognizeRequest
import com.fridgewizard.backend.contract.ImportRecipeRequest
import com.fridgewizard.backend.contract.ImportedRecipeResponse
import com.fridgewizard.backend.contract.ReportRequest
import com.fridgewizard.backend.contract.ReportResponse
import com.fridgewizard.backend.importer.RecipeImporter
import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.recipe.RecipeGenerator
import com.fridgewizard.backend.recognition.IngredientRecognizer
import com.fridgewizard.backend.recognition.RecognitionOutcome
import com.fridgewizard.backend.recognition.RecognitionOutcomeReporter
import com.fridgewizard.backend.recognition.RecognitionRequest
import com.fridgewizard.backend.report.ContentReportRecorder
import com.fridgewizard.backend.report.ContentReportStore
import com.fridgewizard.backend.report.InMemoryContentReportStore
import com.fridgewizard.backend.security.AccountQuota
import com.fridgewizard.backend.security.AuthCredentials
import com.fridgewizard.backend.security.AuthNonceService
import com.fridgewizard.backend.security.ClientAddressResolver
import com.fridgewizard.backend.security.ClientAuthenticator
import com.fridgewizard.backend.security.ClientIdentity
import com.fridgewizard.backend.security.InMemoryRateLimiter
import com.fridgewizard.backend.security.RateLimiter
import com.fridgewizard.backend.security.TokenIssuer
import com.fridgewizard.backend.validation.RecipeRequestValidator
import com.fridgewizard.backend.validation.ReportRequestValidator
import com.fridgewizard.shared.contract.ReportRequestLimits
import com.fridgewizard.shared.contract.ValidationCode
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.contentLength
import io.ktor.server.request.contentType
import io.ktor.server.request.receiveStream
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Duration

private const val MAX_JSON_BODY_BYTES = 100 * 1024

/**
 * [ReportRequestLimits] metin tavanlarının toplam karakter sayısı.
 * Türkçe (2 bayt) ve çok baytlı (en fazla 3 bayt / UTF-16 birim) UTF-8
 * içerik + JSON anahtar/biçimlendirme yükü 413'e düşmesin diye
 * [MAX_REPORT_BODY_BYTES] doğrudan bu tavandan türetilir.
 */
private const val MAX_REPORT_TEXT_CHARS =
    ReportRequestLimits.MAX_COMMENT_LENGTH +
        (ReportRequestLimits.MAX_VERSION_LENGTH * 2) +
        ReportRequestLimits.MAX_RECIPE_TITLE_LENGTH +
        ReportRequestLimits.MAX_RECIPE_DESCRIPTION_LENGTH +
        ReportRequestLimits.MAX_RECIPE_INGREDIENTS * (
            ReportRequestLimits.MAX_RECIPE_INGREDIENT_NAME_LENGTH +
                ReportRequestLimits.MAX_RECIPE_UNIT_LENGTH
            ) +
        (ReportRequestLimits.MAX_RECIPE_STEPS * ReportRequestLimits.MAX_RECIPE_STEP_LENGTH) +
        (ReportRequestLimits.MAX_ALLERGEN_WARNINGS * ReportRequestLimits.MAX_ALLERGEN_WARNING_LENGTH)
private const val MAX_REPORT_BODY_BYTES = MAX_REPORT_TEXT_CHARS * 3 + 8 * 1024
private const val MAX_IMAGE_BYTES = 4 * 1024 * 1024

/** Gövde okuma parça boyutu. */
private const val READ_CHUNK_BYTES = 8 * 1024

/**
 * Sınırı aşan gövdede boşa okunacak en fazla bayt. Boşaltma istemcinin 413'ü
 * okuyabilmesi içindir; sınırsız olması sınırın kendisini anlamsız kılar.
 */
private const val MAX_DRAIN_BYTES = 1024 * 1024

private val bodyJson = Json { ignoreUnknownKeys = true }

fun Application.configureRouting(
    authenticator: ClientAuthenticator,
    rateLimiter: RateLimiter,
    recipeGenerator: RecipeGenerator,
    ingredientRecognizer: IngredientRecognizer,
    /**
     * Kısa ömürlü belirteç akışı (issue #1). `null` verildiğinde yalnız
     * paylaşılan anahtar modu çalışır ve `/auth/token` yayımlanmaz — QA
     * fikstürü ve mevcut kontrat testleri bu yolla kırılmadan koşar.
     */
    tokenIssuer: TokenIssuer? = null,
    /**
     * Google ile giriş nonce'u (issue #103). `null` verildiğinde
     * `/auth/nonce` yayımlanmaz; giriş yapılandırılmamış demektir.
     */
    nonceService: AuthNonceService? = null,
    /**
     * Tanıma sonucu dağılımını yayar (issue #108). Varsayılan örnek verilir:
     * ölçüm her dağıtımda açık olmalı, yoksa ön kapı kararı yine tahminle
     * verilir.
     */
    outcomeReporter: RecognitionOutcomeReporter = RecognitionOutcomeReporter(),
    /**
     * Uzun pencereli kota (issue #146, ADR-0022). `null` verildiğinde katman
     * kapalıdır ve kota bugünkü kısa pencereli davranışın aynısıdır — mevcut
     * testler ve QA fikstürü bu yolla kırılmadan koşar.
     */
    accountQuota: AccountQuota? = null,
    /**
     * Bağlantıdan tarif içe aktarma (issue #150, ADR-0023). `null` verildiğinde
     * uç nokta **yayımlanmaz**: sayfa indirme yeteneği yapılandırılmamış bir
     * dağıtımda açık durmamalı.
     */
    recipeImporter: RecipeImporter? = null,
    /**
     * Adres bazlı kaba fren (denetim bulgusu K3). Çağıran kotasından
     * ([rateLimiter]) **ayrı** bir sınırlayıcı: bir mobil operatörün NAT'ı
     * arkasında yüzlerce kullanıcı tek adresi paylaşır ve ikisi aynı sınırı
     * kullansaydı o kullanıcılar birlikte dakikada 30 istekle kalırdı.
     *
     * Varsayılan [rateLimiter]: ayrı bir sınır verilmeyen testler ve QA
     * fikstürü bugünkü davranışla koşar.
     */
    ipRateLimiter: RateLimiter = rateLimiter,
    /** Adres kotasının anahtarı; vekil arkasında `X-Forwarded-For`'dan okunur (K3). */
    clientAddressResolver: ClientAddressResolver = ClientAddressResolver.DIRECT,
    /**
     * Servis genelinde günlük model çağrısı tavanı (denetim bulgusu K6).
     * Doğrulamadan **sonra**, model çağrısından hemen önce düşülür: geçersiz
     * bir istek tavandan yemez.
     */
    llmBudget: RateLimiter? = null,
    /**
     * Play Integrity belirtecini sunucuya bağlayan tek kullanımlık nonce
     * (denetim bulgusu K6). `null` verildiğinde `/api/v1/auth/integrity-nonce`
     * yayımlanmaz; mevcut testler ve paylaşılan anahtar modu kırılmadan koşar.
     */
    integrityNonceService: AuthNonceService? = null,
    /**
     * AI içerik bildirimlerinin kısa ömürlü anonim deposu (issue #235, ADR-0025).
     */
    contentReportStore: ContentReportStore = InMemoryContentReportStore(),
    /**
     * Bildirim uç noktası için kurulum başına saatlik kötüye kullanım sınırı
     * (varsayılan 10 istek / saat, issue #235).
     */
    reportRateLimiter: RateLimiter = InMemoryRateLimiter(
        ReportRequestLimits.MAX_REPORTS_PER_HOUR,
        Duration.ofHours(1),
    ),
    /**
     * Bildirim uç noktası için IP başına saatlik ek kötüye kullanım sınırı
     * (varsayılan 30 istek / saat, issue #235). Oturumsuz istemcilerin her
     * belirteç takasında yeni kimlik alarak kurulum sınırını aşmasını engeller;
     * IP yalnız istek anında HMAC'li sayaç anahtarı olarak kullanılır, kayda yazılmaz.
     */
    reportIpRateLimiter: RateLimiter = InMemoryRateLimiter(
        ReportRequestLimits.MAX_REPORTS_PER_HOUR_PER_IP,
        Duration.ofHours(1),
    ),
) {
    val contentReportRecorder = ContentReportRecorder(contentReportStore)
    routing {
        get("/health") {
            call.respond(
                HealthResponse(
                    status = "ok",
                    service = "fridge-wizard-bff",
                    schemaVersion = DeterministicRecipeGenerator.SCHEMA_VERSION,
                    quotaMode = rateLimiter.mode().wireValue,
                ),
            )
        }

        if (tokenIssuer != null) {
            /**
             * Bütünlük belirtecini kısa ömürlü erişim belirteciyle takas eder.
             *
             * Kota **kimlik doğrulamadan önce** adres bazında uygulanır: aksi
             * halde bu uç nokta, bütünlük doğrulamasını (ve dolayısıyla Play
             * Integrity kotasını) sınırsız zorlamak için kullanılabilirdi.
             */
            post("/api/v1/auth/token") {
                ipRateLimiter.enforce(call.addressKey(clientAddressResolver))
                val body = call.receiveJson<AuthTokenRequest>(MAX_JSON_BODY_BYTES)
                val integrityToken = body.integrityToken
                if (integrityToken.isNullOrBlank()) {
                    throw ApiException(
                        ApiErrorCode.INTEGRITY_VERIFICATION_FAILED,
                        "integrityToken is required.",
                    )
                }
                val issued = tokenIssuer.issue(
                    integrityToken = integrityToken,
                    googleIdToken = body.googleIdToken,
                    nonce = body.nonce,
                )
                call.respond(
                    AuthTokenResponse(
                        accessToken = issued.token,
                        expiresInSeconds = issued.expiresInSeconds,
                    ),
                )
            }

            /**
             * Google ile giriş için tek kullanımlık nonce üretir (issue #103).
             *
             * Kota burada da **kimlik doğrulamadan önce** adres bazında
             * uygulanır: `/auth/token` ile birebir aynı gerekçe. Nonce üretimi
             * ucuz olsa da korumasız bir uç nokta, giriş akışının ilk adımını
             * bedava bir yüzeye çevirirdi.
             */
            if (nonceService != null) {
                post("/api/v1/auth/nonce") {
                    ipRateLimiter.enforce(call.addressKey(clientAddressResolver))
                    val issued = nonceService.issue()
                    call.respond(
                        AuthNonceResponse(
                            nonce = issued.value,
                            expiresInSeconds = issued.expiresInSeconds,
                        ),
                    )
                }
            }

            /**
             * Play Integrity belirtecini sunucuya bağlayan tek kullanımlık nonce
             * üretir (denetim bulgusu K6).
             *
             * Kota `/api/v1/auth/nonce` ile aynı şekilde **kimlik doğrulamadan
             * önce** adres bazında uygulanır: aksi halde uç nokta sınırsız
             * zorlanabilirdi.
             */
            if (integrityNonceService != null) {
                post("/api/v1/auth/integrity-nonce") {
                    ipRateLimiter.enforce(call.addressKey(clientAddressResolver))
                    val issued = integrityNonceService.issue()
                    call.respond(
                        AuthNonceResponse(
                            nonce = issued.value,
                            expiresInSeconds = issued.expiresInSeconds,
                        ),
                    )
                }
            }
        }

        post("/api/v1/recipes/generate") {
            call.guard(authenticator, rateLimiter, accountQuota, ipRateLimiter, clientAddressResolver)
            val body = call.receiveJson<GenerateRecipeRequest>(MAX_JSON_BODY_BYTES)
            val validated = RecipeRequestValidator.validate(body)
            // 400'ler 422'den önce: hata kodu önceliği kontratın parçası.
            RecipeRequestValidator.assertContentAllowed(validated)
            llmBudget?.enforceLlmBudget()
            call.respond(recipeGenerator.generate(validated))
        }


        if (recipeImporter != null) {
            /**
             * Bağlantıdan tarif içe aktarır (issue #150, ADR-0023).
             *
             * `guard()` **ilk satırda**: bu uç nokta dışarıya istek yapan tek
             * uç nokta ve kotasız bırakılırsa sunucu, isteyenin isteğini
             * taşıyan bir vekile döner (ADR-0023 Karar 1'in gerekçesi).
             *
             * Reddin nedeni tek kodla dönüyor; hangi kuralın ısırdığını
             * söylemek iç ağ hakkında bilgi sızdırırdı (Karar 2).
             */
            post("/api/v1/recipes/import") {
                call.guard(authenticator, rateLimiter, accountQuota, ipRateLimiter, clientAddressResolver)
                val body = call.receiveJson<ImportRecipeRequest>(MAX_JSON_BODY_BYTES)
                val url = body.url?.trim()
                if (url.isNullOrEmpty()) {
                    throw ApiException(
                        ValidationCode.INVALID_IMPORT_URL.name,
                        HttpStatusCode.BadRequest,
                        "url is required.",
                    )
                }

                when (val result = recipeImporter.import(url)) {
                    is RecipeImporter.Result.Imported -> call.respond(
                        ImportedRecipeResponse(
                            title = result.recipe.title,
                            sourceUrl = result.sourceUrl,
                            description = result.recipe.description,
                            imageUrl = result.recipe.imageUrl,
                            servings = result.recipe.servings,
                            prepTimeMinutes = result.recipe.prepTimeMinutes,
                            cookTimeMinutes = result.recipe.cookTimeMinutes,
                            totalTimeMinutes = result.recipe.totalTimeMinutes,
                            ingredients = result.recipe.ingredients,
                            steps = result.recipe.steps,
                        ),
                    )

                    RecipeImporter.Result.RejectedUrl -> throw ApiException(
                        ValidationCode.INVALID_IMPORT_URL.name,
                        HttpStatusCode.BadRequest,
                        "This link is not supported.",
                    )

                    RecipeImporter.Result.NoRecipe -> throw ApiException(
                        ValidationCode.NO_RECIPE_FOUND.name,
                        HttpStatusCode.UnprocessableEntity,
                        "No structured recipe data found on this page.",
                    )

                    // Sayfa hiç okunamadı; "sayfada tarif yok" demek yalan
                    // olurdu (issue #150). Durum yine 422: istek geçerliydi,
                    // yerine getiremedik — istemci ayrımı **koda** göre yapıyor.
                    is RecipeImporter.Result.Unreachable -> {
                        val (code, message) = when (result.reason) {
                            RecipeImporter.Result.Reason.REFUSED ->
                                ValidationCode.IMPORT_REFUSED_BY_SITE to
                                    "The site refused the request."
                            RecipeImporter.Result.Reason.NOT_FOUND ->
                                ValidationCode.IMPORT_PAGE_NOT_FOUND to
                                    "The page was not found."
                            RecipeImporter.Result.Reason.SITE_ERROR ->
                                ValidationCode.IMPORT_SITE_ERROR to
                                    "The site returned an error."
                        }
                        throw ApiException(code.name, HttpStatusCode.UnprocessableEntity, message)
                    }
                }
            }
        }
        post("/api/v1/ingredients/recognize") {
            call.guard(authenticator, rateLimiter, accountQuota, ipRateLimiter, clientAddressResolver)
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
            llmBudget?.enforceLlmBudget()
            val response =
                ingredientRecognizer.recognize(RecognitionRequest(imageBase64 = image, language = language))
            // Sonuç dağılımı ölçülmeden cihaz üstü ön kapı kararı verilemez
            // (issue #108). Yalnız sonuç etiketi ve aday sayısı yazılır;
            // görsel, malzeme adı ve güven skoru loglanmaz.
            outcomeReporter.report(
                RecognitionOutcome.fromWire(response.outcome),
                response.candidates.size,
            )
            call.respond(response)
        }

        /**
         * AI ile üretilen bir tarifi uygulamadan çıkmadan bildirme ucu
         * (issue #235, ADR-0025).
         *
         * Mevcut kimlik doğrulamadan geçer; kurulum başına (saatte 10) ve ek
         * olarak IP başına (saatte 30) bildirim sınırını uygular. [ClientIdentity]
         * ve IP adresi yalnızca istek anında HMAC'li hız sınırı anahtarı için
         * kullanılır, bildirim kaydına **yazılmaz**. Günlük tarif kotası
         * ([accountQuota]) ve LLM bütçesi bu uca uygulanmaz: kotasını dolduran
         * kullanıcı az önce ürettiği sorunlu tarifi yine bildirebilmeli.
         */
        post("/api/v1/reports") {
            val identity = call.guard(
                authenticator = authenticator,
                rateLimiter = rateLimiter,
                accountQuota = null,
                ipRateLimiter = ipRateLimiter,
                clientAddressResolver = clientAddressResolver,
            )
            reportRateLimiter.enforce("$REPORT_RATE_LIMIT_PREFIX${identity.id}")
            reportIpRateLimiter.enforce("$REPORT_IP_RATE_LIMIT_PREFIX${call.addressKey(clientAddressResolver)}")
            val body = call.receiveJson<ReportRequest>(MAX_REPORT_BODY_BYTES)
            val validated = ReportRequestValidator.validate(body)
            val reportId = contentReportRecorder.record(validated)
            call.respond(
                HttpStatusCode.Accepted,
                ReportResponse(reportId = reportId, status = ReportResponse.STATUS_ACCEPTED),
            )
        }
    }
}

/** Günlük tavanın tek sayacı: tavan kişi başı değil, servis geneli. */
private const val LLM_BUDGET_KEY = "global:llm-daily"

/** Bildirim hız sınırının paylaşılan depodaki anahtar ad alanları. */
private const val REPORT_RATE_LIMIT_PREFIX = "report:"
private const val REPORT_IP_RATE_LIMIT_PREFIX = "report-ip:"

private val BASE64_PATTERN = Regex("""[A-Za-z0-9+/=\r\n]+""")

/**
 * Kota + kimlik doğrulama; her korumalı rotanın ilk adımı.
 *
 * Kota **kimlik doğrulamadan önce** çağıran adresi için uygulanır: aksi halde
 * geçersiz anahtarla gelen istekler hiç sayılmaz ve paylaşılan anahtar
 * sınırsız deneme-yanılma ile aranabilir (kimliksiz istek seli de aynı şekilde
 * ücretsiz kalır). Anahtar geçerliyse çağıran kotası ayrıca uygulanır.
 *
 * Üçüncü katman **yalnız giriş yapmış çağırana** işler: uzun pencereli kota
 * kalıcı bir kimlik ister ve cihaz kimliği her belirteç takasında değişir
 * (issue #146). Kapı [AccountQuota]'nın içindedir; burada koşulsuz çağrılır.
 */
private suspend fun ApplicationCall.guard(
    authenticator: ClientAuthenticator,
    rateLimiter: RateLimiter,
    accountQuota: AccountQuota?,
    ipRateLimiter: RateLimiter,
    clientAddressResolver: ClientAddressResolver,
): ClientIdentity {
    ipRateLimiter.enforce(addressKey(clientAddressResolver))
    val identity = authenticator.authenticate(
        AuthCredentials(
            apiKey = request.headers["X-API-Key"],
            bearerToken = request.headers["Authorization"]?.removePrefixIgnoreCase("Bearer "),
        ),
    )
    rateLimiter.enforce(identity.id)
    accountQuota?.enforce(identity)
    return identity
}

/**
 * Adres kotasının anahtarı (denetim bulgusu K3).
 *
 * `request.local` bilinçli: forwarded-header eklentisi kurulu değil ve
 * `origin` ile aynı değeri verir, ama `local` adını okuyana "bu, başlıklardan
 * değil TCP bağlantısından" der. Başlığa ne kadar güvenileceği yalnız
 * [ClientAddressResolver]'ın kararıdır.
 */
private fun ApplicationCall.addressKey(resolver: ClientAddressResolver): String =
    "ip:" + resolver.resolve(
        peerAddress = request.local.remoteAddress,
        forwardedFor = request.headers.getAll(ClientAddressResolver.FORWARDED_FOR_HEADER).orEmpty(),
    )

private fun String.removePrefixIgnoreCase(prefix: String): String? =
    if (startsWith(prefix, ignoreCase = true)) substring(prefix.length).trim() else null

internal suspend fun RateLimiter.enforce(clientId: String) {
    checkRetryAfterSeconds(clientId)?.let { retryAfter ->
        throw ApiException(
            ApiErrorCode.RATE_LIMITED,
            "Rate limit exceeded. Retry after $retryAfter seconds.",
            retryAfterSeconds = retryAfter,
        )
    }
}

/**
 * Servis genelindeki günlük model çağrısı tavanını uygular (issue #232).
 *
 * Çağıran bazlı hız sınırından ([enforce]) ve hesap kotasından
 * ([AccountQuota.enforce]) ayrı bir hata kodu
 * ([ApiErrorCode.SERVICE_CAPACITY_EXHAUSTED]) döner: tavan kişi başı değil
 * servis genelidir ve gün sonuna kadar doludur; istemci bu kodda otomatik
 * yeniden deneme yapmaz ve kullanıcıya "çok hızlı gidiyorsun" yerine servisin
 * bugünlük yoğun olduğunu söyler. HTTP 429 ve `Retry-After` başlığı geriye
 * uyumluluk için korunur.
 */
internal suspend fun RateLimiter.enforceLlmBudget() {
    checkRetryAfterSeconds(LLM_BUDGET_KEY)?.let { retryAfter ->
        throw ApiException(
            ApiErrorCode.SERVICE_CAPACITY_EXHAUSTED,
            "Daily service capacity exhausted. Retry after $retryAfter seconds.",
            retryAfterSeconds = retryAfter,
        )
    }
}

/**
 * Uzun pencereli hesap kotasını uygular (issue #146).
 *
 * Hata kodu bilerek `RATE_LIMITED`: istemci bugün 429'u zaten yeniden deneme
 * ve `Retry-After` ile ele alıyor, yeni bir kod istemci değişikliği ve kontrat
 * güncellemesi gerektirirdi. "Günlük kotan doldu" ile "çok hızlı gidiyorsun"
 * ayrımının kullanıcıya **görünmesi** gerektiğinde ayrı kod #107 ile gelir —
 * o iş ücretsiz katmanı zaten kullanıcıya anlatmak zorunda.
 */
internal suspend fun AccountQuota.enforce(identity: ClientIdentity) {
    retryAfterSecondsFor(identity)?.let { retryAfter ->
        throw ApiException(
            ApiErrorCode.RATE_LIMITED,
            "Account quota exceeded. Retry after $retryAfter seconds.",
            retryAfterSeconds = retryAfter,
        )
    }
}

/**
 * Gövdeyi okur ve çözümler.
 *
 * Gövde parça parça ve sınırla okunur: tüm gövdeyi belleğe alıp sonra boyuta
 * bakmak, sunucunun istemcinin gönderdiği kadar bellek ayırması demektir
 * (sınırsız gövdeyle bellek tükenmesi). Sınır aşımı bağlantı koparmadan 413 ile
 * yanıtlanır (QA koşusu №2 bulgusu — koparılan bağlantı istemcide "connection
 * aborted" üretiyordu).
 */
private suspend inline fun <reified T> ApplicationCall.receiveJson(limitBytes: Int): T {
    val contentType = request.contentType().withoutParameters()
    if (contentType != ContentType.Application.Json) {
        throw ApiException(ApiErrorCode.UNSUPPORTED_MEDIA_TYPE, "Content-Type must be application/json.")
    }
    val raw = receiveTextWithinLimit(limitBytes)
    return try {
        bodyJson.decodeFromString<T>(raw)
    } catch (_: SerializationException) {
        throw ApiException(ApiErrorCode.INVALID_JSON, "Request body must be valid JSON.")
    } catch (_: IllegalArgumentException) {
        throw ApiException(ApiErrorCode.INVALID_JSON, "Request body must be a JSON object.")
    }
}

/**
 * Gövdeyi en fazla [limitBytes] bayt tamponlayarak okur; sınır aşılırsa kalan
 * gövde (sınırlı miktarda) boşaltılır ve 413 fırlatılır.
 */
private suspend fun ApplicationCall.receiveTextWithinLimit(limitBytes: Int): String {
    // Bildirilen boyut zaten sınırın üstündeyse gövde hiç okunmaz.
    val declaredLength = request.contentLength()
    if (declaredLength != null && declaredLength > limitBytes) {
        throw ApiException(ApiErrorCode.PAYLOAD_TOO_LARGE, "Request body exceeds the allowed size.")
    }
    val stream = receiveStream()
    return withContext(Dispatchers.IO) {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(READ_CHUNK_BYTES)
        while (true) {
            val read = stream.read(chunk)
            if (read < 0) break
            if (buffer.size() + read > limitBytes) {
                stream.drain()
                throw ApiException(ApiErrorCode.PAYLOAD_TOO_LARGE, "Request body exceeds the allowed size.")
            }
            buffer.write(chunk, 0, read)
        }
        buffer.toString(Charsets.UTF_8.name())
    }
}

/** Kalan gövdeyi sınırlı miktarda okuyup atar. */
private fun InputStream.drain() {
    val chunk = ByteArray(READ_CHUNK_BYTES)
    var drained = 0
    while (drained < MAX_DRAIN_BYTES) {
        val read = read(chunk)
        if (read < 0) break
        drained += read
    }
}
