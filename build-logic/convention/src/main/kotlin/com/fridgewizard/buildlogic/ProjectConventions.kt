package com.fridgewizard.buildlogic

import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType

/**
 * Tüm Android modüllerinde aynı olması gereken SDK seviyeleri.
 *
 * Modül başına build dosyasında tekrar edilmez: iki modül farklı `minSdk` ile
 * derlenirse aradaki fark ancak çalışma zamanında, o API'yi çağıran cihazda
 * görülür.
 */
internal const val COMPILE_SDK = 37

/**
 * `compileSdk` ara sürümü (37.1). Compose 1.13 (BOM 2026.11.01) AAR
 * metadata'sında 37.1 ister; 37.0 ile `checkDebugAarMetadata` düşer.
 * Yalnız derleme API'sini açar; `targetSdk` ve çalışma zamanı davranışı değişmez.
 */
internal const val COMPILE_SDK_MINOR = 1
internal const val MIN_SDK = 24
internal const val TARGET_SDK = 37

/** Sürümlerin tek kaynağı: `gradle/libs.versions.toml`. */
internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.requiredVersion(alias: String): String =
    findVersion(alias)
        .orElseThrow { IllegalStateException("Sürüm kataloğunda '$alias' girdisi yok (gradle/libs.versions.toml).") }
        .requiredVersion

/**
 * Unit test JVM'inin varsayılan yerel ayarını sabitler.
 *
 * Kuralın gerekçesi `app/build.gradle.kts`'te doğdu (issue #14): testler
 * geliştiricinin makine yereliyle koşuyordu — Windows'ta `tr-TR`, CI'da `en`.
 * Türkçe yerelde `"Windows".lowercase()` noktasız `ı` üretiyor ve Robolectric'in
 * Conscrypt yüklemesi düşüyor; bu yalnız Windows'ta patlıyor, CI hiç göstermiyor.
 *
 * Kural buraya taşındı çünkü yerele duyarlı kod (`SearchText`) artık ayrı bir
 * modülde: kural `:app`'te kalsaydı, taşınan testler sessizce makine yereliyle
 * koşmaya başlardı.
 */
internal fun Project.pinTestJvmLocale() {
    tasks.withType<Test>().configureEach {
        jvmArgs("-Duser.language=en", "-Duser.country=US")
    }
}

/**
 * Macrobenchmark modulunun `minSdk`i. `:app` 24'ten baslar ama olcum API'leri
 * 28 oncesinde guvenilir profil uretmez; ayrisma bilinclidir.
 */
internal const val MACROBENCHMARK_MIN_SDK = 28
