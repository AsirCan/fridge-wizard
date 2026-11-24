package com.fridgewizard.backend

import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.recipe.LlmRecipeGenerator
import com.fridgewizard.backend.importer.RecipeImporter
import com.fridgewizard.backend.llm.LlmJson
import com.fridgewizard.backend.llm.LlmThinkingBudget
import com.fridgewizard.backend.llm.LlmTimeoutBudget
import com.fridgewizard.backend.recipe.RecipeGenerator
import com.fridgewizard.backend.recognition.DeterministicIngredientRecognizer
import com.fridgewizard.backend.recognition.IngredientRecognizer
import com.fridgewizard.backend.recognition.LlmIngredientRecognizer
import com.fridgewizard.backend.redis.RedisUri
import com.fridgewizard.backend.redis.RespRedisClient
import com.fridgewizard.backend.report.ContentReportStore
import com.fridgewizard.backend.report.InMemoryContentReportStore
import com.fridgewizard.backend.report.RedisContentReportStore
import com.fridgewizard.shared.contract.ReportRequestLimits
import com.fridgewizard.backend.security.AccessTokenAuthenticator
import com.fridgewizard.backend.security.AccessTokenService
import com.fridgewizard.backend.security.AccountIdHasher
import com.fridgewizard.backend.security.AccountQuota
import com.fridgewizard.backend.security.AuthNonceService
import com.fridgewizard.backend.security.ClientAddressResolver
import com.fridgewizard.backend.security.ClientAuthenticator
import com.fridgewizard.backend.security.GoogleIdTokenVerifier
import com.fridgewizard.backend.security.GoogleIdentityVerifier
import com.fridgewizard.backend.security.GoogleJwksProvider
import com.fridgewizard.backend.security.InMemoryRateLimiter
import com.fridgewizard.backend.security.IntegrityVerifier
import com.fridgewizard.backend.security.NonceSingleUseStore
import com.fridgewizard.backend.security.PermissiveIntegrityVerifier
import com.fridgewizard.backend.security.PlayIntegrityVerifier
import com.fridgewizard.backend.security.QuotaKeyBuilder
import com.fridgewizard.backend.security.RateLimiter
import com.fridgewizard.backend.security.RedisNonceStore
import com.fridgewizard.backend.security.RedisQuotaStore
import com.fridgewizard.backend.security.ServiceAccountTokenProvider
import com.fridgewizard.backend.security.SharedCounterRateLimiter
import com.fridgewizard.backend.security.SharedKeyAuthenticator
import com.fridgewizard.backend.security.TokenIssuer
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import org.slf4j.LoggerFactory
import java.time.Duration

/** Kimlik doğrulama modu (ADR-0008). */
enum class AuthMode {
    /** `X-API-Key` — yerel geliştirme, QA fikstürü ve kontrat testleri. */
    SHARED_KEY,

    /** `Authorization: Bearer` + Play Integrity — üretim modu. */
    INTEGRITY_TOKEN,
    ;

    companion object {
        fun parse(raw: String?): AuthMode = when (raw?.lowercase()?.replace('_', '-')) {
            null, "", "shared-key" -> SHARED_KEY
            "integrity-token" -> INTEGRITY_TOKEN
            else -> error("AUTH_MODE geçersiz: '$raw' (beklenen: shared-key | integrity-token)")
        }
    }
}

/**
 * Dağıtım ortamı (denetim bulgusu K6).
 *
 * Varsayılan [DEVELOPMENT]: yerel geliştirme ve testler bugünkü gibi eksik
 * yapılandırmayla da açılır. [STAGING] ve [PRODUCTION]'da eksik bir sır
 * servisi **açmaz** (bkz. [ServerConfig.fromEnvironment]).
 */
enum class AppEnv {
    DEVELOPMENT,
    STAGING,
    PRODUCTION,
    ;

    /** Gerçek kullanıcıya hizmet eden (ya da onun provası olan) ortam mı. */
    val isDeployed: Boolean get() = this != DEVELOPMENT

    companion object {
        fun parse(raw: String?): AppEnv = when (raw?.trim()?.lowercase()) {
            null, "", "development", "dev", "local" -> DEVELOPMENT
            "staging" -> STAGING
            "production", "prod" -> PRODUCTION
            else -> error("APP_ENV geçersiz: '$raw' (beklenen: development | staging | production)")
        }
    }
}

/**
 * Servis yapılandırması.
 *
 * ADR-0006 Karar 5: hosting'e özgü SDK yok; her şey ortam değişkeninden okunur
 * ve port `PORT`'tan gelir (Cloud Run, Fly.io ve Railway'in ortak sözleşmesi).
 * Bu sayede dağıtım kararı ucuza ertelenebiliyor.
 */
data class ServerConfig(
    val port: Int,
    val authMode: AuthMode,
    /** Yalnız [AuthMode.SHARED_KEY] modunda kullanılır. */
    val apiKey: String?,
    /** Yalnız [AuthMode.INTEGRITY_TOKEN] modunda kullanılır. */
    val authTokenSecret: String?,
    val authTokenTtl: Duration,
    val androidPackageName: String?,
    val serviceAccountEmail: String?,
    val serviceAccountPrivateKey: String?,
    val rateLimitRequests: Int,
    val rateLimitWindow: Duration,
    /**
     * Uzun pencereli kota (issue #146, ADR-0022). `null` ise katman **kapalı**
     * ve kota bugünkü kısa pencereli davranışın aynısıdır.
     *
     * Bu katman yalnız giriş yapmış çağırana uygulanır: uzun pencere kalıcı bir
     * kimlik ister ve cihaz kimliği her belirteç takasında değişir. Sayısal
     * değerler (ücretsiz katmanın büyüklüğü) bir ürün kararıdır ve #107'ye
     * aittir; burada yalnız mekanizma vardır.
     */
    val accountQuotaRequests: Int?,
    val accountQuotaWindow: Duration,
    /**
     * Paylaşılan kota sayacının adresi (issue #82, ADR-0018). Tanımlı değilse
     * kota **örnek başına** uygulanır; tek örnekte doğru, yatay ölçeklemede
     * değil.
     */
    val quotaRedisUri: RedisUri?,
    /** Çağıran kimliğini anahtara çeviren HMAC tuzu; paylaşılan sayaçta zorunlu. */
    val quotaKeySalt: String?,
    val quotaKeyPrefix: String,
    /**
     * Google ile giriş için **web** istemci kimliği (issue #103, ADR-0021).
     * Android istemci kimliği **değil**: ID token'ın `aud` talebi buna eşit
     * olmak zorundadır. Tanımsızsa hesap yolu kapalıdır.
     */
    val googleWebClientId: String?,
    /**
     * Google `sub` değerini dahili hesap kimliğine çeviren HMAC tuzu.
     *
     * `QUOTA_KEY_SALT`'tan **ayrıdır ve kalıcıdır**: kota anahtarları
     * istenildiği zaman döndürülebilir (sayaç sıfırlanır, olan biter), hesap
     * kimlikleri döndürülemez — rotasyon tüm hesapları başka kimliklere taşır.
     */
    val accountIdSalt: String?,
    /**
     * Önümüzdeki güvenilen vekil sayısı (denetim bulgusu K3). `0` ise
     * `X-Forwarded-For` hiç okunmaz; Cloud Run'ın doğrudan adresinde `1`.
     * Ayrıntı: [ClientAddressResolver].
     */
    val trustedProxyHops: Int = 0,
    /**
     * Adres başına kaba fren (K3). Çağıran kotasından ([rateLimitRequests])
     * ayrı ve bilerek geniş: bir operatör NAT'ı arkasındaki yüzlerce kullanıcı
     * tek adresi paylaşır.
     */
    val ipRateLimitRequests: Int = DEFAULT_IP_RATE_LIMIT_REQUESTS,
    val appEnv: AppEnv = AppEnv.DEVELOPMENT,
    /**
     * Model çağıran isteklerin (tarif, tanıma) **bütün servis için** günlük
     * tavanı (denetim bulgusu K6, issue #231). `null` ise tavan yok
     * (`APP_ENV=production`'da zorunludur; yalnız geliştirme ve staging'de
     * `null` kalabilir).
     *
     * Kişi başı kota maliyeti sınırlar ama toplamı sınırlamaz: Play Integrity
     * kalıcı bir cihaz kimliği vermediği için tek bir gerçek cihaz yeni
     * belirteçlerle yeni kovalar açabilir. Tavan, faturanın üst sınırıdır;
     * sayısı bir ürün/maliyet kararıdır (issue #107) ve burada yalnız
     * mekanizma var.
     */
    val llmDailyRequestLimit: Int? = null,
    /**
     * Play Integrity belirtecinde sunucu nonce'u zorunlu mu (denetim bulgusu K6).
     *
     * İstemci nonce gönderen sürüme ulaşana dek `INTEGRITY_NONCE_REQUIRED=false`
     * tutulmalıdır; kullanıcılar güncellendikten sonra `true`'ya çevrilir.
     */
    val requireIntegrityNonce: Boolean = false,
    /**
     * İstemcinin desteklenen en düşük `versionCode` değeri (issue #237).
     * `null` ise sürüm kapısı kapalıdır; `>= 1` ise `/health` dışındaki
     * `/api/v1` altındaki uçlar `X-App-Version` başlığıyla denetlenir.
     */
    val minSupportedVersionCode: Int? = null,
    /**
     * Yönetimsel kill switch ile kapatılan özellik uçları (issue #237).
     * Boş küme ise tüm uçlar açıktır.
     */
    val disabledFeatures: Set<Feature> = emptySet(),
) {
    companion object {
        fun fromEnvironment(env: Map<String, String> = System.getenv()): ServerConfig {
            val authMode = AuthMode.parse(env["AUTH_MODE"])
            val appEnv = AppEnv.parse(env["APP_ENV"])
            checkDeploymentReadiness(appEnv, authMode, env)

            val apiKey = env["FRIDGE_WIZARD_API_KEY"]?.takeIf { it.isNotBlank() }
            val authTokenSecret = env["AUTH_TOKEN_SECRET"]?.takeIf { it.isNotBlank() }

            // Sır kaynak kodda tutulmaz; modun gerektirdiği sır yoksa servis
            // bilinçli olarak açılmaz. Yanlış yapılandırmayla ayağa kalkıp
            // sessizce korumasız çalışmak, çökmekten daha kötüdür.
            when (authMode) {
                AuthMode.SHARED_KEY -> checkNotNull(apiKey) {
                    "AUTH_MODE=shared-key için FRIDGE_WIZARD_API_KEY zorunludur (ADR-0006 Karar 4)."
                }
                AuthMode.INTEGRITY_TOKEN -> {
                    checkNotNull(authTokenSecret) {
                        "AUTH_MODE=integrity-token için AUTH_TOKEN_SECRET zorunludur (ADR-0008)."
                    }
                    checkNotNull(env["ANDROID_PACKAGE_NAME"]?.takeIf { it.isNotBlank() }) {
                        "AUTH_MODE=integrity-token için ANDROID_PACKAGE_NAME zorunludur."
                    }
                }
            }

            // `QUOTA_REDIS_URL` önceliklidir: sayaç deposu, ileride eklenecek
            // başka bir Redis kullanımıyla aynı örneği paylaşmak zorunda kalmasın.
            val quotaRedisUri = (env["QUOTA_REDIS_URL"] ?: env["REDIS_URL"])
                ?.takeIf { it.isNotBlank() }
                ?.let(RedisUri::parse)
            val quotaKeySalt = env["QUOTA_KEY_SALT"]?.takeIf { it.isNotBlank() }

            // Tuz olmadan anahtar ham IP'nin tuzsuz özeti olurdu; IPv4 uzayı
            // dakikalar içinde taranır ve kota deposu kişisel veri taşımaya
            // başlardı (QuotaKeyBuilder). Tuz ayrıca tüm örneklerde aynı
            // olmalıdır — farklıysa örnekler ayrı sayaçlara yazar ve paylaşılan
            // sayaç hiçbir şey çözmez.
            if (quotaRedisUri != null) {
                checkNotNull(quotaKeySalt) {
                    "Paylaşılan kota sayacı için QUOTA_KEY_SALT zorunludur (ADR-0018). " +
                        "Tüm örneklerde aynı değer verilmelidir."
                }
            }

            // Uzun pencereli kota (issue #146). Geçersiz değer **sessizce
            // varsayılana düşmez**: `RATE_LIMIT_*`'te varsayılan çalışan bir
            // kotadır, burada varsayılan "katman kapalı" demektir. Bir yazım
            // hatası, kotanın uygulandığı sanılmasına yol açardı — kapalı bir
            // kotanın en pahalı biçimi tam olarak budur.
            val accountQuotaRequests = env["ACCOUNT_QUOTA_REQUESTS"]?.takeIf { it.isNotBlank() }?.let { raw ->
                val parsed = raw.toIntOrNull()
                check(parsed != null && parsed >= 1) {
                    "ACCOUNT_QUOTA_REQUESTS pozitif bir tam sayı olmalıdır (gelen: '$raw')."
                }
                parsed
            }
            val accountQuotaWindowSeconds =
                env["ACCOUNT_QUOTA_WINDOW_SECONDS"]?.takeIf { it.isNotBlank() }?.let { raw ->
                    val parsed = raw.toLongOrNull()
                    check(parsed != null && parsed >= 1) {
                        "ACCOUNT_QUOTA_WINDOW_SECONDS pozitif bir tam sayı olmalıdır (gelen: '$raw')."
                    }
                    parsed
                } ?: DEFAULT_ACCOUNT_QUOTA_WINDOW_SECONDS

            // Google ile giriş (issue #103) isteğe bağlıdır: ikisi de yoksa
            // hesap yolu kapalı kalır ve servis normal çalışır. Ama **yarısı**
            // verilmişse bu bir yapılandırma hatasıdır ve sessiz kalmamalı:
            // `aud` kontrolsüz doğrulama ya da tuzsuz hesap kimliği demek olurdu.
            val googleWebClientId = env["GOOGLE_WEB_CLIENT_ID"]?.takeIf { it.isNotBlank() }
            val accountIdSalt = env["ACCOUNT_ID_SALT"]?.takeIf { it.isNotBlank() }
            check((googleWebClientId == null) == (accountIdSalt == null)) {
                "GOOGLE_WEB_CLIENT_ID ve ACCOUNT_ID_SALT birlikte tanımlanmalıdır " +
                    "(issue #103, ADR-0021); yalnız biri verilirse giriş yolu " +
                    "eksik yapılandırılmış olur."
            }

            // İkisi de güvenlik ayarı: yazım hatası sessizce varsayılana
            // düşerse (ör. `TRUSTED_PROXY_HOPS=bir`) servis tek kovaya geri
            // döner ve bunu yalnız 429 şikâyetleri söyler. `ACCOUNT_QUOTA_*`
            // ile aynı katı ayrıştırma.
            val trustedProxyHops = env["TRUSTED_PROXY_HOPS"]?.takeIf { it.isNotBlank() }?.let { raw ->
                val parsed = raw.trim().toIntOrNull()
                check(parsed != null && parsed in 0..ClientAddressResolver.MAX_TRUSTED_PROXY_HOPS) {
                    "TRUSTED_PROXY_HOPS 0..${ClientAddressResolver.MAX_TRUSTED_PROXY_HOPS} aralığında " +
                        "bir tam sayı olmalıdır (gelen: '$raw')."
                }
                parsed
            } ?: 0
            val ipRateLimitRequests = env["IP_RATE_LIMIT_REQUESTS"]?.takeIf { it.isNotBlank() }?.let { raw ->
                val parsed = raw.trim().toIntOrNull()
                check(parsed != null && parsed >= 1) {
                    "IP_RATE_LIMIT_REQUESTS pozitif bir tam sayı olmalıdır (gelen: '$raw')."
                }
                parsed
            } ?: DEFAULT_IP_RATE_LIMIT_REQUESTS

            val llmDailyRequestLimit = env["LLM_DAILY_REQUEST_LIMIT"]?.takeIf { it.isNotBlank() }?.let { raw ->
                val parsed = raw.trim().toIntOrNull()
                check(parsed != null && parsed >= 1) {
                    "LLM_DAILY_REQUEST_LIMIT pozitif bir tam sayı olmalıdır (gelen: '$raw')."
                }
                parsed
            }

            // İstemci nonce gönderen sürüme ulaşana dek `INTEGRITY_NONCE_REQUIRED=false`
            // tutulmalıdır; yeni istemci kullanıcılara yayıldıktan sonra `true`'ya
            // çevrilir (denetim bulgusu K6). Yazım hatası sessizce `false` sayılmaz.
            val requireIntegrityNonce = env["INTEGRITY_NONCE_REQUIRED"]?.takeIf { it.isNotBlank() }?.let { raw ->
                val normalized = raw.trim().lowercase()
                check(normalized == "true" || normalized == "false") {
                    "INTEGRITY_NONCE_REQUIRED 'true' veya 'false' olmalıdır (gelen: '$raw')."
                }
                normalized == "true"
            } ?: false

            // Zorunlu güncelleme kapısı ve özellik kill switch'i (issue #237).
            // Geçersiz değerler sessizce "kapalı" sayılmaz; başlangıçta fail-fast.
            val minSupportedVersionCode = FeatureGate.parseMinSupportedVersionCode(
                env["MIN_SUPPORTED_VERSION_CODE"],
            )
            val disabledFeatures = FeatureGate.parseDisabledFeatures(
                env["DISABLED_FEATURES"],
            )

            return ServerConfig(
                port = env["PORT"]?.toIntOrNull() ?: DEFAULT_PORT,
                authMode = authMode,
                apiKey = apiKey,
                authTokenSecret = authTokenSecret,
                authTokenTtl = Duration.ofSeconds(
                    env["AUTH_TOKEN_TTL_SECONDS"]?.toLongOrNull() ?: DEFAULT_AUTH_TOKEN_TTL_SECONDS,
                ),
                androidPackageName = env["ANDROID_PACKAGE_NAME"]?.takeIf { it.isNotBlank() },
                serviceAccountEmail = env["GOOGLE_SERVICE_ACCOUNT_EMAIL"]?.takeIf { it.isNotBlank() },
                serviceAccountPrivateKey = env["GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY"]?.takeIf { it.isNotBlank() },
                rateLimitRequests = env["RATE_LIMIT_REQUESTS"]?.toIntOrNull() ?: DEFAULT_RATE_LIMIT_REQUESTS,
                rateLimitWindow = Duration.ofSeconds(
                    env["RATE_LIMIT_WINDOW_SECONDS"]?.toLongOrNull() ?: DEFAULT_RATE_LIMIT_WINDOW_SECONDS,
                ),
                accountQuotaRequests = accountQuotaRequests,
                accountQuotaWindow = Duration.ofSeconds(accountQuotaWindowSeconds),
                quotaRedisUri = quotaRedisUri,
                quotaKeySalt = quotaKeySalt,
                quotaKeyPrefix = env["QUOTA_KEY_PREFIX"]?.takeIf { it.isNotBlank() }
                    ?: QuotaKeyBuilder.DEFAULT_PREFIX,
                googleWebClientId = googleWebClientId,
                accountIdSalt = accountIdSalt,
                trustedProxyHops = trustedProxyHops,
                ipRateLimitRequests = ipRateLimitRequests,
                appEnv = appEnv,
                llmDailyRequestLimit = llmDailyRequestLimit,
                requireIntegrityNonce = requireIntegrityNonce,
                minSupportedVersionCode = minSupportedVersionCode,
                disabledFeatures = disabledFeatures,
            )
        }

        /**
         * Dağıtılmış bir ortamda eksik sır servisi **açmaz** (denetim bulgusu K6).
         *
         * Eski davranış her eksikte yüksek sesle loglayıp açılmaktı ve geliştirme
         * için doğru: servis hesabı yoksa `PermissiveIntegrityVerifier` (boş
         * olmayan **her** dize geçerli belirteç), model anahtarı yoksa sabit
         * fikstür tarif. Üretimde ikisi de sessiz bir felakettir — `/health`
         * `ok` der, dağıtım yeşildir, uygulama sahte veriyle ya da kapısı açık
         * çalışır. Log satırını kimse okumaz; açılmayan bir servisi herkes görür.
         *
         * Eksikler tek tek değil **hep birlikte** söylenir: sırları elle giren
         * biri her denemede yalnız bir eksik öğrenseydi döngü uzardı.
         */
        internal fun checkDeploymentReadiness(appEnv: AppEnv, authMode: AuthMode, env: Map<String, String>) {
            if (!appEnv.isDeployed) return
            fun present(name: String) = !env[name].isNullOrBlank()

            val missing = buildList {
                if (authMode != AuthMode.INTEGRITY_TOKEN) add("AUTH_MODE=integrity-token")
                if (!present("GOOGLE_SERVICE_ACCOUNT_EMAIL")) add("GOOGLE_SERVICE_ACCOUNT_EMAIL")
                if (!present("GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY")) add("GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY")
                if (!present("LLM_API_KEY") && !present("GEMINI_API_KEY")) add("LLM_API_KEY")
                // Üretimde paylaşılan sayaç zorunlu: yoksa kota örnek sayısıyla
                // çarpılır (ADR-0018). Staging tek örnekle koşabilir.
                if (appEnv == AppEnv.PRODUCTION && !present("QUOTA_REDIS_URL") && !present("REDIS_URL")) {
                    add("QUOTA_REDIS_URL")
                }
                // Üretimde günlük LLM tavanı zorunlu: bütçe alarmı harcamayı
                // durdurmaz (docs/backend-quota.md:141-143), tavan durdurur
                // (issue #231).
                if (appEnv == AppEnv.PRODUCTION && !present("LLM_DAILY_REQUEST_LIMIT")) {
                    add("LLM_DAILY_REQUEST_LIMIT")
                }
            }
            check(missing.isEmpty()) {
                "APP_ENV=${appEnv.name.lowercase()} için zorunlu yapılandırma eksik: " +
                    missing.joinToString() + ". Servis bilinçli olarak açılmıyor (denetim bulgusu K6)."
            }
        }

        const val DEFAULT_PORT = 8080
        const val DEFAULT_RATE_LIMIT_REQUESTS = 30
        const val DEFAULT_RATE_LIMIT_WINDOW_SECONDS = 60L

        /**
         * Adres başına varsayılan sınır: çağıran kotasının on katı. Bir NAT
         * adresi arkasında dakikada 300 istek, yüzlerce eşzamanlı kullanıcıya
         * yeter; tek bir adresten gelen sel ise yine kesilir.
         */
        const val DEFAULT_IP_RATE_LIMIT_REQUESTS = 300

        /**
         * Uzun pencerenin varsayılan uzunluğu: 24 saat. **Sınır değeri değil**
         * — `ACCOUNT_QUOTA_REQUESTS` verilmediği sürece katman kapalıdır.
         */
        const val DEFAULT_ACCOUNT_QUOTA_WINDOW_SECONDS = 86_400L

        /** Kısa ömür, çalınan belirtecin işe yarama penceresini daraltır. */
        const val DEFAULT_AUTH_TOKEN_TTL_SECONDS = 900L

        /** Bildirim ucu için kurulum başına saatlik kötüye kullanım sınırı (issue #235). */
        const val DEFAULT_REPORT_RATE_LIMIT_REQUESTS = ReportRequestLimits.MAX_REPORTS_PER_HOUR

        /** Bildirim ucu için IP başına saatlik ek kötüye kullanım sınırı (issue #235). */
        const val DEFAULT_REPORT_IP_RATE_LIMIT_REQUESTS = ReportRequestLimits.MAX_REPORTS_PER_HOUR_PER_IP
        val DEFAULT_REPORT_RATE_LIMIT_WINDOW: Duration = Duration.ofHours(1)
    }
}

fun main() {
    val logger = LoggerFactory.getLogger("ApplicationMain")
    val config = ServerConfig.fromEnvironment()
    val quota = buildQuotaLayers(config, logger)

    if (config.trustedProxyHops == 0 && config.authMode == AuthMode.INTEGRITY_TOKEN) {
        // Üretim profili neredeyse her zaman bir vekil arkasında koşar. Değer
        // verilmemişse bütün çağıranlar vekilin adresini paylaşır ve tek bir
        // adres kovasına düşer (denetim bulgusu K3).
        logger.error(
            "UYARI: TRUSTED_PROXY_HOPS tanımlı değil; adres kotası doğrudan TCP eşine " +
                "uygulanıyor. Servis bir vekil (Cloud Run, yük dengeleyici) arkasındaysa " +
                "bütün çağıranlar tek kovayı paylaşır.",
        )
    }
    if (config.llmDailyRequestLimit == null && config.appEnv.isDeployed) {
        logger.error(
            "UYARI: LLM_DAILY_REQUEST_LIMIT tanımlı değil; model harcamasının servis " +
                "genelinde bir üst sınırı yok (denetim bulgusu K6).",
        )
    }
    logger.info(
        "Adres kotası: {} istek / {} sn, güvenilen vekil sayısı {}.",
        config.ipRateLimitRequests,
        config.rateLimitWindow.seconds,
        config.trustedProxyHops,
    )

    val httpClient = HttpClient(CIO) {
        // Ktor CIO'nun varsayılan istek zaman aşımı 15 saniyedir ve düşünen
        // modeller bunu rahatça aşar (issue #11). Eski 120 sn tavanı ise Cloud
        // Run (60 sn) ve istemci OkHttp (60 sn) sınırının iki katıydı; tek
        // istekte yeniden denemeler ve onarım turuyla kontrolsüz LLM trafiği
        // üretiyordu (issue #232). Zaman aşımı sabitleri tek kaynakta
        // (`LlmTimeoutBudget`) tutulur; `LlmHttp` her denemede sınırı kalan
        // istek bütçesine daraltır.
        install(HttpTimeout) {
            requestTimeoutMillis = LlmTimeoutBudget.SINGLE_ATTEMPT_MAX_TIMEOUT_MILLIS
            socketTimeoutMillis = LlmTimeoutBudget.SINGLE_ATTEMPT_MAX_TIMEOUT_MILLIS
            connectTimeoutMillis = LlmTimeoutBudget.CONNECT_TIMEOUT_MILLIS
        }
        install(ContentNegotiation) {
            json(LlmJson)
        }
    }

    val authenticator: ClientAuthenticator
    val tokenIssuer: TokenIssuer?
    var nonceService: AuthNonceService? = null
    var integrityNonceService: AuthNonceService? = null
    val nonceStore = buildNonceStore(config, logger)

    when (config.authMode) {
        AuthMode.SHARED_KEY -> {
            logger.warn(
                "AUTH_MODE=shared-key ile başlatılıyor. Bu mod yerel geliştirme ve " +
                    "kontrat testleri içindir; üretimde integrity-token kullanılmalıdır (ADR-0008).",
            )
            authenticator = SharedKeyAuthenticator(config.apiKey!!)
            tokenIssuer = null
        }

        AuthMode.INTEGRITY_TOKEN -> {
            val accessTokenService = AccessTokenService(config.authTokenSecret!!, config.authTokenTtl)
            val verifier = buildIntegrityVerifier(config, httpClient, logger)
            authenticator = AccessTokenAuthenticator(accessTokenService)

            // Google ile giriş (issue #103) isteğe bağlı bir yetenektir:
            // yapılandırılmamışsa servis normal çalışır, yalnız hesap yolu
            // kapalıdır. Bütünlük doğrulaması her durumda zorunlu kalır.
            val googleVerifier = buildGoogleIdentityVerifier(config, httpClient, logger)
            if (googleVerifier != null) {
                nonceService = AuthNonceService(
                    authTokenSecret = config.authTokenSecret,
                    singleUseStore = nonceStore,
                )
            }
            // Bütünlük belirteci nonce'u Google ile girişten bağımsız olarak
            // her zaman kurulur; alan ayrımı için ayrı `domain` kullanır
            // (denetim bulgusu K6). İstemci sürümü kullanıcılara ulaşana dek
            // `INTEGRITY_NONCE_REQUIRED=false` tutulmalıdır, ardından açılır.
            integrityNonceService = AuthNonceService(
                authTokenSecret = config.authTokenSecret,
                singleUseStore = nonceStore,
                domain = AuthNonceService.INTEGRITY_DOMAIN,
            )
            tokenIssuer = TokenIssuer(
                integrityVerifier = verifier,
                accessTokenService = accessTokenService,
                googleIdentityVerifier = googleVerifier,
                nonceService = nonceService,
                accountIdHasher = config.accountIdSalt?.let(::AccountIdHasher),
                integrityNonceService = integrityNonceService,
                requireIntegrityNonce = config.requireIntegrityNonce,
            )
            logger.info("AUTH_MODE=integrity-token; belirteç ömrü {} sn.", config.authTokenTtl.seconds)
        }
    }

    val llmApiKey = System.getenv("LLM_API_KEY") ?: System.getenv("GEMINI_API_KEY")
    val llmModel = System.getenv("LLM_MODEL") ?: System.getenv("GEMINI_MODEL") ?: LlmRecipeGenerator.DEFAULT_MODEL
    // Düşünme bütçesi yalnız canlı model kurulurken ayrıştırılır: geçersiz bir
    // değer sessizce varsayılana düşmez, başlangıçta istisna fırlatır (issue #11).
    val thinkingConfig = if (!llmApiKey.isNullOrBlank()) {
        LlmThinkingBudget.fromEnvironment().also { cfg ->
            logger.info(
                "LLM düşünme bütçesi ({}): {}",
                LlmThinkingBudget.ENV,
                cfg?.thinkingBudget ?: "varsayılan (gönderilmiyor)",
            )
        }
    } else {
        null
    }

    val recipeGenerator: RecipeGenerator = if (!llmApiKey.isNullOrBlank()) {
        logger.info("LLM API Key algılandı. Canlı LlmRecipeGenerator ($llmModel) başlatılıyor...")
        LlmRecipeGenerator(
            apiKey = llmApiKey,
            modelName = llmModel,
            client = httpClient,
            thinkingConfig = thinkingConfig,
        )
    } else {
        logger.info("LLM API Key bulunamadı. Çevrimdışı/Test için DeterministicRecipeGenerator kullanılıyor.")
        DeterministicRecipeGenerator()
    }

    // Tanıma modeli ayrı bir değişkenle seçilebilir: görsel girdi farklı bir
    // fiyat ve yetenek sınıfıdır, tarif modeliyle aynı olmak zorunda değil.
    val recognitionModel = System.getenv("RECOGNITION_MODEL")?.takeIf { it.isNotBlank() }
        ?: LlmIngredientRecognizer.DEFAULT_MODEL

    val ingredientRecognizer: IngredientRecognizer = if (!llmApiKey.isNullOrBlank()) {
        logger.info("Canlı LlmIngredientRecognizer ($recognitionModel) başlatılıyor...")
        LlmIngredientRecognizer(
            apiKey = llmApiKey,
            modelName = recognitionModel,
            client = httpClient,
            thinkingConfig = thinkingConfig,
        )
    } else {
        // Ürünün ana vaadi tanımadır; sabit fikstürle çalıştığını sessizce
        // geçmek, sahte bir özelliği gerçek gibi göstermek olurdu (issue #3).
        logger.warn(
            "LLM API Key bulunamadı. Malzeme tanıma SABİT FİKSTÜR ile çalışacak; " +
                "fotoğraf işlenmiyor. Bu yapılandırma üretim için uygun değildir.",
        )
        DeterministicIngredientRecognizer()
    }

    /**
     * Bağlantıdan tarif içe aktarma (issue #150, ADR-0023).
     *
     * **Koşulsuz kuruluyor** ve bu bilinçli: bu yetenek bir sır ya da
     * yapılandırma istemiyor — yalnız herkese açık bir sayfayı indirip
     * `schema.org/Recipe` alanlarını çıkarıyor. Kötüye kullanım koruması
     * ([ImportUrlGuard], kota, gövde sınırı) uç noktanın **içinde** ve
     * yapılandırmadan bağımsız (ADR-0023 Karar 2).
     *
     * [bffModule]'ün `recipeImporter` parametresi yine de `null`
     * varsayılanlı: uç noktayı umursamayan testlerin onu kurmak zorunda
     * kalmaması için. Ama o varsayılan üretimde de geçerliydi ve uç nokta
     * hiçbir zaman yayımlanmamıştı — sunucu rotası (#174), istemci veri
     * katmanı (#182), ayrıştırıcı (#183) ve önizleme ekranı (#184) sırayla
     * yazıldı, hepsinin testleri yeşildi ve zincir uçtan uca **404**
     * dönüyordu.
     */
    val recipeImporter = RecipeImporter(httpClient)
    val contentReportStore = buildContentReportStore(config, logger)

    if (config.minSupportedVersionCode != null) {
        logger.info("Sürüm kapısı etkin: MIN_SUPPORTED_VERSION_CODE={}.", config.minSupportedVersionCode)
    }
    if (config.disabledFeatures.isNotEmpty()) {
        logger.warn(
            "Kill switch etkin; kapalı özellikler: {}.",
            config.disabledFeatures.joinToString(",") { it.wireName },
        )
    }

    embeddedServer(Netty, port = config.port) {
        bffModule(
            authenticator = authenticator,
            rateLimiter = quota.requestLimiter,
            recipeGenerator = recipeGenerator,
            ingredientRecognizer = ingredientRecognizer,
            tokenIssuer = tokenIssuer,
            nonceService = nonceService,
            accountQuota = quota.accountQuota,
            recipeImporter = recipeImporter,
            ipRateLimiter = quota.addressLimiter,
            clientAddressResolver = ClientAddressResolver(config.trustedProxyHops),
            llmBudget = quota.llmBudget,
            integrityNonceService = integrityNonceService,
            contentReportStore = contentReportStore,
            reportRateLimiter = quota.reportLimiter,
            reportIpRateLimiter = quota.reportIpLimiter,
            minSupportedVersionCode = config.minSupportedVersionCode,
            disabledFeatures = config.disabledFeatures,
        )
    }.start(wait = true)
}

/**
 * Kotanın iki katmanını yapılandırmadan kurar (issue #82 ADR-0018, issue #146 ADR-0022).
 *
 * `QUOTA_REDIS_URL` (ya da `REDIS_URL`) tanımlıysa sayaç paylaşılan depodadır
 * ve etkin kota örnek sayısından bağımsızdır. Tanımlı değilse kota **örnek
 * başına** uygulanır — yerel geliştirme ve kontrat testleri için doğru, birden
 * çok örnek çalıştıran bir dağıtım için değil.
 *
 * Yapılandırma eksikse servis **ayağa kalkar ama yüksek sesle uyarır**:
 * Play Integrity doğrulayıcısındaki (bkz. [buildIntegrityVerifier]) tercihle
 * aynı — sessizce zayıf çalışmak, hangi modda olduğunu log'dan okumaktan
 * kötüdür.
 */
private fun buildQuotaLayers(config: ServerConfig, logger: org.slf4j.Logger): QuotaLayers {
    val redisUri = config.quotaRedisUri

    if (redisUri == null) {
        val message = "Paylaşılan kota sayacı yapılandırılmadı (QUOTA_REDIS_URL); " +
            "kota ÖRNEK BAŞINA uygulanacak. Birden çok örnek çalıştıran bir dağıtımda " +
            "etkin kota örnek sayısıyla çarpılır (issue #82, ADR-0018)."
        when (config.authMode) {
            // Üretim profili: bu yapılandırma bilinçli bir tercih değilse hatadır.
            AuthMode.INTEGRITY_TOKEN -> logger.error("UYARI: $message")
            AuthMode.SHARED_KEY -> logger.info(message)
        }
        return QuotaLayers(
            requestLimiter = InMemoryRateLimiter(config.rateLimitRequests, config.rateLimitWindow),
            addressLimiter = InMemoryRateLimiter(config.ipRateLimitRequests, config.rateLimitWindow),
            accountQuota = buildAccountQuota(config, store = null, logger = logger),
            llmBudget = config.llmDailyRequestLimit?.let { InMemoryRateLimiter(it, LLM_BUDGET_WINDOW) },
            reportLimiter = InMemoryRateLimiter(
                ServerConfig.DEFAULT_REPORT_RATE_LIMIT_REQUESTS,
                ServerConfig.DEFAULT_REPORT_RATE_LIMIT_WINDOW,
            ),
            reportIpLimiter = InMemoryRateLimiter(
                ServerConfig.DEFAULT_REPORT_IP_RATE_LIMIT_REQUESTS,
                ServerConfig.DEFAULT_REPORT_RATE_LIMIT_WINDOW,
            ),
        )
    }

    logger.info(
        "Paylaşılan kota sayacı: {} (kota {} istek / {} sn).",
        redisUri.describe(),
        config.rateLimitRequests,
        config.rateLimitWindow.seconds,
    )
    // Tek depo, iki katman: ikinci bir bağlantı havuzu açmanın karşılığı yok.
    // Katmanlar depoda **ayrı anahtarlara** yazar (bkz. `AccountQuota.KEY_PREFIX`);
    // aynı anahtarı paylaşsalardı iki farklı sınır tek sayaca binerdi.
    val store = RedisQuotaStore(RespRedisClient(redisUri))
    Runtime.getRuntime().addShutdownHook(Thread { store.close() })

    // Adres sınırlayıcısı aynı depoyu kullanır; anahtarları (`ip:…`) çağıran
    // anahtarlarıyla (`device:…`, `account:…`) çakışmaz.
    return QuotaLayers(
        requestLimiter = sharedLimiter(config, store, config.rateLimitRequests, config.rateLimitWindow),
        addressLimiter = sharedLimiter(config, store, config.ipRateLimitRequests, config.rateLimitWindow),
        accountQuota = buildAccountQuota(config, store, logger),
        llmBudget = config.llmDailyRequestLimit?.let { sharedLimiter(config, store, it, LLM_BUDGET_WINDOW) },
        reportLimiter = sharedLimiter(
            config,
            store,
            ServerConfig.DEFAULT_REPORT_RATE_LIMIT_REQUESTS,
            ServerConfig.DEFAULT_REPORT_RATE_LIMIT_WINDOW,
        ),
        reportIpLimiter = sharedLimiter(
            config,
            store,
            ServerConfig.DEFAULT_REPORT_IP_RATE_LIMIT_REQUESTS,
            ServerConfig.DEFAULT_REPORT_RATE_LIMIT_WINDOW,
        ),
    )
}

/** Günlük LLM tavanının penceresi. */
private val LLM_BUDGET_WINDOW: Duration = Duration.ofDays(1)

/**
 * Kotanın katmanları: adres başına kaba fren, kısa pencereli çağıran kotası,
 * uzun pencereli hesap kotası (yalnız giriş yapmış çağıran) ve bildirim ucu
 * saatlik kötüye kullanım sınırları (kurulum + IP).
 */
private class QuotaLayers(
    val requestLimiter: RateLimiter,
    val addressLimiter: RateLimiter,
    val accountQuota: AccountQuota?,
    /** Bütün servis için günlük model çağrısı tavanı; yapılandırılmamışsa `null` (K6). */
    val llmBudget: RateLimiter?,
    /** AI içerik bildirimi için kurulum başına saatlik hız sınırı (issue #235). */
    val reportLimiter: RateLimiter,
    /** AI içerik bildirimi için IP başına saatlik ek hız sınırı (issue #235). */
    val reportIpLimiter: RateLimiter,
)

private fun sharedLimiter(
    config: ServerConfig,
    store: RedisQuotaStore,
    maxRequests: Int,
    window: Duration,
): RateLimiter = SharedCounterRateLimiter(
    store = store,
    maxRequests = maxRequests,
    window = window,
    keyBuilder = QuotaKeyBuilder(
        prefix = config.quotaKeyPrefix,
        salt = config.quotaKeySalt!!.toByteArray(Charsets.UTF_8),
    ),
    fallback = InMemoryRateLimiter(maxRequests, window),
)

/**
 * Uzun pencereli hesap kotasını kurar (issue #146, ADR-0022).
 *
 * `ACCOUNT_QUOTA_REQUESTS` verilmemişse `null` döner: katman kapalıdır ve kota
 * bugünkü kısa pencereli davranışın aynısıdır. Sayısal değerler ücretsiz
 * katmanın büyüklüğü demektir ve o karar #107'ye aittir.
 *
 * Kota verilmiş ama Google ile giriş yapılandırılmamışsa katman **hiçbir zaman
 * tetiklenemez** (hesap kimliği yalnız girişten doğar). Servis yine açılır ama
 * durum yüksek sesle loglanır: sessizce uygulanmayan bir kota, olmayan bir
 * kotadan daha yanıltıcıdır.
 */
private fun buildAccountQuota(
    config: ServerConfig,
    store: RedisQuotaStore?,
    logger: org.slf4j.Logger,
): AccountQuota? {
    val limit = config.accountQuotaRequests ?: return null
    val window = config.accountQuotaWindow

    if (config.googleWebClientId == null) {
        logger.error(
            "UYARI: ACCOUNT_QUOTA_REQUESTS verildi ama Google ile giriş yapılandırılmadı " +
                "(GOOGLE_WEB_CLIENT_ID). Uzun pencereli kota yalnız giriş yapmış çağırana " +
                "uygulanır, yani bu yapılandırmada hiç tetiklenmez (issue #146, ADR-0022).",
        )
    }

    val limiter = if (store != null) {
        sharedLimiter(config, store, limit, window)
    } else {
        // Paylaşılan depo yoksa uzun pencereli kota da örnek başınadır — kısa
        // pencereli katmanla aynı sınır ve aynı gerekçe (ADR-0018 Karar 2).
        InMemoryRateLimiter(limit, window)
    }
    val quota = AccountQuota(limiter = limiter, limit = limit, window = window)
    logger.info("Uzun pencereli hesap kotası etkin: {} (yalnız giriş yapmış çağıran).", quota.describe())
    return quota
}

/**
 * Nonce'un tek kullanımlık işaretlenmesi (issue #103).
 *
 * Kota deposuyla aynı Redis'i kullanır ama **ayrı bir istemci** kurar: kota
 * istemcisi [buildRateLimiter] içinde yaratılıyor ve onu dışarı taşımak, çalışan
 * kota yolunu bu iş için yeniden düzenlemek olurdu. Bedeli bir ek bağlantı
 * havuzu; karşılığında kota yolu hiç değişmiyor.
 *
 * Redis yoksa `null` döner ve nonce yalnız süreyle korunur — tek kullanımlık
 * olmaz. Bu, ADR-0018 Karar 2'nin aynı tercihi: depo yokluğu servisi
 * durdurmaz, yüksek sesle uyarır.
 */
private fun buildNonceStore(config: ServerConfig, logger: org.slf4j.Logger): NonceSingleUseStore? {
    val redisUri = config.quotaRedisUri ?: run {
        if (config.authMode == AuthMode.INTEGRITY_TOKEN) {
            logger.error(
                "UYARI: Nonce tek kullanımlık deposu yok (QUOTA_REDIS_URL tanımsız). " +
                    "Giriş ve bütünlük nonce'ları yalnız iki dakikalık süresiyle korunuyor; " +
                    "aynı nonce o pencerede birden çok kez kullanılabilir (issue #103, K6).",
            )
        }
        return null
    }
    val client = RespRedisClient(redisUri)
    Runtime.getRuntime().addShutdownHook(Thread { client.close() })
    return RedisNonceStore(client)
}

/**
 * AI içerik bildirimi deposu (issue #235, ADR-0025).
 *
 * Redis yapılandırılmışsa 90 gün TTL'li paylaşılan depo kullanılır; yoksa
 * (yerel geliştirme/test) sınırlı bellek içi depoya düşülür ve durum açıkça
 * loglanır.
 */
private fun buildContentReportStore(
    config: ServerConfig,
    logger: org.slf4j.Logger,
): ContentReportStore {
    val redisUri = config.quotaRedisUri ?: run {
        val message = "AI içerik bildirimi deposu Redis olmadan başlatılıyor (QUOTA_REDIS_URL tanımsız); " +
            "bildirimler yalnız süreç belleğinde tutulacak ve yeniden başlatmada silinecek (issue #235, ADR-0025)."
        when (config.authMode) {
            AuthMode.INTEGRITY_TOKEN -> logger.error("UYARI: $message")
            AuthMode.SHARED_KEY -> logger.info(message)
        }
        return InMemoryContentReportStore()
    }
    val client = RespRedisClient(redisUri)
    Runtime.getRuntime().addShutdownHook(Thread { client.close() })
    logger.info(
        "AI içerik bildirimi deposu: Redis ({}, TTL {} gün).",
        redisUri.describe(),
        ReportRequestLimits.RETENTION_DAYS,
    )
    return RedisContentReportStore(
        client = client,
        fallback = InMemoryContentReportStore(),
    )
}

/**
 * Google ile giriş yapılandırılmışsa ID token doğrulayıcısı kurulur (issue #103).
 *
 * `GOOGLE_WEB_CLIENT_ID` **web** istemci kimliğidir, Android istemci kimliği
 * değil: `aud` talebi ona eşit olmak zorunda. `ACCOUNT_ID_SALT` ise hesap
 * kimliğini HMAC'lemek için gerekir ve kalıcıdır.
 *
 * İkisinden biri eksikse hesap yolu **kapalı** kalır ve durum yüksek sesle
 * loglanır; servis normal çalışmaya devam eder. Sessizce açık bırakmak, `aud`
 * kontrolü olmadan token kabul etmek anlamına gelirdi.
 */
private fun buildGoogleIdentityVerifier(
    config: ServerConfig,
    httpClient: HttpClient,
    logger: org.slf4j.Logger,
): GoogleIdentityVerifier? {
    val webClientId = config.googleWebClientId
    val accountSalt = config.accountIdSalt

    if (webClientId == null || accountSalt == null) {
        logger.info(
            "Google ile giriş yapılandırılmadı (GOOGLE_WEB_CLIENT_ID / ACCOUNT_ID_SALT); " +
                "hesap yolu kapalı. Uygulamanın geri kalanı etkilenmez (issue #103).",
        )
        return null
    }

    logger.info("Google ile giriş etkin; aud = web client ID.")
    return GoogleIdTokenVerifier(
        expectedAudience = webClientId,
        jwks = GoogleJwksProvider(client = httpClient),
    )
}

/**
 * Servis hesabı tanımlıysa gerçek Play Integrity doğrulayıcısı kurulur.
 *
 * Tanımlı değilse izin veren doğrulayıcıya **düşülür ve bu yüksek sesle
 * loglanır**: sessizce düşmek, üretimde bütünlük doğrulaması olmadığını
 * gizlerdi. Yapılandırmanın eksik olduğu ortamlarda (ör. staging'e ilk
 * kurulum) servisin ayakta kalması bilinçli bir tercihtir; hangi modda
 * olduğu logdan okunabilir.
 */
private fun buildIntegrityVerifier(
    config: ServerConfig,
    httpClient: HttpClient,
    logger: org.slf4j.Logger,
): IntegrityVerifier {
    val email = config.serviceAccountEmail
    val privateKey = config.serviceAccountPrivateKey
    val packageName = config.androidPackageName

    if (email == null || privateKey == null || packageName == null) {
        logger.error(
            "UYARI: Play Integrity servis hesabı yapılandırılmadı " +
                "(GOOGLE_SERVICE_ACCOUNT_EMAIL / GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY). " +
                "Bütünlük DOĞRULANMIYOR; bu yapılandırma üretim için uygun değildir.",
        )
        return PermissiveIntegrityVerifier()
    }

    return PlayIntegrityVerifier(
        packageName = packageName,
        accessTokenProvider = ServiceAccountTokenProvider(
            clientEmail = email,
            privateKeyPem = privateKey,
            scope = ServiceAccountTokenProvider.PLAY_INTEGRITY_SCOPE,
            client = httpClient,
        ),
        client = httpClient,
    )
}

/**
 * Uygulama modülü. Bağımlılıklar dışarıdan verilir; kontrat testleri aynı
 * modülü sahte saat/kota ile kurabilsin diye.
 */
fun Application.bffModule(
    authenticator: ClientAuthenticator,
    rateLimiter: RateLimiter,
    recipeGenerator: RecipeGenerator,
    /**
     * Görselden malzeme tanıma (issue #3). Varsayılan deterministik fikstür:
     * mevcut kontrat testleri ve QA mock paritesi model çağrısı olmadan koşar.
     */
    ingredientRecognizer: IngredientRecognizer = DeterministicIngredientRecognizer(),
    tokenIssuer: TokenIssuer? = null,
    /**
     * Google ile giriş nonce'u (issue #103). Varsayılan `null`: mevcut kontrat
     * testleri ve QA fikstürü `/auth/nonce` olmadan kırılmadan koşar.
     */
    nonceService: AuthNonceService? = null,
    /**
     * Uzun pencereli hesap kotası (issue #146). Varsayılan `null`: katman
     * kapalı ve kota bugünkü kısa pencereli davranışın aynısı.
     */
    accountQuota: AccountQuota? = null,
    /**
     * Bağlantıdan tarif içe aktarma (issue #150, ADR-0023). Varsayılan `null`:
     * uç nokta yayımlanmaz. Sayfa indirme yeteneği, yapılandırılmamış bir
     * dağıtımda açık durmamalı.
     */
    recipeImporter: RecipeImporter? = null,
    /**
     * Adres başına kaba fren (denetim bulgusu K3). Varsayılan [rateLimiter]:
     * mevcut testler ve QA fikstürü bugünkü davranışla koşar.
     */
    ipRateLimiter: RateLimiter = rateLimiter,
    /** Adres kotasının anahtarını bulan çözücü; vekil arkasında `X-Forwarded-For` (K3). */
    clientAddressResolver: ClientAddressResolver = ClientAddressResolver.DIRECT,
    /** Servis genelinde günlük model çağrısı tavanı (K6); `null` ise tavan yok. */
    llmBudget: RateLimiter? = null,
    /**
     * Play Integrity belirteci için tek kullanımlık nonce servisi (denetim
     * bulgusu K6). Varsayılan `null`: mevcut testler ve paylaşılan anahtar modu
     * `/api/v1/auth/integrity-nonce` olmadan kırılmadan koşar.
     */
    integrityNonceService: AuthNonceService? = null,
    /** AI içerik bildirimlerinin kısa ömürlü anonim deposu (issue #235, ADR-0025). */
    contentReportStore: ContentReportStore = InMemoryContentReportStore(),
    /** Bildirim ucu için kurulum başına saatlik kötüye kullanım sınırı (issue #235). */
    reportRateLimiter: RateLimiter = InMemoryRateLimiter(
        ServerConfig.DEFAULT_REPORT_RATE_LIMIT_REQUESTS,
        ServerConfig.DEFAULT_REPORT_RATE_LIMIT_WINDOW,
    ),
    /** Bildirim ucu için IP başına saatlik ek kötüye kullanım sınırı (issue #235). */
    reportIpRateLimiter: RateLimiter = InMemoryRateLimiter(
        ServerConfig.DEFAULT_REPORT_IP_RATE_LIMIT_REQUESTS,
        ServerConfig.DEFAULT_REPORT_RATE_LIMIT_WINDOW,
    ),
    /** Desteklenen en düşük istemci `versionCode` değeri (issue #237); `null` ise kapı kapalı. */
    minSupportedVersionCode: Int? = null,
    /** Kill switch ile kapatılan özellikler (issue #237); boşsa tüm uçlar açık. */
    disabledFeatures: Set<Feature> = emptySet(),
) {
    // İstek kimliği, gecikme ve erişim satırı bu eklentide (bkz. Plugins.kt).
    install(RequestContext)
    configureSerialization()
    configureStatusPages()
    configureRouting(
        authenticator = authenticator,
        rateLimiter = rateLimiter,
        recipeGenerator = recipeGenerator,
        ingredientRecognizer = ingredientRecognizer,
        tokenIssuer = tokenIssuer,
        nonceService = nonceService,
        accountQuota = accountQuota,
        recipeImporter = recipeImporter,
        ipRateLimiter = ipRateLimiter,
        clientAddressResolver = clientAddressResolver,
        llmBudget = llmBudget,
        integrityNonceService = integrityNonceService,
        contentReportStore = contentReportStore,
        reportRateLimiter = reportRateLimiter,
        reportIpRateLimiter = reportIpRateLimiter,
        minSupportedVersionCode = minSupportedVersionCode,
        disabledFeatures = disabledFeatures,
    )
}
