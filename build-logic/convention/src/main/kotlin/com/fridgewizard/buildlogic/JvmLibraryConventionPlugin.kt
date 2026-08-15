package com.fridgewizard.buildlogic

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

/**
 * Saf Kotlin/JVM modülü: `:shared`, `:core:model`, `:core:common`.
 *
 * "Android bağımsız" bu projede bir yorum satırı değil, **build kuralıdır**
 * (ADR-0006 Karar 2, ADR-0017): modül bir Android plugin'i uygularsa build
 * yapılandırma aşamasında kırılır. Kural olmadan sınır ancak code review'da
 * korunuyordu; bir `com.android.library` satırı sessizce eklenebilirdi.
 */
class JvmLibraryConventionPlugin : Plugin<Project> {

    override fun apply(target: Project) = with(target) {
        // Denetim Kotlin plugin'inden **önce**: Android plugin'i bu modüle
        // zaten uygulanmışsa hatayı adıyla biz veriyoruz.
        //
        // Ters sırada (`fridgewizard.jvm.library` önce, Android sonra) build
        // yine kırılır ama mesaj bizim değil: AGP 9 Kotlin'i kendi içinde
        // taşıdığı için `kotlin` uzantısı iki kez kaydedilmeye çalışılır ve
        // çakışma bizim kancamızdan önce patlar. Kural her iki sırada da
        // geçerli — okunurluğu yalnız birinde bizim elimizde.
        failIfAndroid()

        pluginManager.apply("org.jetbrains.kotlin.jvm")

        extensions.configure<KotlinJvmProjectExtension> {
            jvmToolchain(libs.requiredVersion("jdk").toInt())
        }

        // `com.android.base` bütün AGP plugin'lerinin ortak tabanıdır:
        // application, library, test — hangisi uygulanırsa uygulansın buraya
        // düşer.
        pluginManager.withPlugin("com.android.base") { failIfAndroid(force = true) }

        pinTestJvmLocale()
    }

    private fun Project.failIfAndroid(force: Boolean = false) {
        if (!force && !pluginManager.hasPlugin("com.android.base")) return
        throw GradleException(
            "$path saf Kotlin/JVM modülüdür ve Android plugin'i uygulayamaz " +
                "(ADR-0006 Karar 2, ADR-0017). Bu modüller `:app`'i göremediği için " +
                "alan modeli ve ortak yardımcılar UI'ya bağlanamaz; Android'e ihtiyaç " +
                "duyan kod `:app`'e ya da yeni bir Android kütüphane modülüne aittir.",
        )
    }
}
