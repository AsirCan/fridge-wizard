// Yalnız `backend/Dockerfile` derleme aşamasında `/workspace/settings.gradle.kts`
// olarak kullanılır.
//
// Kök `settings.gradle.kts` Android modüllerini (`:app`, `:core:model`,
// `:core:common`, `:macrobenchmark`) de içerir; o dizinler konteyner imajına
// kopyalanmadığından Gradle 9 "Configuring project '...' without an existing
// directory is not allowed" hatasıyla derlemeyi durdurur.
//
// Kök `settings.gradle.kts` içinde `pluginManagement`, `foojay` plugin'i veya
// depolar değiştiğinde bu dosya da el ile eşit tutulmalıdır.

pluginManagement {
    // Derleme mantığı ayrı bir build'de derlenir ve buraya plugin olarak
    // girer (ADR-0017). `includeBuild` pluginManagement içindedir: kök build
    // yapılandırılmadan önce convention plugin'leri hazır olmalıdır.
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Buzdolabi Sihirbazi"
// ADR-0006: istemci ve üretim backend'inin ortak sözleşmesi (saf Kotlin/JVM).
include(":shared")
// ADR-0006: üretim backend-for-frontend'i (Ktor/JVM).
include(":backend")
