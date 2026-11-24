package com.fridgewizard.backend

import com.fridgewizard.backend.security.ClientAddressResolver
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.hooks.ResponseSent
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.header
import io.ktor.util.AttributeKey
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import java.util.UUID

/** İstek kimliğinin çağrı içinde taşındığı anahtar. */
val RequestIdKey: AttributeKey<String> = AttributeKey("FridgeWizardRequestId")

/** Karşıdan gelen ve dışarı verilen istek kimliği başlığı. */
const val REQUEST_ID_HEADER = "X-Request-Id"

/**
 * Her isteğe bir kimlik atar (issue #1 — yapılandırılmış loglama).
 *
 * İstemci `X-Request-Id` gönderirse **saygı gösterilir**: bir hatanın istemci
 * ve sunucu loglarında aynı kimlikle bulunabilmesi, tek kişilik ekipte hata
 * ayıklamanın en ucuz aracıdır. Gönderilen değer sınırlandırılır ve
 * temizlenir; log alanına kontrol karakteri veya sınırsız metin enjekte
 * edilmesini engeller.
 *
 * Kimlik yanıt başlığına da yazılır; istemci kendi logunda aynı değeri tutar.
 */
val RequestContext = createApplicationPlugin(name = "RequestContext") {
    val logger = LoggerFactory.getLogger("com.fridgewizard.backend.access")

    onCall { call ->
        val requestId = call.request.headers[REQUEST_ID_HEADER].sanitizedOrNull()
            ?: UUID.randomUUID().toString()
        call.attributes.put(RequestIdKey, requestId)
        call.attributes.put(StartedAtKey, System.nanoTime())
        call.response.header(REQUEST_ID_HEADER, requestId)
    }

    /**
     * Erişim satırı yanıt gönderildikten **sonra** yazılır.
     *
     * Ktor'un `CallLogging.mdc { }` bloğu çağrı başında değerlendirilir; durum
     * kodu ve gecikme o anda henüz bilinmediği için MDC'ye boş düşerdi. p95
     * ölçümü `durationMs` alanına dayandığından bu alanın gerçekten dolması
     * bir gereklilik, tercih değil.
     */
    on(ResponseSent) { call ->
        val durationMs = call.attributes.getOrNull(StartedAtKey)
            ?.let { (System.nanoTime() - it) / NANOS_PER_MILLI }
            ?: 0L
        val method = call.request.httpMethod.value
        // `path()` bilinçli: `uri` sorgu dizesini de taşırdı ve orası kişisel
        // veri içerebilir (ROADMAP §8.2.5).
        val path = call.request.path()
        val status = call.response.status()?.value?.toString() ?: "-"
        // İsteğin kaç X-Forwarded-For girdisiyle geldiği — adreslerin kendisi
        // değil, yalnız sayısı (KVKK: adres kişisel veridir). Operatör ilk
        // Cloud Run dağıtımında TRUSTED_PROXY_HOPS değerini buradan doğrular:
        // resmî belgeler doğrudan run.app erişiminin başlık biçimini yazmıyor;
        // global external Application Load Balancer arkasında ise biçim
        // `[client-supplied,]CLIENT_IP,LB_IP` şeklindedir.
        val forwardedForCount = call.request.headers
            .getAll(ClientAddressResolver.FORWARDED_FOR_HEADER)
            .orEmpty()
            .asSequence()
            .flatMap { it.splitToSequence(',') }
            .count { it.isNotBlank() }
        // İstemci sürüm kodu (issue #237): yalnız ASCII rakamlar, en fazla 10
        // karakter. Kişisel veri değildir; sürüm dağılımı ve 426 izleme içindir.
        val appVersion = FeatureGate.sanitizeAppVersionForLog(call.request.headers[APP_VERSION_HEADER]) ?: "-"
        // Sürüm kapısı / kill switch reddi (426 / 503 FEATURE_DISABLED) erişim
        // logunda da işaretlenir; 5xx alarmları planlı 503'leri filtreleyebilir.
        val gateErrorCode = call.attributes.getOrNull(GateRejectionCodeKey)

        MDC.put("requestId", call.requestId())
        MDC.put("method", method)
        MDC.put("path", path)
        MDC.put("status", status)
        MDC.put("durationMs", durationMs.toString())
        MDC.put("forwardedForCount", forwardedForCount.toString())
        MDC.put("appVersion", appVersion)
        if (gateErrorCode != null) {
            MDC.put("errorCode", gateErrorCode)
        }
        try {
            logger.info("$method $path -> $status ($durationMs ms)")
        } finally {
            // Havuzdaki iş parçacığı bir sonraki isteğe kirli MDC ile geçmemeli.
            listOf(
                "requestId",
                "method",
                "path",
                "status",
                "durationMs",
                "forwardedForCount",
                "appVersion",
                "errorCode",
            ).forEach(MDC::remove)
        }
    }
}

private val StartedAtKey: AttributeKey<Long> = AttributeKey("FridgeWizardRequestStartedAt")
private const val NANOS_PER_MILLI = 1_000_000L

/** Çağrının istek kimliği; atanmamışsa `-`. */
fun ApplicationCall.requestId(): String = attributes.getOrNull(RequestIdKey) ?: "-"

/**
 * Dışarıdan gelen kimliği güvenli hale getirir: yalnız harf, rakam, tire ve
 * alt çizgi kalır ve uzunluk sınırlanır. Filtrelenmezse istemci, log satırına
 * satır sonu veya JSON kaçışı sokabilirdi.
 */
private fun String?.sanitizedOrNull(): String? {
    if (this.isNullOrBlank()) return null
    val cleaned = filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(MAX_REQUEST_ID_LENGTH)
    return cleaned.ifBlank { null }
}

private const val MAX_REQUEST_ID_LENGTH = 64
