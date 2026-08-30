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
include(":app")
// ADR-0017: kademeli modülerleşmenin ilk adımı. İkisi de Android'den bağımsız
// saf Kotlin/JVM modülleridir — bağımlılık yönü derleyici tarafından korunur:
// `:core:model` ve `:core:common` `:app`'i göremez, yani model ve ortak
// yardımcılar hiçbir zaman UI ya da veri katmanına bağlanamaz.
include(":core:model")
include(":core:common")
// ADR-0006: istemci ve üretim backend'inin ortak sözleşmesi (saf Kotlin/JVM).
include(":shared")
// ADR-0006: üretim backend-for-frontend'i (Ktor/JVM).
include(":backend")

// Startup olcumu ve Baseline Profile uretimi (issue #13). `com.android.test`
// modulu: birim testi yoktur, olcumleri cihazda kosar.
include(":macrobenchmark")
