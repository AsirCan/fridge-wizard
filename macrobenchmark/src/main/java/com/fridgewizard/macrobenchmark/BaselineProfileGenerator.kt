package com.fridgewizard.macrobenchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Baseline Profile üretici (issue #13).
 *
 * Ürettiği profil, uygulamanın **ilk açılışta** JIT'i beklemek yerine önceden
 * derlenmiş olmasını sağlar. Kazanç en çok soğuk açılışta ve düşük segment
 * cihazda görünür — yani ROADMAP §13 7.2'nin hedeflediği yerde.
 *
 * Koşu, `:app`'in `nonMinifiedRelease` yapısını kullanır: R8 kapalıdır ki
 * profil sınıf adlarıyla eşleşsin, ama geri kalanı release gibidir. Profil
 * sonra `baselineProfile` eklentisi tarafından release yapısına gömülür.
 *
 * Tek komutla:
 * `gradlew.bat :macrobenchmark:profilePixel8NonMinifiedReleaseAndroidTest`
 *
 * Nightly'ye bağlanmadı; gerekçe `macrobenchmark/build.gradle.kts`'te.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    /**
     * Kapsanan yol bilinçli olarak **açılış + ilk ekranın çizimi** ile sınırlı.
     *
     * Profil ne kadar genişse APK'ya o kadar çok sınıf adı girer ve kazanç
     * seyrelir; asıl kazanç kullanıcının beklediği yerde, yani ilk karede.
     * Ağ çağrısı gerektiren yollar (tarif üretimi) bilerek dışarıda: profil
     * üretimi sırasında ağ yoktur ve yarı yolda kalan bir akış, gerçekte
     * koşmayan kod yollarını profile yazardı.
     */
    @Test
    fun generate() = rule.collect(
        packageName = APP_PACKAGE,
        includeInStartupProfile = true,
    ) {
        pressHome()
        startActivityAndWait()
        waitForFirstScreen()
    }
}
