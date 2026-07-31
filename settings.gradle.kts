pluginManagement {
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
// ADR-0006: istemci ve üretim backend'inin ortak sözleşmesi (saf Kotlin/JVM).
include(":shared")
// ADR-0006: üretim backend-for-frontend'i (Ktor/JVM).
include(":backend")
