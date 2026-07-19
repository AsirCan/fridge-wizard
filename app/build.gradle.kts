plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val projectJavaVersion = JavaVersion.toVersion(libs.versions.jdk.get())

android {
    namespace = "com.fridgewizard.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.fridgewizard.app"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            enableUnitTestCoverage = true
            // QA mock backend'e erişim: cihazda `adb reverse tcp:8090 tcp:8090`
            // ile localhost host makineye yönlenir (emülatör + fiziksel cihazda
            // aynı şekilde çalışır; 10.0.2.2 bazı emülatör ağ yığınlarında güvenilmez).
            buildConfigField("String", "API_BASE_URL", "\"http://localhost:8090/\"")
            // Debug, kontratı gerçek HTTP üzerinden test etmek için Remote repository kullanır.
            buildConfigField("boolean", "USE_REMOTE_RECIPES", "true")
            // Yalnız QA mock fikstürünün anahtarı; bilerek açık, üretimde geçersiz (README).
            buildConfigField("String", "QA_MOCK_API_KEY", "\"dev-mock-key\"")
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
            // Üretim adresi Faz 4 backend kararıyla kesinleşecek (yer tutucu).
            buildConfigField("String", "API_BASE_URL", "\"https://api.invalid/\"")
            // Gerçek backend + kimlik doğrulama gelene kadar release deterministik fake kullanır.
            buildConfigField("boolean", "USE_REMOTE_RECIPES", "false")
            buildConfigField("String", "QA_MOCK_API_KEY", "\"\"")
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
}

ksp {
    // Room şemaları migration testleri için sürüm kontrolünde tutulur (ROADMAP 13.7.1).
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.material3)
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
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.androidx.datastore.preferences.core)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
}