import com.android.build.api.dsl.VariantDimension
import com.fridgewizard.buildlogic.ProductionConfigGate
import com.mikepenz.aboutlibraries.plugin.StrictMode
import java.io.FileInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Properties

plugins {
    // SDK seviyeleri, JDK uyumluluğu, lint sertleştirmesi, test koşucusu ve
    // test JVM yereli buradan gelir (build-logic, ADR-0017).
    id("fridgewizard.android.application")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    // Android plugin'inden **sonra** uygulanmalı: otomatik task kaydı
    // variant API'sine bağlanır (AboutLibraries v12 migration notu).
    alias(libs.plugins.aboutlibraries.android)
    // Görsel regresyon kapısı (issue #14): recordRoborazziDebug /
    // verifyRoborazziDebug / compareRoborazziDebug görevlerini kaydeder.
    alias(libs.plugins.roborazzi)
    // Baseline Profile tuketici tarafi (issue #13): uretilen profili
    // release yapisina gomer.
    alias(libs.plugins.androidx.baselineprofile)
}

/**
 * Adres tanımlı değilken kullanılan yer tutucu (issue #7, ADR-0010).
 *
 * Geçersiz bir TLD bilinçli seçildi: yanlışlıkla ağa çıkan bir build çözünürlük
 * aşamasında düşer, gerçek bir adrese sessizce bağlanmaz.
 */
val PLACEHOLDER_API_URL = "https://api.invalid/"

/**
 * Gizlilik politikasının herkese açık adresi tanımlı değilken kullanılan yer
 * tutucu (issue #9).
 *
 * `PLACEHOLDER_API_URL` ile aynı gerekçe: geçersiz bir TLD bilinçli seçildi.
 * Uygulama bu adresi **hiç açmaz** — ayarlardaki bağlantı satırı yalnız gerçek
 * bir adres yapılandırıldığında çizilir — ama yanlışlıkla açılsa bile
 * çözünürlük aşamasında düşer, rastgele bir siteye gitmez.
 */
val PLACEHOLDER_PRIVACY_POLICY_URL = "https://privacy.invalid/"

// Play Integrity zinciriyle gelen, Google tescilli lisanslı bağımlılıklar
// (issue #7). Liste bilinçli olarak dar: yeni bir bağımlılık aynı lisansla
// gelirse build kırılır ve ayrıca değerlendirilir (docs/licenses.md).
val ANDROID_SDK_LICENSED_LIBRARIES = listOf(
    "com.google.android.gms:play-services-basement",
    "com.google.android.gms:play-services-tasks",
    // Credential Manager'ın Play Services köprüsüyle gelenler (issue #103,
    // ADR-0021). Liste 4 Eyl 2026'da `prepareLibraryDefinitionsDebug`
    // çıktısından **birebir** alındı, tahminle yazılmadı: eksik satır build'i
    // kırar, fazla satır sessizce izin verir.
    //
    // `auth-api-phone` (SMS Retriever) ve `auth-blockstore` bizim çağırmadığımız
    // yeteneklerdir; `credentials-play-services-auth` onları geçişli getiriyor.
    // Ayrı ayrı dışlanamıyorlar — sağlayıcı köprüsü tek artefakt olarak geliyor.
    "com.google.android.gms:play-services-auth",
    "com.google.android.gms:play-services-auth-api-phone",
    "com.google.android.gms:play-services-auth-base",
    "com.google.android.gms:play-services-auth-blockstore",
    "com.google.android.gms:play-services-base",
    "com.google.android.gms:play-services-fido",
    "com.google.android.gms:play-services-identity-credentials",
    "com.google.android.libraries.identity.googleid:googleid",
)
val PLAY_CORE_LICENSED_LIBRARIES = listOf(
    "com.google.android.play:core-common",
    // Play In-App Updates (issue #237): Play Core SDK Terms of Service ile gelir.
    "com.google.android.play:app-update",
)
val PLAY_INTEGRITY_LIBRARIES = listOf("com.google.android.play:integrity")

/**
 * Yapılandırma girdileri `local.properties` → ortam değişkeni sırasıyla okunur.
 *
 * Dosya bir kez okunur: her çağrıda açmak yapılandırma aşamasını yavaşlatır ve
 * aynı build içinde iki farklı değer görülmesine kapı aralar.
 */
val localBuildProperties: Properties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        FileInputStream(file).use { load(it) }
    }
}

fun buildInput(propertyKey: String, envKey: String): String? =
    ProductionConfigGate.resolveBuildInput(
        localProperty = localBuildProperties.getProperty(propertyKey),
        envValue = System.getenv(envKey),
    )

/**
 * Ortam adresini `local.properties` → ortam değişkeni sırasıyla okur.
 *
 * Adresler kaynak kodda **tutulmaz**: staging adresi APK'ya gömülüp depoya
 * girerse, üretim altyapısı hakkında bilgi sürüm kontrolüne sızar (issue #7
 * kabul ölçütü: "Release APK/AAB içinde mock anahtarı, staging URL'si veya sır
 * bulunmaz"). CI bunları secret olarak enjekte eder.
 *
 * Anahtarlar: `api.url.staging` / `API_URL_STAGING`,
 * `api.url.production` / `API_URL_PRODUCTION`.
 */

/**
 * Gizlilik politikasının herkese açık adresi (issue #9).
 *
 * Adres kaynak kodda **tutulmaz**, `local.properties` ya da ortam
 * değişkeninden gelir — `environmentUrl` ile aynı gerekçe. Tanımlı değilse yer
 * tutucu kalır ve ayarlardaki bağlantı satırı hiç çizilmez: kullanıcıya
 * çalışmayan bir bağlantı göstermek, hiç göstermemekten kötüdür.
 *
 * Anahtar: `privacy.policy.url` / `PRIVACY_POLICY_URL`.
 */
fun privacyPolicyUrl(): String {
    val raw = buildInput("privacy.policy.url", "PRIVACY_POLICY_URL")
        ?: return PLACEHOLDER_PRIVACY_POLICY_URL

    // Politika adresi kullanıcıya açılan bir bağlantıdır; cleartext bir adres
    // hem release'te engelli hem de hukuki bir belge için uygunsuz.
    // Ham URL hata mesajına basılmaz (CI loglarında secret sızıntısını önler).
    require(raw.startsWith("https://")) {
        "PRIVACY_POLICY_URL (privacy.policy.url) geçersiz: https:// ile başlamalı."
    }
    return raw
}
fun environmentUrl(environment: String): String {
    val raw = buildInput("api.url.$environment", "API_URL_${environment.uppercase()}")
        ?: return PLACEHOLDER_API_URL

    // Retrofit sondaki eğik çizgiyi şart koşar; unutulması çalışma zamanında
    // anlaşılmaz bir IllegalArgumentException'a dönüşür.
    val normalized = if (raw.endsWith("/")) raw else "$raw/"

    // Cleartext release'te kapalı (ROADMAP 13.7.3); http:// bir adres
    // yapılandırılırsa build kırılmalı, çalışma zamanında sessizce
    // başarısız olmamalı. Ham URL hata mesajına basılmaz (issue #230).
    require(normalized.startsWith("https://")) {
        "API_URL_${environment.uppercase()} (api.url.$environment) geçersiz: " +
            "https:// ile başlamalı (cleartext release'te kapalıdır)."
    }
    return normalized
}

// ---------------------------------------------------------------------------
// Sertifika pinlemesi (issue #37, ADR-0016)
// ---------------------------------------------------------------------------

/**
 * Bir ortamın SPKI pin-set'i: pinler ve platform tarafından uygulanan son
 * kullanma tarihi.
 *
 * Pinler `sha256/<base64>` biçiminde tutulur — OkHttp'nin beklediği biçim.
 * Üretilen `network_security_config.xml`'e yazılırken ön ek düşürülür (NSC
 * `digest="SHA-256"` niteliğiyle aynı bilgiyi taşır).
 */
data class PinSet(val pins: List<String>, val expiration: String)

/** SHA-256 özeti 32 bayt → base64'te 43 karakter + tek dolgu. */
val PIN_PATTERN = Regex("^sha256/[A-Za-z0-9+/]{43}=$")

/**
 * Yedek anahtar zorunlu (OWASP MASVS-NETWORK-4): tek pinle çıkılan bir sürüm,
 * sunucu sertifikası acil değiştiğinde uygulamayı kendi backend'inden kilitler
 * ve düzeltmesi mağaza güncellemesi gerektirir.
 */
val MINIMUM_PIN_COUNT = 2

/** Bu eşiğin altında kalan pin-set'i build uyarır (rotasyon penceresi). */
val PIN_EXPIRATION_WARNING_DAYS = 60L

/**
 * Ortamın pin-set'ini okur ve doğrular (issue #37).
 *
 * Anahtarlar: `api.pins.<env>` / `API_PINS_<ENV>` (virgülle ayrılmış
 * `sha256/…=`), `api.pins.<env>.expiration` / `API_PINS_<ENV>_EXPIRATION`
 * (`yyyy-MM-dd`).
 *
 * **Adres varsa pin de zorunludur.** Pinlemenin klasik ölüm biçimi, go-live
 * telaşında "sonra ekleriz" listesine düşmesidir; burada gerçek bir adres
 * yapılandırıldığı anda pinsiz build yapılandırma aşamasında kırılır. Adres
 * yer tutucuyken (`https://api.invalid/`) pin aranmaz: o build zaten ağa
 * çıkmaz.
 */
fun environmentPins(environment: String, url: String): PinSet? {
    val envKey = "API_PINS_${environment.uppercase()}"
    val raw = buildInput("api.pins.$environment", envKey)
    val expiration = buildInput("api.pins.$environment.expiration", "${envKey}_EXPIRATION")

    if (raw == null) {
        require(url == PLACEHOLDER_API_URL) {
            "$environment adresi yapılandırılmış ama sertifika pini yok. " +
                "Pinsiz bir sürüm sistem CA deposuna tam güvenir (issue #37): " +
                "`api.pins.$environment` / $envKey tanımlayın. " +
                "Pin üretimi ve rotasyon: docs/pin-rotasyon-runbook.md"
        }
        return null
    }

    val pins = raw.split(',').map(String::trim).filter(String::isNotEmpty)
    val invalid = pins.filterNot(PIN_PATTERN::matches)
    require(invalid.isEmpty()) {
        "$environment pin biçimi bozuk (beklenen: sha256/<43 karakter base64>=): ${invalid.joinToString()}"
    }
    require(pins.distinct().size == pins.size) {
        "$environment pin listesinde tekrar var; aynı anahtar yedek sayılmaz: ${pins.joinToString()}"
    }
    require(pins.size >= MINIMUM_PIN_COUNT) {
        "$environment için en az $MINIMUM_PIN_COUNT pin gerekir (biri çevrimdışı yedek anahtar). " +
            "Gerekçe ve üretim adımları: docs/pin-rotasyon-runbook.md"
    }

    requireNotNull(expiration) {
        "$environment pin-set'i için son kullanma tarihi yok: " +
            "`api.pins.$environment.expiration` / ${envKey}_EXPIRATION (yyyy-MM-dd). " +
            "Tarihsiz pin-set, rotasyonu takvime bağlanmamış pin demektir."
    }
    val expirationDate = try {
        LocalDate.parse(expiration)
    } catch (e: DateTimeParseException) {
        throw GradleException("$environment pin son kullanma tarihi yyyy-MM-dd olmalı: $expiration")
    }
    val today = LocalDate.now()
    require(expirationDate.isAfter(today)) {
        "$environment pin-set'inin süresi dolmuş ($expiration). Süresi geçmiş bir pin-set'te " +
            "platform pinlemeyi **uygulamaz**: sürüm korunuyor sanılır, korunmaz. " +
            "Rotasyon: docs/pin-rotasyon-runbook.md"
    }
    val remainingDays = ChronoUnit.DAYS.between(today, expirationDate)
    if (remainingDays < PIN_EXPIRATION_WARNING_DAYS) {
        logger.warn(
            "UYARI: $environment pin-set'inin süresi $expiration tarihinde doluyor " +
                "(~$remainingDays gün). Rotasyonu başlatın: docs/pin-rotasyon-runbook.md",
        )
    }

    return PinSet(pins, expiration)
}

/**
 * Bir varyantın ağ güvenliği politikası; üretilen
 * `network_security_config.xml` bundan yazılır.
 *
 * [cleartextHosts] yalnız debug'da doludur (QA mock backend). [pinnedHost]
 * boşsa o varyantta pinleme yoktur — pin yapılandırılmamış release/staging
 * derlemesi (yer tutucu adres) ve debug bu durumdadır.
 */
data class NetworkSecurityPolicy(
    val cleartextHosts: List<String>,
    val pinnedHost: String,
    val pins: List<String>,
    val pinExpiration: String,
)

fun networkSecurityPolicy(url: String, pinSet: PinSet?): NetworkSecurityPolicy = when (pinSet) {
    null -> NetworkSecurityPolicy(emptyList(), "", emptyList(), "")
    else -> NetworkSecurityPolicy(
        cleartextHosts = emptyList(),
        // Pin, bağlanılan konağın **tam** adına yazılır; alt alan adları
        // kapsanmaz. OkHttp pinleyicisi de aynı deseni kullanır (ADR-0016):
        // iki katman farklı konak kümesi pinleseydi biri diğerini sessizce
        // etkisiz bırakabilirdi.
        pinnedHost = requireNotNull(URI(url).host) {
            "API adresi geçersiz: konak adı çözülemedi."
        },
        pins = pinSet.pins,
        pinExpiration = pinSet.expiration,
    )
}

val stagingUrl = environmentUrl("staging")
val productionUrl = environmentUrl("production")
val privacyUrl = privacyPolicyUrl()

// Üretim yapılandırma kapısı (issue #230): `requireReleaseSigning` ile aynı
// kalıp. `-PrequireProductionConfig=true` verildiğinde üretim girdileri
// (`API_URL_PRODUCTION`, `PRIVACY_POLICY_URL` ve `-PsignInEnabled` kararıyla
// birlikte `GOOGLE_WEB_CLIENT_ID`) eksik ya da yer tutucudaysa derleme
// yapılandırma aşamasında kırılır. Bayrak kapalıyken yerel `assembleRelease`
// (R8 doğrulaması) ve nightly `release-build` yer tutucu adreslerle çalışır.
val requireProductionConfig = providers.gradleProperty("requireProductionConfig")
    .map(String::toBoolean)
    .getOrElse(false)
val signInEnabledProperty = providers.gradleProperty("signInEnabled").orNull

try {
    ProductionConfigGate.validate(
        requireProductionConfig = requireProductionConfig,
        productionApiUrl = productionUrl,
        privacyPolicyUrl = privacyUrl,
        signInEnabled = signInEnabledProperty,
        googleWebClientId = buildInput("google.web.client.id", "GOOGLE_WEB_CLIENT_ID").orEmpty(),
    )
} catch (e: IllegalArgumentException) {
    throw GradleException(e.message ?: "Üretim yapılandırması eksik.", e)
}

val networkSecurityPolicies: Map<String, NetworkSecurityPolicy> = mapOf(
    // Debug QA mock backend'i cihazda `localhost:8090` üzerinden konuşur
    // (`adb reverse`); instrumented testler de MockWebServer'ı orada ayağa
    // kaldırır. Cleartext muafiyeti bu iki konakla sınırlı — base-config
    // debug'da da kapalı.
    "debug" to NetworkSecurityPolicy(listOf("localhost", "127.0.0.1"), "", emptyList(), ""),
    "staging" to networkSecurityPolicy(stagingUrl, environmentPins("staging", stagingUrl)),
    "release" to networkSecurityPolicy(productionUrl, environmentPins("production", productionUrl)),
)

/**
 * Baseline Profile eklentisi (issue #13) her release benzeri build type için
 * iki türev üretir: `nonMinified…` (profil üretimi — R8 kapalı) ve `benchmark…`
 * (ölçüm). Türev, taban build type'ın ağ politikasını **aynen** devralır:
 * ölçüm yapısı üretimden farklı bir ağ davranışıyla derlenirse ölçülen sayı
 * kullanıcının gördüğü sayı olmaz.
 *
 * Eşleme adla yapılır ama kapı açık kalır — tanınmayan bir build type hâlâ
 * build'i durdurur (aşağıdaki `onVariants`).
 */
fun basePolicyBuildType(buildType: String?): String? = when {
    buildType == null -> null

    buildType.startsWith("nonMinified") ->
        buildType.removePrefix("nonMinified").replaceFirstChar(Char::lowercaseChar)

    buildType.startsWith("benchmark") ->
        buildType.removePrefix("benchmark").replaceFirstChar(Char::lowercaseChar)

    else -> buildType
}

/**
 * Pin yapılandırmasını çalışma zamanına taşır: OkHttp `CertificatePinner`
 * bu alanlardan kurulur (`CertificatePinningConfig`). Platform yapılandırması
 * (NSC) ile aynı [NetworkSecurityPolicy] nesnesinden beslendiği için iki
 * katman ayrışamaz.
 */
fun VariantDimension.pinBuildConfigFields(policy: NetworkSecurityPolicy) {
    buildConfigField("String", "API_PIN_HOST", "\"${policy.pinnedHost}\"")
    buildConfigField("String", "API_PINS", "\"${policy.pins.joinToString(",")}\"")
    // Yalnız denetim içindir (PinExpirationTest); çalışma zamanı davranışına
    // girmez — OkHttp katmanının süre sonu sübabı bilinçli olarak yoktur.
    buildConfigField("String", "API_PINS_EXPIRATION", "\"${policy.pinExpiration}\"")
}

/**
 * Google ile giriş için **web** istemci kimliği (issue #103, ADR-0021).
 *
 * Android istemci kimliği DEĞİL: `setServerClientId` web client ID ister ve ID
 * token'ın `aud` talebi ona eşit olur. Sunucu tam olarak bunu doğruluyor.
 *
 * Tanımlı değilse boş string kalır ve giriş ekranı özelliği kapatır
 * (`isSignInAvailable = false`) — `USE_REMOTE_RECIPES`'in adresin varlığından
 * türemesiyle aynı mantık: yanlış yapılandırılmış bir sürüm çalışma zamanında
 * sessizce bozulmaz, yeteneği kapatır.
 *
 * Sır değildir (APK'dan zaten okunabilir) ama kaynak koda yazılmaz: depodaki
 * disiplin, adreslerin bile `local.properties`/env'den gelmesi.
 */
fun VariantDimension.googleSignInBuildConfigField(
    buildType: String,
    allowDevOverride: Boolean = false,
) {
    val clientId = ProductionConfigGate.resolveGoogleWebClientId(
        buildType = buildType,
        signInEnabled = signInEnabledProperty,
        configuredClientId = buildInput("google.web.client.id", "GOOGLE_WEB_CLIENT_ID").orEmpty(),
    )
    buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"" + clientId + "\"")

    // Play dışı kurulumda (adb install) Play Integrity cloud proje numarası
    // ister; Play kurulumunda gerekmez ve boş bırakılır. Numara, OAuth client
    // ID'sinin sayısal önekidir. Kaynak kodda tutulmaz.
    val projectNumber = buildInput("google.cloud.project.number", "GOOGLE_CLOUD_PROJECT_NUMBER")
        ?.toLongOrNull() ?: 0L
    buildConfigField("long", "GOOGLE_CLOUD_PROJECT_NUMBER", projectNumber.toString() + "L")

    // Geliştirici anahtarı: debug'da giriş yüzeyini **görünür** kılar.
    //
    // Debug `AUTH_MODE=shared-key` ile derlenir ve o modda sunucu `/auth/nonce`
    // yayımlamaz; bu yüzden giriş normalde kapalıdır. Ama kapalı olması
    // özelliğin yerelde hiç gözden geçirilememesi anlamına geliyordu — ekranı
    // görmek için kaynağı elle yamalamak gerekiyordu, ki bu yanlışlıkla
    // commit'lenmeye açık bir alışkanlık.
    //
    // Anahtar **yalnız debug'da** okunur; staging ve release'te sabit `false`.
    // Değeri `local.properties`'ten gelir (gitignore'da), yani depoya giremez.
    // Açıldığında düğme görünür ama **çalışmaz**: nonce çağrısı 404 döner ve
    // ekran hatayı gösterir. Amaç zaten arayüzü ve hata yolunu görmek.
    val devOverride = allowDevOverride &&
        buildInput("google.signin.dev", "GOOGLE_SIGNIN_DEV")?.toBoolean() == true
    buildConfigField("boolean", "GOOGLE_SIGN_IN_DEV_OVERRIDE", devOverride.toString())
}

android {
    // compileSdk / minSdk / targetSdk, JDK uyumluluğu, lint sertleştirmesi ve
    // test koşucusu `fridgewizard.android.application` convention plugin'inden
    // gelir (build-logic/…/AndroidApplicationConventionPlugin.kt).
    namespace = "com.fridgewizard.app"

    // Release imzalama girdileri: yerelde `local.properties` (gitignore'da),
    // CI'da ortam değişkenleri (GitHub Actions secrets).
    //
    // `-PrequireReleaseSigning=true` verildiğinde girdiler eksikse yapılandırma
    // aşamasında kırılır. Bayrak olmadan imzasız çıktıya izin verilir; bu bilinçli:
    // R8/shrinker doğrulaması için koşulan `assembleRelease` (CLAUDE.md § toolchain)
    // keystore olmadan da çalışabilmeli. Release pipeline'ı bayrağı hep verir —
    // aksi halde yanlış secret'la imzasız AAB üretilip yayımlanabilirdi.
    val requireReleaseSigning = providers.gradleProperty("requireReleaseSigning")
        .map(String::toBoolean)
        .getOrElse(false)

    val releaseProps = Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) {
            FileInputStream(file).use { load(it) }
        }
    }

    fun signingInput(envName: String, propertyName: String): String? =
        (System.getenv(envName) ?: releaseProps.getProperty(propertyName))?.takeIf { it.isNotBlank() }

    signingConfigs {
        create("release") {
            val ksPath = signingInput("RELEASE_KEYSTORE_FILE", "release.storeFile")
            val ksFile = ksPath?.let { file(it) }

            when {
                ksFile != null && ksFile.exists() -> {
                    storeFile = ksFile
                    // Keystore varken parolayı boş stringe düşürmek, AGP'de
                    // anlaşılmaz bir "keystore password was incorrect" hatasına
                    // dönüşürdü; eksik girdiyi burada adıyla söylüyoruz.
                    storePassword = signingInput("RELEASE_KEYSTORE_PASSWORD", "release.storePassword")
                        ?: throw GradleException(
                            "Release keystore bulundu ($ksPath) ama parolası yok: " +
                                "RELEASE_KEYSTORE_PASSWORD ya da local.properties'te release.storePassword tanımlayın.",
                        )
                    keyAlias = signingInput("RELEASE_KEY_ALIAS", "release.keyAlias") ?: "upload"
                    keyPassword = signingInput("RELEASE_KEY_PASSWORD", "release.keyPassword")
                        ?: throw GradleException(
                            "Release keystore bulundu ($ksPath) ama anahtar parolası yok: " +
                                "RELEASE_KEY_PASSWORD ya da local.properties'te release.keyPassword tanımlayın.",
                        )
                }

                requireReleaseSigning -> throw GradleException(
                    "requireReleaseSigning=true ama upload keystore çözülemedi " +
                        "(RELEASE_KEYSTORE_FILE / release.storeFile" +
                        (ksPath?.let { " → '$it' dosyası yok" } ?: " tanımlı değil") +
                        "). İmzasız release çıktısı üretilmeyecek — bkz. docs/release-signing.md.",
                )
            }
        }
    }

    defaultConfig {
        applicationId = "com.fridgewizard.app"
        // Sürüm politikası: CONTRIBUTING.md § Sürümleme.
        // versionCode her Play yüklemesinde monoton artar (Play zorunluluğu).
        // versionName SemVer: MAJOR.MINOR.PATCH (ör. 1.0.0, 1.1.0, 1.1.1).
        // Artış yalnız release/* dalında, geliştirici tarafından yapılır.
        versionCode = 1
        versionName = "1.0.0"

        // Gizlilik politikası adresi (issue #9). Tüm varyantlarda aynı: politika
        // ortama göre değişmiyor. Yer tutucu kaldığında ayarlardaki bağlantı
        // satırı çizilmez.
        buildConfigField(
            "String",
            "PRIVACY_POLICY_URL",
            "\"" + privacyUrl + "\"",
        )
    }

    buildTypes {
        debug {
            enableUnitTestCoverage = true
            // Pseudo-locale (en-XA / ar-XB) QA koşuları: taşma, çevrilmemiş
            // kaynak ve RTL smoke kontrolleri için (issue #27).
            isPseudoLocalesEnabled = true
            // QA mock backend'e erişim: cihazda `adb reverse tcp:8090 tcp:8090`
            // ile localhost host makineye yönlenir (emülatör + fiziksel cihazda
            // aynı şekilde çalışır; 10.0.2.2 bazı emülatör ağ yığınlarında güvenilmez).
            buildConfigField("String", "API_BASE_URL", "\"http://localhost:8090/\"")
            // Debug, kontratı gerçek HTTP üzerinden test etmek için Remote repository kullanır.
            buildConfigField("boolean", "USE_REMOTE_RECIPES", "true")
            // Yalnız QA mock fikstürünün anahtarı; bilerek açık, üretimde geçersiz (README).
            buildConfigField("String", "QA_MOCK_API_KEY", "\"dev-mock-key\"")
            // Debug normalde QA mock fikstürünün `X-API-Key` sözleşmesini
            // kullanır. `local.properties`'te `auth.mode.debug=integrity-token`
            // verilirse üretim yoluna geçer: ADR-0021'in "geliştirici akışı"
            // olarak yazdığı yol — yerelde `PermissiveIntegrityVerifier` ile
            // koşan gerçek BFF'e bağlanıp giriş akışını uçtan uca denemek için.
            //
            // Yalnız debug varyantında okunur; staging ve release sabit
            // `integrity-token`. Değer gitignore'daki dosyadan geldiği için
            // depoya giremez ve CI'da hiç görünmez.
            val debugAuthMode = buildInput("auth.mode.debug", "AUTH_MODE_DEBUG") ?: "shared-key"
            require(debugAuthMode in setOf("shared-key", "integrity-token")) {
                "auth.mode.debug geçersiz: '$debugAuthMode' (beklenen: shared-key | integrity-token)"
            }
            buildConfigField("String", "AUTH_MODE", "\"" + debugAuthMode + "\"")
            // QA mock'u cleartext HTTP konuşur; pinlenecek TLS oturumu yok.
            googleSignInBuildConfigField(buildType = "debug", allowDevOverride = true)
            pinBuildConfigFields(networkSecurityPolicies.getValue("debug"))
        }

        /**
         * Staging (issue #7, ADR-0010).
         *
         * `initWith(release)` bilinçli: R8, kaynak küçültme ve cleartext
         * kapalılığı staging'de de geçerli olmalı ki üretimde ilk kez
         * karşılaşılan bir R8 kırılması olmasın. Farkı yalnız adres, kimlik
         * doğrulama modu ve ayrı `applicationId` son ekidir — aynı cihazda
         * production sürümüyle yan yana kurulabilir.
         */
        create("staging") {
            initWith(getByName("release"))
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            matchingFallbacks += listOf("release")

            buildConfigField("String", "API_BASE_URL", "\"$stagingUrl\"")
            buildConfigField("boolean", "USE_REMOTE_RECIPES", "true")
            buildConfigField("String", "QA_MOCK_API_KEY", "\"\"")
            buildConfigField("String", "AUTH_MODE", "\"integrity-token\"")
            googleSignInBuildConfigField(buildType = "staging")
            pinBuildConfigFields(networkSecurityPolicies.getValue("staging"))
        }

        release {
            // R8: kod + kaynak küçültme ve karartma (ROADMAP 13.7.3).
            // Not: AGP 9'un `optimization.enable` DSL'i deneysel bayrak istiyor
            // (android.r8.gradual.support); kararlı klasik DSL tercih edildi.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // storeFile yalnız imzalama girdileri çözülebildiğinde doludur.
            // Boş kalması ancak `requireReleaseSigning` kapalıyken mümkündür
            // (yerel R8 doğrulaması); release pipeline'ında bayrak açık olduğu
            // için buraya imzasız bir yapılandırmayla gelinemez.
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null) {
                signingConfig = releaseSigning
            }
            // Üretim adresi kaynak kodda **sabit değildir** (issue #7, ADR-0010):
            // `local.properties` ya da ortam değişkeninden gelir. Tanımlı
            // değilse `https://api.invalid/` yer tutucusu kalır ve aşağıdaki
            // `USE_REMOTE_RECIPES` false olur — yani yanlışlıkla geçersiz
            // adrese bağlanan bir release üretilemez.
            buildConfigField("String", "API_BASE_URL", "\"$productionUrl\"")
            // Gerçek adres yapılandırılmadıkça release deterministik fake kullanır.
            // Bu bayrak artık elle çevrilmiyor; adresin varlığından türüyor.
            buildConfigField("boolean", "USE_REMOTE_RECIPES", "${productionUrl != PLACEHOLDER_API_URL}")
            buildConfigField("String", "QA_MOCK_API_KEY", "\"\"")
            buildConfigField("String", "AUTH_MODE", "\"integrity-token\"")
            googleSignInBuildConfigField(buildType = "release")
            pinBuildConfigFields(networkSecurityPolicies.getValue("release"))
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        // Room migration testleri sürüm kontrolündeki şemaları asset olarak okur.
        getByName("androidTest") {
            assets.srcDir("$projectDir/schemas")
        }
        // Build-logic içindeki saf Kotlin kapıları (ör. ProductionConfigGate,
        // issue #230) birim testlerinde doğrudan çağrılarak sınanır.
        //
        // Dizin `kotlin` kaynak kümesine eklenir, `java`'ya değil: AGP 9'un
        // yerleşik Kotlin derlemesi `.kt` dosyalarını yalnız Kotlin kaynak
        // kümesinden toplar; `java.srcDir` sessizce yok sayılır ve test
        // "Unresolved reference" ile derlenmez.
        //
        // Bilinen sınırlama: aynı dizin `build-logic` `main` kümesinde de yer
        // aldığından Android Studio/IntelliJ sync'te yinelenen kaynak kökü
        // (duplicate content root) uyarısı verebilir; Gradle CLI ve lint etkilenmez.
        getByName("test") {
            kotlin.srcDir("$rootDir/build-logic/convention/src/gate/kotlin")
        }
    }

    testOptions {
        unitTests {
            // Robolectric (dolayısıyla Roborazzi) gerçek kaynakları okur:
            // renk, dize ve boyutlar derlenmiş `resources.ap_`'tan gelir.
            // Kapalıyken ekran görüntüleri kaynaksız çizilir (issue #14).
            isIncludeAndroidResources = true
        }
        managedDevices {
            // CI cihaz testleri (issue #5): nightly device-tests workflow'u
            // `ciPixel8DebugAndroidTest` koşar. ATD imajı test için budanmış,
            // CI'da hızlı ve deterministiktir. Yerelde de aynı görev koşulabilir.
            localDevices {
                create("ciPixel8") {
                    device = "Pixel 8"
                    apiLevel = 34
                    systemImageSource = "aosp-atd"
                    // AGP 10.0'da varsayilan "arm64-v8a"ya geciyor; aosp-atd
                    // imaji NDK translation desteklemedigi icin o testler
                    // kosamaz. Mevcut davranisi sabitle (AGP uyarisi).
                    testedAbi = "x86_64"
                }

                // Büyük ekran matrisi (issue #26). Nightly'ye **eklenmedi**:
                // her emülatör runner'da 7.2 GB userdata istiyor ve nightly
                // zaten disk açarak koşuyor (device-tests.yml). Elle tetiklenir:
                // Actions → Device Tests → gradle_task girdisi.
                create("ciPixelTablet") {
                    device = "Pixel Tablet"
                    apiLevel = 34
                    systemImageSource = "aosp-atd"
                    testedAbi = "x86_64"
                }
                create("ciPixelFold") {
                    // Açık (iç ekran) hâli. Katlanmış dış ekran GMD ile taklit
                    // edilemez; o yüzey JVM matrisindeki dar profille denetleniyor
                    // (AdaptiveMatrix "telefon-dar-mdpi").
                    device = "Pixel Fold"
                    apiLevel = 34
                    systemImageSource = "aosp-atd"
                    testedAbi = "x86_64"
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// network_security_config.xml üretimi (issue #37, ADR-0016)
// ---------------------------------------------------------------------------

/**
 * Ağ güvenliği yapılandırmasını varyant başına üretir.
 *
 * Dosya neden depoda **statik durmuyor**: pin-set üretim konak adını içerir ve
 * adresler bilinçli olarak sürüm kontrolüne girmiyor (issue #7 kabul ölçütü).
 * Statik bir XML, `local.properties`'ten okunan adresi ilk commit'te sızdırırdı.
 * Üretim ayrıca tek kaynak garantisi verir: NSC ile OkHttp pinleyicisi aynı
 * [NetworkSecurityPolicy] nesnesinden yazılır.
 */
abstract class GenerateNetworkSecurityConfig : DefaultTask() {

    /** Cleartext'e izin verilen konaklar (yalnız debug: QA mock backend). */
    @get:Input
    abstract val cleartextHosts: ListProperty<String>

    /** Pinlenecek konak; boşsa pin-set yazılmaz. */
    @get:Input
    abstract val pinnedHost: Property<String>

    /** `sha256/<base64>` biçiminde pinler. */
    @get:Input
    abstract val pins: ListProperty<String>

    /** `yyyy-MM-dd`; platform bu tarihten sonra pinlemeyi uygulamaz. */
    @get:Input
    abstract val pinExpiration: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val xml = buildString {
            appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
            appendLine("<!--")
            appendLine("  ÜRETİLEN DOSYA — elle düzenlemeyin.")
            appendLine("  Kaynak: app/build.gradle.kts (issue #37, ADR-0016).")
            appendLine("  Pin rotasyonu: docs/pin-rotasyon-runbook.md")
            appendLine("-->")
            appendLine("<network-security-config>")
            // Cleartext politikasının tek kaynağı burasıdır; manifest'teki
            // usesCleartextTraffic bu dosya varken zaten yok sayılır.
            appendLine("""    <base-config cleartextTrafficPermitted="false" />""")

            val cleartext = cleartextHosts.get()
            if (cleartext.isNotEmpty()) {
                appendLine("""    <domain-config cleartextTrafficPermitted="true">""")
                cleartext.forEach {
                    appendLine("""        <domain includeSubdomains="false">$it</domain>""")
                }
                appendLine("    </domain-config>")
            }

            val host = pinnedHost.get()
            if (host.isNotEmpty()) {
                appendLine("    <domain-config>")
                appendLine("""        <domain includeSubdomains="false">$host</domain>""")
                appendLine("""        <pin-set expiration="${pinExpiration.get()}">""")
                pins.get().forEach {
                    // NSC pini ön eksiz taşır; algoritma digest niteliğinde.
                    appendLine("""            <pin digest="SHA-256">${it.removePrefix("sha256/")}</pin>""")
                }
                appendLine("        </pin-set>")
                appendLine("    </domain-config>")
            }
            appendLine("</network-security-config>")
        }

        val target = outputDirectory.get().asFile.resolve("xml/network_security_config.xml")
        target.parentFile.mkdirs()
        target.writeText(xml)
    }
}

androidComponents {
    onVariants { variant ->
        // Politikası olmayan bir build type eklenirse build burada durur:
        // sessizce pinsiz ve cleartext politikası tanımsız bir sürüm çıkmasın.
        val policy = networkSecurityPolicies[basePolicyBuildType(variant.buildType)]
            ?: throw GradleException(
                "'${variant.buildType}' build type'ı için ağ güvenliği politikası tanımlı değil " +
                    "(app/build.gradle.kts → networkSecurityPolicies, issue #37).",
            )
        val generateTask = tasks.register<GenerateNetworkSecurityConfig>(
            "generate${variant.name.replaceFirstChar(Char::uppercaseChar)}NetworkSecurityConfig",
        ) {
            group = "build"
            description = "${variant.name} varyantı için network_security_config.xml üretir."
            cleartextHosts.set(policy.cleartextHosts)
            pinnedHost.set(policy.pinnedHost)
            pins.set(policy.pins)
            pinExpiration.set(policy.pinExpiration)
        }
        variant.sources.res?.addGeneratedSourceDirectory(
            generateTask,
            GenerateNetworkSecurityConfig::outputDirectory,
        )
    }
}

ksp {
    // Room şemaları migration testleri için sürüm kontrolünde tutulur (ROADMAP 13.7.1).
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Uygulama içi OSS lisans bildirimleri + copyleft denetimi (issue #19).
// Bu blok yalnız ekranı beslemekle kalmaz, aynı zamanda "GPL/LGPL bağımlılık
// var mı" taramasını kalıcı bir build guard'ına çevirir: allowedLicenses
// dışında bir lisans görülürse derleme kırılır. Denetim sonucu ve gerekçesi
// docs/licenses.md'de.
aboutLibraries {
    collect {
        // Uzaktan lisans çekme kapalı: CI ile yerel derleme aynı sonucu
        // vermeli ve ağ erişimi olmayan koşuda build sessizce zayıflamamalı.
        fetchRemoteLicense = false
    }
    library {
        // Lisans bilgisi olmayan bağımlılık sessizce geçmesin — denetimin
        // anlamı kalmazdı.
        requireLicense = true
    }
    license {
        // 8 Ağu 2026 denetiminde release varyantında görülen lisansların
        // tamamı. Yeni bir bağımlılık başka bir lisans (özellikle GPL/LGPL/
        // AGPL) getirirse build burada durur ve karar bilinçli verilir.
        allowedLicenses.addAll("Apache-2.0", "MIT", "BSD-3-Clause")

        // Google'ın tescilli SDK lisansları (issue #7). Bunlar açık kaynak
        // **değildir** ama copyleft de değildir: kullanımı Play ekosistemiyle
        // sınırlar, bizim kodumuza bulaşmaz ve MIT lisansımızı etkilemez.
        // Play Integrity'nin alternatifi yok — cihaz bütünlüğü sinyali yalnız
        // Google tarafından üretilebiliyor. Gerekçe docs/licenses.md'de.
        //
        // Kütüphane bazında izin veriliyor, lisans bazında değil: aynı lisansla
        // gelen başka bir bağımlılık yine build'i kırar ve ayrıca değerlendirilir.
        allowedLicensesMap.put("ASDKL", ANDROID_SDK_LICENSED_LIBRARIES)
        allowedLicensesMap.put("PCSDKToS", PLAY_CORE_LICENSED_LIBRARIES)
        allowedLicensesMap.put("Play Integrity API Terms of Service", PLAY_INTEGRITY_LIBRARIES)

        strictMode = StrictMode.FAIL
    }
}

// Compose derleyici metrikleri (issue #13).
//
// Derleyici, her `@Composable` için "atlanabilir mi" (skippable) ve her
// parametre tipi için "kararlı mı" (stable) bilgisini üretebilir. Kararsız bir
// parametre, değeri değişmemiş olsa bile fonksiyonun her recomposition'da
// yeniden çalışması demektir — sessiz bir performans sızıntısı.
//
// **Varsayılan olarak kapalı, bilinçli.** Rapor üretimi her Kotlin derlemesine
// ek iş ekler ve çıktısı `build/` altına yazılır; her PR'da koşacak bir kapı
// değil, ölçüm istendiğinde açılan bir mercek:
//
//     gradlew.bat :app:compileDebugKotlin -PcomposeMetrics=true --rerun-tasks
//
// `--rerun-tasks` **zorunlu.** Rapor derleyici tarafından yazılır; Kotlin
// derlemesi UP-TO-DATE kalırsa build yeşil biter ve `compose-reports/` hiç
// oluşmaz. Bayrağı ilk açtığımızda tam olarak bu oldu: `assembleDebug` 1m56s
// koştu, hiçbir rapor üretmedi ve sessizce başarılı göründü.
//
// Çıktı: `app/build/compose-metrics/` ve `app/build/compose-reports/`.
// Okuma yöntemi ve ölçülen taban değerler `TEST_LOG.md`'de.
composeCompiler {
    if (providers.gradleProperty("composeMetrics").orNull == "true") {
        metricsDestination = layout.buildDirectory.dir("compose-metrics")
        reportsDestination = layout.buildDirectory.dir("compose-reports")
    }
}

dependencies {
    // ADR-0006: istemci ile üretim backend'inin ortak sözleşmesi (ölçü birimleri).
    implementation(project(":shared"))
    // ADR-0017: alan modeli ve ortak yardımcılar Android'den bağımsız modüllerde.
    implementation(project(":core:model"))
    implementation(project(":core:common"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    // Uygulama içi dil seçimi (per-app locale) API 24-32'de AppCompat ister.
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    // Açılışta başlangıç hedefi okunana kadar sistem açılış ekranını korur (issue #239).
    implementation(libs.androidx.core.splashscreen)
    // Baseline Profile'i cihazda kurar (issue #13). Profil APK'ya gomulse bile
    // bu kutuphane olmadan calisma zamaninda **uygulanmaz** — yani olculen
    // kazanc kullaniciya hic ulasmazdi.
    implementation(libs.androidx.profileinstaller)
    // Profilin **kaynagi**: bu bagimlilik olmadan `generateReleaseBaselineProfile`
    // sessizce hicbir sey yapmaz (eklenti yalnizca uyarir).
    "baselineProfile"(project(":macrobenchmark"))
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.windowsize)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    // Kayıtlı liste pencerelenerek okunur (issue #34): room-paging DAO'ya
    // PagingSource döndürtür, paging-compose LazyPagingItems'ı sağlar.
    implementation(libs.androidx.room.paging)
    implementation(libs.androidx.paging.runtime.ktx)
    implementation(libs.androidx.paging.compose)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)
    // İstemci bütünlük kanıtı (issue #7): Play Integrity belirteci alınıp
    // BFF'in kısa ömürlü erişim belirteciyle takas edilir (ADR-0008).
    implementation(libs.play.integrity)
    // Zorunlu uygulama güncellemesi (issue #237): 426 yanıtında IMMEDIATE akışı.
    implementation(libs.play.app.update)
    // "Google ile Giriş" (issue #103, ADR-0021). Play Integrity "bu gerçek
    // uygulamamız mı", Credential Manager "hangi hesap" sorusunu yanıtlar; iki
    // ayrı soru, ikisi de gerekli.
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.aboutlibraries.compose)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    // Örnek tarif fikstürü `:core:model` ile birlikte yayımlanır (ADR-0017):
    // aynı `sampleRecipe` hem model testlerinde hem `:app` testlerinde okunur.
    testImplementation(testFixtures(project(":core:model")))
    // Görsel regresyon (issue #14, ADR-0012): ekran görüntüleri JVM'de üretilir,
    // emülatör gerekmez — bu sayede kapı `build-test-lint` içinde koşabiliyor.
    testImplementation(libs.androidx.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    // Sertifika pinlemesi kapısı (issue #37): kendinden imzalı sertifikayla
    // gerçek TLS el sıkışması kurar; pin uyuşmazlığı taklit edilerek değil
    // yaşanarak doğrulanır.
    testImplementation(libs.okhttp.tls)
    testImplementation(libs.androidx.datastore.preferences.core)
    // PagingData akışlarını listeye indirger (asSnapshot) — issue #34.
    testImplementation(libs.androidx.paging.testing)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
    // Uçtan uca instrumented testler tarif backend'ini cihaz içinde ayağa
    // kaldırır (issue #48) — CI'da host'a bağımlılık kalmaz.
    androidTestImplementation(libs.okhttp.mockwebserver)
}

// ---------------------------------------------------------------------------
// Geliştirici kolaylığı: Android Studio'da ▶ Run (installDebug) tek adımda
// çalışsın diye QA mock backend otomatik başlatılır ve adb reverse otomatik
// kurulur. Yalnız yerel debug kurulumuna ve cihaz testlerine bağlanır;
// assemble/release/CI görevlerini etkilemez. Backend kurulamazsa build
// kırılmaz, uyarı verilir (uygulama açılır ama tarif isteği ağ hatası döner).
// ---------------------------------------------------------------------------

// Not: Değerler configuration cache uyumu için task kayıt bloğu içinde yerel
// değişkene alınır (script nesnesi doLast closure'ına sızmamalı).

val startQaMockBackend = tasks.register("startQaMockBackend") {
    group = "dev"
    description = "QA mock backend (port 8090) ayakta değilse arka planda başlatır."
    val qaMockPort = 8090
    val qaMockServerPath = rootProject.file("qa/mock-backend/server.mjs").absolutePath
    val qaMockLogPath = rootProject.layout.buildDirectory.file("qa-mock-backend.log").get().asFile.absolutePath
    doLast {
        fun isQaMockUp(): Boolean {
            return try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", qaMockPort), 750)
                    true
                }
            } catch (_: Exception) {
                false
            }
        }
        if (isQaMockUp()) {
            logger.lifecycle("QA mock backend zaten ayakta (port $qaMockPort).")
            return@doLast
        }
        try {
            val logFile = File(qaMockLogPath)
            logFile.parentFile.mkdirs()
            ProcessBuilder("node", qaMockServerPath)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(logFile))
                .start()
            Thread.sleep(1500)
            if (isQaMockUp()) {
                logger.lifecycle("QA mock backend başlatıldı (port $qaMockPort, log: $qaMockLogPath).")
            } else {
                logger.warn("UYARI: QA mock backend başlatıldı ama port $qaMockPort henüz yanıt vermiyor; log: $qaMockLogPath")
            }
        } catch (e: IOException) {
            logger.warn("UYARI: QA mock backend başlatılamadı (Node.js kurulu mu?): ${e.message}")
            logger.warn("Elle başlatma: node qa/mock-backend/server.mjs — aksi halde tarif isteği ağ hatası verir.")
        }
    }
}

val adbReverseQaMock = tasks.register("adbReverseQaMock") {
    group = "dev"
    description = "Bağlı tüm cihazlarda adb reverse tcp:8090 kurar."
    val qaMockPort = 8090
    val adbExecutable = androidComponents.sdkComponents.adb
    doLast {
        fun run(vararg cmd: String): Pair<Int, String> {
            val process = ProcessBuilder(*cmd).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText().trim()
            return process.waitFor() to output
        }
        val adbPath = adbExecutable.get().asFile.absolutePath
        val (devicesExit, devicesOut) = run(adbPath, "devices")
        if (devicesExit != 0) {
            logger.warn("UYARI: adb devices başarısız, reverse kurulamadı: $devicesOut")
            return@doLast
        }
        val serials = devicesOut.lines().drop(1).mapNotNull { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size >= 2 && parts[1] == "device") parts[0] else null
        }
        if (serials.isEmpty()) {
            logger.warn("UYARI: bağlı cihaz yok; adb reverse kurulamadı.")
            return@doLast
        }
        serials.forEach { serial ->
            val (exit, out) = run(adbPath, "-s", serial, "reverse", "tcp:$qaMockPort", "tcp:$qaMockPort")
            if (exit == 0) {
                logger.lifecycle("adb reverse hazır: $serial ← localhost:$qaMockPort")
            } else {
                logger.warn("UYARI: adb reverse başarısız ($serial): $out")
            }
        }
    }
}

tasks.register("devUp") {
    group = "dev"
    description = "Debug çalıştırma önkoşullarını kurar: QA mock backend + adb reverse."
    dependsOn(startQaMockBackend, adbReverseQaMock)
}

// ▶ Run (installDebug) host'taki QA mock backend'e muhtaçtır.
//
// Cihaz testleri bilerek dışarıda: instrumented testler tarif backend'ini
// MockWebServer ile cihazın kendi içinde 8090'da ayağa kaldırır (issue #48).
// `adb reverse tcp:8090` cihaz tarafında aynı portu tuttuğu için burada
// kurulsaydı MockWebServer bağlanamazdı. Bu ayrım sayesinde instrumented
// testler yerelde ve GMD'de aynı şekilde, host'tan bağımsız koşar.
tasks.matching { it.name == "installDebug" }.configureEach {
    dependsOn(startQaMockBackend, adbReverseQaMock)
}