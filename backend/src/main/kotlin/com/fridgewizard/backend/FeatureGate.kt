package com.fridgewizard.backend

import com.fridgewizard.backend.contract.ApiErrorCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.path
import io.ktor.util.AttributeKey
import org.slf4j.LoggerFactory
import org.slf4j.MDC

/** İstemcinin Android `versionCode` tamsayısını taşıdığı istek başlığı (issue #237). */
const val APP_VERSION_HEADER = "X-App-Version"

/**
 * Sürüm kapısı veya kill switch reddi durumunda erişim logunun 5xx/hata
 * alarmlarından ayrıştırılabilmesi için çağrı üzerinde taşınan hata kodu.
 */
val GateRejectionCodeKey: AttributeKey<String> = AttributeKey("FridgeWizardGateRejectionCode")

/**
 * Kill switch (`DISABLED_FEATURES`) ile kapatılabilen özellik uçları (issue #237).
 *
 * Her değer tel/ortam değişkeni üzerindeki kanonik adıyla ([wireName]) ve
 * `Routing.kt` içindeki kanonik uç yoluyla ([routePath]) eşlenir.
 */
enum class Feature(
    val wireName: String,
    val routePath: String,
) {
    RECIPES_GENERATE("recipes_generate", "/api/v1/recipes/generate"),
    RECIPES_IMPORT("recipes_import", "/api/v1/recipes/import"),
    INGREDIENTS_RECOGNIZE("ingredients_recognize", "/api/v1/ingredients/recognize"),
    REPORTS("reports", "/api/v1/reports"),
    ;

    companion object {
        private val byWireName: Map<String, Feature> = entries.associateBy { it.wireName }
        private val byRoutePath: Map<String, Feature> = entries.associateBy { it.routePath }

        fun fromWireName(raw: String): Feature? = byWireName[raw]

        fun fromRoutePath(path: String): Feature? = byRoutePath[path]
    }
}

/**
 * Zorunlu güncelleme kapısı (`MIN_SUPPORTED_VERSION_CODE`) ve özellik bazlı
 * kill switch (`DISABLED_FEATURES`) yapılandırma, ayrıştırma ve gözlemlenebilirlik
 * yardımcıları (issue #237).
 *
 * Geçersiz yapılandırma değerleri sessizce "kapı kapalı" sayılmaz; başlangıçta
 * `IllegalStateException` ile fail-fast durur. Böylece bir yazım hatası eski
 * istemcilerin kapıdan sızmasına ya da yanlış özelliğin açık kalmasına yol açmaz.
 */
object FeatureGate {

    private val logger = LoggerFactory.getLogger("com.fridgewizard.backend.gate")

    private const val MAX_APP_VERSION_LOG_LENGTH = 10

    private const val MDC_REQUEST_ID = "requestId"
    private const val MDC_GATE_EVENT = "gateEvent"
    private const val MDC_ERROR_CODE = "errorCode"
    private const val MDC_FEATURE = "feature"
    private const val MDC_PATH = "path"
    private const val MDC_APP_VERSION = "appVersion"
    private const val MDC_MIN_SUPPORTED_VERSION = "minSupportedVersion"

    const val EVENT_UPGRADE_REQUIRED = "upgrade_required"
    const val EVENT_FEATURE_DISABLED = "feature_disabled"

    /**
     * `MIN_SUPPORTED_VERSION_CODE` ortam değişkenini ayrıştırır.
     *
     * Yok/boş → `null` (kapı kapalı). Doluysa `>= 1` tam sayı olmalıdır;
     * aksi halde başlangıçta fail-fast.
     */
    fun parseMinSupportedVersionCode(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val parsed = trimmed.toIntOrNull()
        check(parsed != null && parsed >= 1) {
            "MIN_SUPPORTED_VERSION_CODE pozitif bir tam sayı (>= 1) olmalıdır (gelen: '$raw')."
        }
        return parsed
    }

    /**
     * `DISABLED_FEATURES` ortam değişkenini ayrıştırır.
     *
     * Virgülle ayrılmış, kenar boşlukları kırpılmış kanonik özellik adları
     * beklenir. Bilinmeyen her ad fail-fast ile reddedilir.
     *
     * AI içerik bildirimi politikası (ADR-0025): `reports` yalnız hem
     * `recipes_generate` hem `ingredients_recognize` kapalıyken kapatılabilir;
     * AI üretimi açıkken bildirim ucunun tek başına kapatılmasına izin verilmez.
     */
    fun parseDisabledFeatures(raw: String?): Set<Feature> {
        if (raw.isNullOrBlank()) return emptySet()
        val allowedNames = Feature.entries.joinToString(", ") { it.wireName }
        val disabled = linkedSetOf<Feature>()
        for (part in raw.split(',')) {
            val token = part.trim()
            if (token.isEmpty()) continue
            val feature = Feature.fromWireName(token)
            checkNotNull(feature) {
                "DISABLED_FEATURES bilinmeyen özellik adı içeriyor: '$token' " +
                    "(geçerli adlar: $allowedNames)."
            }
            disabled.add(feature)
        }
        validateDisabledFeatures(disabled)
        return disabled
    }

    /**
     * Doğrudan modüle geçirilen yapılandırma değerlerinin de aynı değişmezlere
     * uyduğunu doğrular (derinlemesine savunma).
     */
    fun validateConfig(minSupportedVersionCode: Int?, disabledFeatures: Set<Feature>) {
        if (minSupportedVersionCode != null) {
            check(minSupportedVersionCode >= 1) {
                "MIN_SUPPORTED_VERSION_CODE pozitif bir tam sayı (>= 1) olmalıdır " +
                    "(gelen: $minSupportedVersionCode)."
            }
        }
        validateDisabledFeatures(disabledFeatures)
    }

    private fun validateDisabledFeatures(disabled: Set<Feature>) {
        if (Feature.REPORTS in disabled) {
            check(
                Feature.RECIPES_GENERATE in disabled &&
                    Feature.INGREDIENTS_RECOGNIZE in disabled,
            ) {
                "DISABLED_FEATURES içinde 'reports' yalnız 'recipes_generate' ve " +
                    "'ingredients_recognize' da kapalıyken kapatılabilir " +
                    "(AI içerik bildirimi ADR-0025 politikası)."
            }
        }
    }

    /**
     * `X-App-Version` istek başlıklarını ayrıştırır.
     *
     * Başlık yoksa, birden fazlaysa, boşsa, yalnızca ASCII rakamlardan
     * oluşmuyorsa ya da `<= 0` ise `null` döner.
     */
    fun parseRequestAppVersion(headerValues: List<String>?): Int? {
        if (headerValues == null || headerValues.size != 1) return null
        val trimmed = headerValues[0].trim()
        if (trimmed.isEmpty() || !trimmed.all { it in '0'..'9' }) return null
        val parsed = trimmed.toIntOrNull() ?: return null
        return parsed.takeIf { it >= 1 }
    }

    /**
     * `X-App-Version` başlığını log/MDC için güvenli hâle getirir: yalnızca
     * ASCII rakamlar kalır ve en fazla [MAX_APP_VERSION_LOG_LENGTH] (10)
     * karakterle sınırlanır. Log enjeksiyonunu engeller.
     */
    fun sanitizeAppVersionForLog(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.filter { it in '0'..'9' }.take(MAX_APP_VERSION_LOG_LENGTH)
        return cleaned.ifEmpty { null }
    }

    /**
     * 426 `UPGRADE_REQUIRED` reddi için ayrı, tanınabilir yapısal olay logu
     * bırakır ve çağrıya ret kodunu işaretler.
     */
    fun recordUpgradeRequired(call: ApplicationCall, minSupportedVersion: Int) {
        val code = ApiErrorCode.UPGRADE_REQUIRED.name
        call.attributes.put(GateRejectionCodeKey, code)
        val path = call.request.path()
        val appVersion = sanitizeAppVersionForLog(call.request.headers[APP_VERSION_HEADER]) ?: "-"

        MDC.put(MDC_REQUEST_ID, call.requestId())
        MDC.put(MDC_GATE_EVENT, EVENT_UPGRADE_REQUIRED)
        MDC.put(MDC_ERROR_CODE, code)
        MDC.put(MDC_PATH, path)
        MDC.put(MDC_APP_VERSION, appVersion)
        MDC.put(MDC_MIN_SUPPORTED_VERSION, minSupportedVersion.toString())
        try {
            logger.info(
                "Sürüm kapısı reddi: event=$EVENT_UPGRADE_REQUIRED code=$code " +
                    "path=$path appVersion=$appVersion minSupportedVersion=$minSupportedVersion",
            )
        } finally {
            listOf(
                MDC_REQUEST_ID,
                MDC_GATE_EVENT,
                MDC_ERROR_CODE,
                MDC_PATH,
                MDC_APP_VERSION,
                MDC_MIN_SUPPORTED_VERSION,
            ).forEach(MDC::remove)
        }
    }

    /**
     * 503 `FEATURE_DISABLED` reddi için ayrı, tanınabilir yapısal olay logu
     * bırakır ve çağrıya ret kodunu işaretler.
     *
     * Bilerek `INFO` düzeyindedir ve `gateEvent=feature_disabled` /
     * `errorCode=FEATURE_DISABLED` alanlarıyla gerçek 5xx alarmlarından
     * ayrıştırılabilir.
     */
    fun recordFeatureDisabled(call: ApplicationCall, feature: Feature) {
        val code = ApiErrorCode.FEATURE_DISABLED.name
        call.attributes.put(GateRejectionCodeKey, code)
        val path = call.request.path()
        val appVersion = sanitizeAppVersionForLog(call.request.headers[APP_VERSION_HEADER]) ?: "-"

        MDC.put(MDC_REQUEST_ID, call.requestId())
        MDC.put(MDC_GATE_EVENT, EVENT_FEATURE_DISABLED)
        MDC.put(MDC_ERROR_CODE, code)
        MDC.put(MDC_FEATURE, feature.wireName)
        MDC.put(MDC_PATH, path)
        MDC.put(MDC_APP_VERSION, appVersion)
        try {
            logger.info(
                "Özellik anahtarı reddi: event=$EVENT_FEATURE_DISABLED code=$code " +
                    "feature=${feature.wireName} path=$path appVersion=$appVersion",
            )
        } finally {
            listOf(
                MDC_REQUEST_ID,
                MDC_GATE_EVENT,
                MDC_ERROR_CODE,
                MDC_FEATURE,
                MDC_PATH,
                MDC_APP_VERSION,
            ).forEach(MDC::remove)
        }
    }
}
