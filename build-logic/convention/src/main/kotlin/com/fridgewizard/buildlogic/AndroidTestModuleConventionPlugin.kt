package com.fridgewizard.buildlogic

import com.android.build.api.dsl.TestExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * Android **test** modülü (`com.android.test`) — bugün yalnız `:macrobenchmark`.
 *
 * Ayrı bir convention plugin'i olmasının nedeni `:app`'inkiyle aynı: SDK
 * seviyeleri ve JDK uyumluluğu modül başına tekrar edilirse iki modül farklı
 * seviyelerle derlenir ve aradaki fark ancak ölçüm cihazında görülür — üstelik
 * bu modülün işi **ölçmek** olduğu için yanlış seviye sessizce yanlış sayı
 * üretir (ADR-0017 Karar 3).
 *
 * `minSdk` burada `:app`'inkinden ayrışır ve bu bilinçlidir: Macrobenchmark
 * API'leri 24'te değil, daha yukarıda çalışır. Ayrışma [MACROBENCHMARK_MIN_SDK]
 * ile adlandırılmıştır ki "unutulmuş bir kopya" ile karışmasın.
 */
class AndroidTestModuleConventionPlugin : Plugin<Project> {

    override fun apply(target: Project) = with(target) {
        // AGP 9'dan beri Kotlin desteği yerleşik; ayrı bir `kotlin.android`
        // eklentisi uygulanmaz (AGP bunu hata olarak reddeder).
        pluginManager.apply("com.android.test")

        val javaVersion = JavaVersion.toVersion(libs.requiredVersion("jdk"))

        extensions.configure<TestExtension> {
            compileSdk {
                version = release(COMPILE_SDK) { minorApiLevel = COMPILE_SDK_MINOR }
            }

            defaultConfig {
                minSdk = MACROBENCHMARK_MIN_SDK
                targetSdk = TARGET_SDK
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }

            compileOptions {
                sourceCompatibility = javaVersion
                targetCompatibility = javaVersion
            }
        }
    }
}
