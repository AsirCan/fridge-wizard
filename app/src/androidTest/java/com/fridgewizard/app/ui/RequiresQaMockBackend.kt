package com.fridgewizard.app.ui

/**
 * Testin QA mock backend'ine (localhost:8090) ihtiyaç duyduğunu işaretler.
 *
 * Debug varyantı `USE_REMOTE_RECIPES = true` ile derlenir ve tarifleri
 * `API_BASE_URL = http://localhost:8090/` üzerinden ister. `installDebug` ve
 * `connectedDebugAndroidTest` görevleri `startQaMockBackend` +
 * `adbReverseQaMock`'a bağlıdır, dolayısıyla yerelde bu testler çalışır.
 *
 * GMD görevi (`ciPixel8DebugAndroidTest`) bu bağımlılığı **kurmaz** — emülatör
 * görevin içinde ayağa kalkıp indiğinden `adb reverse` için kararlı bir an
 * yoktur. Bu sınır `docs/ci-cd.md`'de baştan kayıtlıydı; nightly workflow bu
 * anotasyonu `notAnnotation` ile dışlar.
 *
 * Kalıcı çözüm (mock'un CI'da başlatılıp GMD emülatörüne yönlendirilmesi veya
 * androidTest için Hilt ile deterministik fake enjekte edilmesi) ayrı issue.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
annotation class RequiresQaMockBackend
