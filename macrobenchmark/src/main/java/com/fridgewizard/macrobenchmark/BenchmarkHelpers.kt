package com.fridgewizard.macrobenchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until

/** Ölçülen uygulamanın paket adı; `:app` release yapısı (suffix yok). */
internal const val APP_PACKAGE = "com.fridgewizard.app"

/** İlk ekranın gerçekten çizilmesi için üst sınır. */
private const val FIRST_SCREEN_TIMEOUT_MILLIS = 10_000L

/**
 * İlk ekranın çizildiğini bekler.
 *
 * `startActivityAndWait()` yalnız ilk karenin **sunulduğunu** garanti eder;
 * Compose ağacı o anda hâlâ kurulabilir. Ölçümü ve profil üretimini burada
 * bitirmek, "açılış" tanımını kullanıcının bir şey görebildiği ana bağlar.
 *
 * Tanıtım ekranı (issue #22) temiz kurulumda önce çıkar; ikisinden hangisi
 * gelirse gelsin beklenir — aksi hâlde ölçüm cihazın DataStore durumuna göre
 * sessizce farklı bir şey ölçerdi.
 */
internal fun MacrobenchmarkScope.waitForFirstScreen() {
    val appeared = device.wait(
        Until.hasObject(By.res("continue_button").pkg(APP_PACKAGE)),
        FIRST_SCREEN_TIMEOUT_MILLIS,
    ) != null

    if (!appeared) {
        device.wait(
            Until.hasObject(By.res("onboarding_skip_button").pkg(APP_PACKAGE)),
            FIRST_SCREEN_TIMEOUT_MILLIS,
        )
    }
}
