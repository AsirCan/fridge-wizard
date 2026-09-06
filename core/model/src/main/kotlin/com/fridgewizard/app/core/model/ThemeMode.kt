package com.fridgewizard.app.core.model

/**
 * Uygulamanın tema tercihi.
 *
 * - [SYSTEM]: Android sistem temasını izler (`isSystemInDarkTheme`).
 * - [LIGHT]: Sistem ne derse desin açık tema.
 * - [DARK]: Sistem ne derse desin koyu tema.
 *
 * [storageKey] enum adından **ayrı** tutuluyor: saklanan değer bir tel
 * biçimidir ve enum sabiti yeniden adlandırıldığında kullanıcının kaydettiği
 * tercihin bozulmaması gerekir. Aynı ilke `MeasurementUnit.canonical` ve
 * `ShoppingAisle` kimliklerinde de uygulanıyor.
 */
enum class ThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
}
