import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "com.fridgewizard.buildlogic"

val javaVersion = JavaVersion.toVersion(libs.versions.jdk.get())

java {
    sourceCompatibility = javaVersion
    targetCompatibility = javaVersion
}

kotlin {
    sourceSets {
        main {
            // Saf Kotlin derleme kapıları (ör. ProductionConfigGate, issue #230)
            // hem build-logic tarafından derlenir hem de `:app` birim testlerinde
            // doğrudan sınanır.
            kotlin.srcDir("src/gate/kotlin")
        }
    }
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget(libs.versions.jdk.get()))
    }
}

dependencies {
    // `compileOnly`: bu plugin'ler çalışma zamanında kök build tarafından
    // zaten uygulanıyor. `implementation` yapılsaydı AGP/Kotlin ikinci kez
    // classpath'e girer ve sürüm çakışması riski doğardı.
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "fridgewizard.android.application"
            implementationClass = "com.fridgewizard.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidTestModule") {
            id = "fridgewizard.android.test"
            implementationClass = "com.fridgewizard.buildlogic.AndroidTestModuleConventionPlugin"
        }
        register("jvmLibrary") {
            id = "fridgewizard.jvm.library"
            implementationClass = "com.fridgewizard.buildlogic.JvmLibraryConventionPlugin"
        }
    }
}
