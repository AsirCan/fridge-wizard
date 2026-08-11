import com.mikepenz.aboutlibraries.plugin.StrictMode
import java.io.FileInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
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
}

val projectJavaVersion = JavaVersion.toVersion(libs.versions.jdk.get())

/**
 * Adres tanımlı değilken kullanılan yer tutucu (issue #7, ADR-0010).
 *
 * Geçersiz bir TLD bilinçli seçildi: yanlışlıkla ağa çıkan bir build çözünürlük
 * aşamasında düşer, gerçek bir adrese sessizce bağlanmaz.
 */
val PLACEHOLDER_API_URL = "https://api.invalid/"

// Play Integrity zinciriyle gelen, Google tescilli lisanslı bağımlılıklar
// (issue #7). Liste bilinçli olarak dar: yeni bir bağımlılık aynı lisansla
// gelirse build kırılır ve ayrıca değerlendirilir (docs/licenses.md).
val ANDROID_SDK_LICENSED_LIBRARIES = listOf(
    "com.google.android.gms:play-services-basement",
    "com.google.android.gms:play-services-tasks",
)
val PLAY_CORE_LICENSED_LIBRARIES = listOf("com.google.android.play:core-common")
val PLAY_INTEGRITY_LIBRARIES = listOf("com.google.android.play:integrity")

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
fun environmentUrl(environment: String): String {
    val propertyKey = "api.url.$environment"
    val envKey = "API_URL_${environment.uppercase()}"

    val localProperties = Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) {
            FileInputStream(file).use { load(it) }
        }
    }

    val raw = (localProperties.getProperty(propertyKey) ?: System.getenv(envKey))
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?: return PLACEHOLDER_API_URL

    // Retrofit sondaki eğik çizgiyi şart koşar; unutulması çalışma zamanında
    // anlaşılmaz bir IllegalArgumentException'a dönüşür.
    val normalized = if (raw.endsWith("/")) raw else "$raw/"

    // Cleartext release'te kapalı (ROADMAP 13.7.3); http:// bir adres
    // yapılandırılırsa build kırılmalı, çalışma zamanında sessizce
    // başarısız olmamalı.
    require(normalized.startsWith("https://")) {
        "$environment adresi https:// ile başlamalı (cleartext release'te kapalıdır): $normalized"
    }
    return normalized
}

android {
    namespace = "com.fridgewizard.app"
    compileSdk {
        version = release(37)
    }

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
        minSdk = 24
        targetSdk = 37
        // Sürüm politikası: CONTRIBUTING.md § Sürümleme.
        // versionCode her Play yüklemesinde monoton artar (Play zorunluluğu).
        // versionName SemVer: MAJOR.MINOR.PATCH (ör. 1.0.0, 1.1.0, 1.1.1).
        // Artış yalnız release/* dalında, geliştirici tarafından yapılır.
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
            buildConfigField("String", "AUTH_MODE", "\"shared-key\"")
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

            buildConfigField("String", "API_BASE_URL", "\"${environmentUrl("staging")}\"")
            buildConfigField("boolean", "USE_REMOTE_RECIPES", "true")
            buildConfigField("String", "QA_MOCK_API_KEY", "\"\"")
            buildConfigField("String", "AUTH_MODE", "\"integrity-token\"")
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
            val productionUrl = environmentUrl("production")
            buildConfigField("String", "API_BASE_URL", "\"$productionUrl\"")
            // Gerçek adres yapılandırılmadıkça release deterministik fake kullanır.
            // Bu bayrak artık elle çevrilmiyor; adresin varlığından türüyor.
            buildConfigField("boolean", "USE_REMOTE_RECIPES", "${productionUrl != PLACEHOLDER_API_URL}")
            buildConfigField("String", "QA_MOCK_API_KEY", "\"\"")
            buildConfigField("String", "AUTH_MODE", "\"integrity-token\"")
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
    }

    compileOptions {
        sourceCompatibility = projectJavaVersion
        targetCompatibility = projectJavaVersion
    }

    lint {
        // Localization sertleştirme (issue #27): hard-coded metin ve eksik
        // çeviri uyarı değil hata sayılır; CI ve yerel lint koşusunu kırar.
        error += listOf("HardcodedText", "MissingTranslation", "SetTextI18n")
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

/**
 * Unit test JVM'inin varsayılan yerel ayarı sabitlenir (issue #14).
 *
 * İki nedeni var:
 *
 * 1. **Belirlilik.** Bugüne kadar testler geliştiricinin makine yereliyle
 *    koşuyordu: Windows'ta `tr-TR`, CI'da (Ubuntu) `en`. Aynı testin iki yerde
 *    farklı yerel ayarla koşması sessiz bir tutarsızlıktı.
 * 2. **Conscrypt.** Robolectric başlangıçta Conscrypt sağlayıcısını kuruyor;
 *    Conscrypt `os.name`'i yerel ayar vermeden küçültüyor. Türkçe yerelde
 *    `"Windows"` → `"wındows"` (noktasız ı) olup native kütüphane
 *    bulunamıyor ve ekran görüntüsü testleri hiç başlayamıyor. Bu yalnız
 *    Windows'ta patlar (Linux'ta `"linux"`te büyük I yok), yani CI bunu
 *    hiç göstermezdi.
 *
 * Türkçeye duyarlı kod bu yüzden yerel ayardan bağımsız olmalı: `SearchText`
 * gibi yerler `Locale.ROOT` veriyor ve testleri açık yerel ayarla yazılıyor.
 */
tasks.withType<Test>().configureEach {
    jvmArgs("-Duser.language=en", "-Duser.country=US")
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

dependencies {
    // ADR-0006: istemci ile üretim backend'inin ortak sözleşmesi (ölçü birimleri).
    implementation(project(":shared"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    // Uygulama içi dil seçimi (per-app locale) API 24-32'de AppCompat ister.
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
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
    implementation(libs.aboutlibraries.compose)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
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