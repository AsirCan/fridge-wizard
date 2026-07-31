plugins {
    alias(libs.plugins.kotlin.jvm)
}

// ADR-0006 Karar 2/3: bu modül istemci ile sunucunun ortak sözleşmesidir ve
// saf Kotlin/JVM kalır. Android bağımlılığı eklenmesi derleme zamanında
// engellenir — modül `com.android.*` plugin'lerinden hiçbirini uygulamaz.
kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())
}

dependencies {
    testImplementation(libs.junit)
}
