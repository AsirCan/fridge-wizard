package com.fridgewizard.app.domain.model

/**
 * Ayarlar ekranında sunulan yerleşik mutfak (cuisine) seçenekleri (issue #23).
 * Değerler API kontratına giden kanonik kimliklerdir; UI etiketleri TR/EN
 * kaynaklardan çözülür (bkz. cuisineLabel). Kontrat serbest metne de izin
 * verir; bu liste yalnız yerleşik, tek-seçimli seçenekleri tanımlar.
 */
object Cuisines {
    const val TURKISH = "turkish"
    const val MEDITERRANEAN = "mediterranean"
    const val ITALIAN = "italian"
    const val ASIAN = "asian"
    const val MEXICAN = "mexican"

    val STANDARD = listOf(TURKISH, MEDITERRANEAN, ITALIAN, ASIAN, MEXICAN)
}
