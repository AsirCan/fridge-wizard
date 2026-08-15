plugins {
    // ADR-0006 Karar 2/3: bu modül istemci ile sunucunun ortak sözleşmesidir ve
    // saf Kotlin/JVM kalır. Kısıt artık yorum değil build kuralıdır: convention
    // plugin'i modüle bir Android plugin'i uygulandığı anda build'i kırar
    // (build-logic/…/JvmLibraryConventionPlugin.kt, ADR-0017).
    id("fridgewizard.jvm.library")
}

dependencies {
    testImplementation(libs.junit)
}
