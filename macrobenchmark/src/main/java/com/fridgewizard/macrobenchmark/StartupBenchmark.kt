package com.fridgewizard.macrobenchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Açılış süresi ölçümü (issue #13, ROADMAP §13 7.2).
 *
 * İki derleme modu **kasıtlı olarak yan yana** koşuyor: Baseline Profile'ın
 * kazancı ancak profilsiz koşuyla karşılaştırıldığında bir sayı ifade eder.
 * Tek bir "startup 380 ms" sayısı, profilin işe yarayıp yaramadığını
 * söylemez — issue #82'deki kota ölçümünde olduğu gibi, düzeltmenin neyi
 * değiştirdiğini ölçmeden "çalışıyor" demek aynı hatadır.
 *
 * Eşikler bu dosyada **sabitlenmedi**. Cihazdan cihaza değişen bir sayıyı
 * teste gömmek, CI'da titrek bir kapı üretirdi; pilot ölçüm `TEST_LOG.md`'ye
 * işlenir ve hedef oradan izlenir (issue #13 kabul ölçütü).
 *
 * Tek komutla:
 * `gradlew.bat :macrobenchmark:profilePixel8BenchmarkReleaseAndroidTest`
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    /** Profil olmadan soğuk açılış — karşılaştırmanın taban çizgisi. */
    @Test
    fun startupWithoutBaselineProfile() = measureStartup(
        CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Disable, warmupIterations = 1),
    )

    /** Profil gömülüyken soğuk açılış — kullanıcının gerçekte gördüğü yol. */
    @Test
    fun startupWithBaselineProfile() = measureStartup(
        CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require),
    )

    private fun measureStartup(compilationMode: CompilationMode) = rule.measureRepeated(
        packageName = APP_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = compilationMode,
        // Beş yineleme: tek koşu cihazın o anki termal/zamanlama gürültüsünü
        // ölçüm sanır. Macrobenchmark medyanı raporlar.
        iterations = 5,
        startupMode = StartupMode.COLD,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
        waitForFirstScreen()
    }
}
