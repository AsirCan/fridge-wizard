package com.fridgewizard.backend.report

import com.fridgewizard.backend.redis.RedisClient
import com.fridgewizard.backend.redis.RedisCommandException
import com.fridgewizard.backend.redis.RedisUnavailableException
import com.fridgewizard.backend.validation.ValidatedContentReport
import com.fridgewizard.shared.contract.ReportRequestLimits
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * Redis'te veya bellek içi yedekte saklanan anonim içerik bildirimi
 * (issue #235, ADR-0025).
 *
 * Yapısal güvence: kullanıcı kimliği (`subject`, `accountId`, `deviceId`, IP)
 * ve kullanıcı girdisi (buzdolabı malzemeleri, alerjen profili, diyet/mutfak
 * tercihleri) için bu tipte hiçbir alan yoktur.
 */
@Serializable
data class StoredContentReport(
    val reportId: String,
    val reportedAt: String,
    val reason: String,
    val comment: String? = null,
    val promptVersion: String,
    val schemaVersion: String,
    val language: String,
    val recipe: StoredReportedRecipe,
)

@Serializable
data class StoredReportedRecipe(
    val title: String,
    val description: String,
    val ingredients: List<StoredReportedIngredient>,
    val steps: List<String>,
    val allergenWarnings: List<String>,
)

@Serializable
data class StoredReportedIngredient(
    val name: String,
    val quantity: Double? = null,
    val unit: String? = null,
)

/**
 * Anonim AI içerik bildirimlerinin kısa ömürlü deposu (issue #235, ADR-0025).
 */
interface ContentReportStore {

    /** Bildirimi en fazla [ttl] süreyle saklar. */
    suspend fun save(report: StoredContentReport, ttl: Duration = DEFAULT_TTL)

    /** Varsa açık ağ kaynaklarını serbest bırakır. */
    fun close() {}

    companion object {
        /** Gizlilik politikasıyla sabitlenen saklama süresi: 90 gün. */
        val DEFAULT_TTL: Duration = Duration.ofDays(ReportRequestLimits.RETENTION_DAYS.toLong())
    }
}

/**
 * Yerel geliştirme, testler ve Redis kesintisi için sınırlı bellek içi depo.
 *
 * Üst sınır ([maxEntries]) belleğin sınırsız büyümesini engeller; kapasite
 * dolduğunda en eski kayıt düşürülür.
 */
class InMemoryContentReportStore(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
) : ContentReportStore {

    init {
        require(maxEntries >= 1) { "maxEntries en az 1 olmalıdır (gelen: $maxEntries)." }
    }

    private val entries = ArrayDeque<StoredContentReport>(minOf(maxEntries, 64))

    override suspend fun save(report: StoredContentReport, ttl: Duration) {
        synchronized(entries) {
            if (entries.size >= maxEntries) {
                entries.removeFirst()
            }
            entries.addLast(report)
        }
    }

    /** Test ve teşhis için saklanan kayıtların anlık kopyası. */
    fun snapshot(): List<StoredContentReport> = synchronized(entries) { entries.toList() }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 500
    }
}

/**
 * Mevcut [RedisClient] (RESP2) üzerinde 90 gün TTL'li anonim bildirim deposu
 * (issue #235, ADR-0025).
 *
 * Her bildirim `fw:report:<reportId>` anahtarına `SET ... EX <saniye>` ile
 * yazılır ve proje sahibinin son kayıtları kronolojik okuyabilmesi için
 * `fw:reports:index` sıralı kümesine eklenir. Süresi dolan dizin üyeleri
 * yazma sırasında temizlenir ve dizin TTL'i yenilenir.
 *
 * Redis geçici olarak erişilemezse ADR-0018 Karar 2 ve `AuthNonceService`
 * kalıbı izlenir: istek 500'e düşürülmez, yüksek sesle loglanır ve varsa
 * [fallback] deposuna yazılır.
 */
class RedisContentReportStore(
    private val client: RedisClient,
    private val keyPrefix: String = DEFAULT_KEY_PREFIX,
    private val indexKey: String = DEFAULT_INDEX_KEY,
    private val fallback: ContentReportStore? = null,
    private val clock: () -> Instant = Instant::now,
    private val logger: Logger = LoggerFactory.getLogger(RedisContentReportStore::class.java),
) : ContentReportStore {

    override suspend fun save(report: StoredContentReport, ttl: Duration) {
        val ttlSeconds = ttl.seconds.coerceAtLeast(1L)
        val payload = reportJson.encodeToString(report)
        val nowMillis = clock().toEpochMilli()
        val cutoffMillis = (nowMillis - ttl.toMillis()).coerceAtLeast(0L)

        try {
            client.command("SET", "$keyPrefix${report.reportId}", payload, "EX", ttlSeconds.toString())
            // Dizin güncellemesi proje sahibinin en yeni bildirimleri listelemesi içindir.
            client.command("ZADD", indexKey, nowMillis.toString(), report.reportId)
            client.command("ZREMRANGEBYSCORE", indexKey, "-inf", cutoffMillis.toString())
            client.command("EXPIRE", indexKey, ttlSeconds.toString())
        } catch (cause: RedisUnavailableException) {
            handleRedisFailure(report, ttl, cause)
        } catch (cause: RedisCommandException) {
            handleRedisFailure(report, ttl, cause)
        }
    }

    override fun close() = client.close()

    private suspend fun handleRedisFailure(
        report: StoredContentReport,
        ttl: Duration,
        cause: Exception,
    ) {
        logger.error(
            "AI içerik bildirimi Redis'e yazılamadı (reportId={}, reason={}); yedeğe düşülüyor: {}",
            report.reportId,
            report.reason,
            cause::class.simpleName,
        )
        fallback?.save(report, ttl)
    }

    companion object {
        const val DEFAULT_KEY_PREFIX = "fw:report:"
        const val DEFAULT_INDEX_KEY = "fw:reports:index"

        internal val reportJson: Json = Json {
            encodeDefaults = true
            explicitNulls = false
        }
    }
}

/**
 * Doğrulanmış bildirimi anonim kayda dönüştürür, saklar ve yalnızca kişisel
 * veri içermeyen yapılandırılmış metaveri logu yayar (issue #235, ADR-0025).
 *
 * `comment`, tarif metni ve çağıran kimliği loglara **asla** yazılmaz
 * (`RequestLoggingTest` ve gizlilik politikası § 3.6).
 */
class ContentReportRecorder(
    private val store: ContentReportStore,
    private val clock: () -> Instant = Instant::now,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val logger: Logger = LoggerFactory.getLogger(ContentReportRecorder::class.java),
) {
    suspend fun record(validated: ValidatedContentReport): String {
        val reportId = idGenerator()
        val stored = StoredContentReport(
            reportId = reportId,
            reportedAt = clock().toString(),
            reason = validated.reason.name,
            comment = validated.comment,
            promptVersion = validated.promptVersion,
            schemaVersion = validated.schemaVersion,
            language = validated.language,
            recipe = StoredReportedRecipe(
                title = validated.recipe.title,
                description = validated.recipe.description,
                ingredients = validated.recipe.ingredients.map { ingredient ->
                    StoredReportedIngredient(
                        name = ingredient.name,
                        quantity = ingredient.quantity,
                        unit = ingredient.unit,
                    )
                },
                steps = validated.recipe.steps,
                allergenWarnings = validated.recipe.allergenWarnings,
            ),
        )

        store.save(stored)
        logMetadataOnly(stored)
        return reportId
    }

    private fun logMetadataOnly(report: StoredContentReport) {
        MDC.put(FIELD_REPORT_ID, report.reportId)
        MDC.put(FIELD_REASON, report.reason)
        MDC.put(FIELD_LANGUAGE, report.language)
        MDC.put(FIELD_PROMPT_VERSION, report.promptVersion)
        MDC.put(FIELD_SCHEMA_VERSION, report.schemaVersion)
        try {
            logger.info(
                "AI içerik bildirimi kaydedildi: reportId={} reason={} language={} promptVersion={} schemaVersion={}",
                report.reportId,
                report.reason,
                report.language,
                report.promptVersion,
                report.schemaVersion,
            )
        } finally {
            MDC_KEYS.forEach(MDC::remove)
        }
    }

    private companion object {
        const val FIELD_REPORT_ID = "contentReportId"
        const val FIELD_REASON = "contentReportReason"
        const val FIELD_LANGUAGE = "contentReportLanguage"
        const val FIELD_PROMPT_VERSION = "contentReportPromptVersion"
        const val FIELD_SCHEMA_VERSION = "contentReportSchemaVersion"

        val MDC_KEYS = listOf(
            FIELD_REPORT_ID,
            FIELD_REASON,
            FIELD_LANGUAGE,
            FIELD_PROMPT_VERSION,
            FIELD_SCHEMA_VERSION,
        )
    }
}
