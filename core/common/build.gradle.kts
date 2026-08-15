plugins {
    // Saf Kotlin/JVM: Android plugin'i uygulanırsa build kırılır (ADR-0017).
    id("fridgewizard.jvm.library")
}

dependencies {
    // `api`, `implementation` değil: `AppError.Validation` sözleşmenin
    // `ValidationCode`'unu **kendi genel API'sinde** taşıyor. `implementation`
    // olsaydı tüketici hata tipini yakalayabilir ama içindeki kodu göremezdi.
    api(project(":shared"))
    // `DispatcherProvider` coroutine dispatcher'larını tip olarak açar.
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
}
