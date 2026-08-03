plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

// ADR-0006 Karar 5: hosting kararı ertelendi. Bu modül hosting'e özgü hiçbir
// SDK'ya bağlanmaz; yapılandırma ortam değişkenlerinden okunur ve port `PORT`
// değişkeninden gelir. Bu kısıt ihlal edilirse karar geri alınamaz hale gelir.
kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())
}

application {
    mainClass.set("com.fridgewizard.backend.ApplicationKt")
}

dependencies {
    // ADR-0006 Karar 3: doğrulama sınırları, hata kodları ve birim tablosu
    // istemciyle ortak sözleşmedir.
    implementation(project(":shared"))

    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.logback.classic)

    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
