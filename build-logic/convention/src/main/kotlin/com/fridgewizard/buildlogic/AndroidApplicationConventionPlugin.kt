package com.fridgewizard.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * Android uygulama modülü (`:app`).
 *
 * Yalnız **her Android modülünde aynı olması gereken** ayarları taşır: SDK
 * seviyeleri, JDK uyumluluğu, lint sertleştirmesi, test koşucusu ve test JVM
 * yereli. Uygulamaya özgü olan her şey — imzalama, build type'lar, sertifika
 * pin yapılandırması, yönetilen cihazlar — `app/build.gradle.kts`'te kalır:
 * convention plugin'i "ortak olan"ı taşır, "buraya özel olan"ı gizlemez
 * (ADR-0017 Karar 3).
 */
class AndroidApplicationConventionPlugin : Plugin<Project> {

    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")

        val javaVersion = JavaVersion.toVersion(libs.requiredVersion("jdk"))

        extensions.configure<ApplicationExtension> {
            compileSdk {
                version = release(COMPILE_SDK) { minorApiLevel = COMPILE_SDK_MINOR }
            }

            defaultConfig {
                minSdk = MIN_SDK
                targetSdk = TARGET_SDK
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }

            compileOptions {
                sourceCompatibility = javaVersion
                targetCompatibility = javaVersion
            }

            lint {
                // Localization sertleştirme (issue #27): hard-coded metin ve
                // eksik çeviri uyarı değil hata sayılır.
                error += listOf("HardcodedText", "MissingTranslation", "SetTextI18n")
            }
        }

        pinTestJvmLocale()
    }
}
