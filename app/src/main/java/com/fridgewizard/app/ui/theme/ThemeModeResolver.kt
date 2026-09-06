package com.fridgewizard.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.fridgewizard.app.core.model.ThemeMode

/**
 * Tema tercihini "koyu mu" sorusunun cevabına çevirir (issue #160).
 *
 * Eşleme #157'de `MainActivity` içinde yaşıyordu ve orada **hiçbir JVM
 * kapısında koşmuyordu**: üç ekran kapısı da ekranların durumsuz gövdesini
 * çiziyor, aktivite kabuğunu hiç kurmuyor. Yani tercihin işe yaradığı tek yer
 * denetimsizdi — TEST_LOG'da "koşulmamış doğrulama da doğrulanmış sayılmaz"
 * diye kaydedilmişti.
 *
 * Buraya çıkarılınca eşleme sıradan bir bileşen oldu ve
 * `ThemeModeResolverTest` altı durumun (üç mod × sistem koyu/açık) tamamını
 * denetliyor. `MainActivity`'de geriye yalnız kabuk kaldı.
 *
 * `@ReadOnlyComposable`: yalnız okuma yapar, bileşim ağacına düğüm eklemez.
 */
@Composable
@ReadOnlyComposable
fun ThemeMode.resolvesToDarkTheme(): Boolean = when (this) {
    // Tek dinamik dal: sistem ayarı okunur.
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    // Kullanıcı açıkça seçtiyse sistem ayarı **ezilir** — özelliğin tüm amacı bu.
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}
