plugins {
    // SDK seviyeleri, JDK uyumluluğu ve test koşucusu buradan gelir
    // (build-logic, ADR-0017).
    id("fridgewizard.android.test")
    alias(libs.plugins.androidx.baselineprofile)
}

/**
 * Macrobenchmark ve Baseline Profile modülü (issue #13).
 *
 * Ayrı modül olmak zorunda: ölçüm, `:app`'in **kendi APK'sını** dışarıdan
 * çalıştırır. Aynı modülün içinden ölçmek, ölçülen şeyi test altyapısıyla
 * birlikte derlemek olurdu — startup sayısı o zaman kullanıcının gördüğü sayı
 * olmaz.
 */
android {
    namespace = "com.fridgewizard.macrobenchmark"

    targetProjectPath = ":app"

    testOptions {
        managedDevices {
            localDevices {
                // Baseline Profile üretimi **root'lanabilir** bir imaj ister.
                // Nightly cihaz testlerinin `aosp-atd` imajı budanmıştır ve
                // profil üretimi için kullanılmaz; ayrı cihaz tanımı bilinçli.
                create("profilePixel8") {
                    device = "Pixel 8"
                    apiLevel = 34
                    systemImageSource = "aosp"
                    testedAbi = "x86_64"
                }
            }
        }
    }
}

baselineProfile {
    // Profil üretimi emülatörde koşar. Nightly'ye bağlanmadı: her koşu bir
    // emülatör indirip birkaç kez uygulamayı başlatıyor ve `device-tests.yml`
    // zaten disk açarak koşuyor (issue #26'daki büyük ekran matrisiyle aynı
    // gerekçe). Süreç `TEST_LOG.md`'de belgeli ve tek komutla tekrarlanabilir.
    managedDevices += "profilePixel8"
    useConnectedDevices = false
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.espresso.core)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
