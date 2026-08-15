// build-logic, kök build'in **derleme mantığını** taşıyan ayrı bir Gradle
// build'idir (composite build). Ayrı olmasının nedeni sıra: kök build'in
// plugin'leri, kök build yapılandırılmadan **önce** derlenmiş olmalıdır
// (ADR-0017).
//
// Bu dosya kökteki settings.gradle.kts'in kopyası değildir: burada yalnız
// convention plugin'lerini derlemek için gereken depolar ve sürüm kataloğu
// tanımlıdır.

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

dependencyResolutionManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }

    // Sürümlerin tek kaynağı kökteki katalogdur; build-logic kendi sürüm
    // listesini tutmaz. Aksi halde AGP/Kotlin sürümü iki yerde yaşar ve
    // Dependabot yalnız birini günceller.
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "build-logic"
include(":convention")
