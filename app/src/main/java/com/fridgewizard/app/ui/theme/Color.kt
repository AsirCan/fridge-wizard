package com.fridgewizard.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Marka paleti — "B · Yeşil" tasarım varyantı (issue #241, ROADMAP 11a):
 * taze yeşil (birincil), sıcak amber (ikincil), yumuşak mor "sihirbaz"
 * vurgusu (üçüncül). Açık temada sıcak krem zemin (`#F8F6EE`) üzerinde beyaz
 * kartların (`surfaceContainerLow = #FFFFFF`) net ayrışması hedeflenir.
 * Tonlar Material 3 rol sözleşmesine göre seçilmiştir; `on*` renkleri WCAG AA
 * kontrastını korur.
 */

// Açık tema
/**
 * Marka yeşili, WCAG AA'ya çekilmiş tonu (issue #15).
 *
 * Önceki ton `#2E7D32`, `on*` rolü olarak kusursuzdu (beyaz üstünde 5,13:1) ama
 * **yazı rengi** olarak kullanıldığında yüzey tonu koyulaştıkça düşüyordu:
 * `surface` üzerinde 4,90 → `surfaceContainer` 4,41 → `surfaceContainerHighest`
 * 3,98. Yani aynı renk, hangi kartın içine düştüğüne göre AA'yı geçiyor ya da
 * geçmiyordu — kod okurken görünmeyen, kart tonu değiştiğinde sessizce kırılan
 * bir bağımlılık.
 *
 * `#2A6E2E` açık temanın **her** yüzey tonunda AA'yı geçer (en kötü hâl
 * `surfaceContainerHighest` üzerinde 4,84) ve beyaz üstündeki kontrastı da
 * 6,23'e çıkarır. Ölçümler [com.fridgewizard.app.ThemeColorSchemeTest] içinde
 * kalıcı kural olarak duruyor.
 */
internal val BrandLightPrimary = Color(0xFF2A6E2E)
internal val BrandLightOnPrimary = Color(0xFFFFFFFF)
internal val BrandLightPrimaryContainer = Color(0xFFE2F0DC)
internal val BrandLightOnPrimaryContainer = Color(0xFF1E5222)
internal val BrandLightSecondary = Color(0xFF8F4F00)
internal val BrandLightOnSecondary = Color(0xFFFFFFFF)
internal val BrandLightSecondaryContainer = Color(0xFFFDEBD3)
internal val BrandLightOnSecondaryContainer = Color(0xFF6B3A00)
internal val BrandLightTertiary = Color(0xFF6750A4)
internal val BrandLightOnTertiary = Color(0xFFFFFFFF)
internal val BrandLightTertiaryContainer = Color(0xFFEADDFF)
internal val BrandLightOnTertiaryContainer = Color(0xFF21005D)
internal val BrandLightError = Color(0xFFBA1A1A)
internal val BrandLightOnError = Color(0xFFFFFFFF)
internal val BrandLightErrorContainer = Color(0xFFFFDAD6)
internal val BrandLightOnErrorContainer = Color(0xFF410002)
internal val BrandLightBackground = Color(0xFFF8F6EE)
internal val BrandLightOnBackground = Color(0xFF1C2118)
internal val BrandLightSurface = Color(0xFFF8F6EE)
internal val BrandLightOnSurface = Color(0xFF1C2118)
internal val BrandLightSurfaceVariant = Color(0xFFE5E2D6)
internal val BrandLightOnSurfaceVariant = Color(0xFF565E50)
// Issue #241 incelemesi: CookingModeScreen ve SavedRecipeDetailScreen'de gövde metni olarak da
// kullanılıyor; #72796F (surface'te 4,15:1) ve #6B7166 (surfaceContainerHighest'ta 3,87:1) AA'yı
// her yüzeyde geçemediği için en yakın koyu ton #60665B'ye çekildi (surface 5,47:1;
// surfaceContainerHigh 4,82:1; surfaceContainerHighest 4,56:1).
internal val BrandLightOutline = Color(0xFF60665B)
// Issue #241 incelemesi: #E4E1D5 surface (#F8F6EE) üstünde 1,21:1 kaldığı ve çip ile OutlinedCard
// kenarları kaybolduğu için #C9C5B5'e çekildi (surface üstünde 1,60:1, beyaz kartta 1,73:1).
internal val BrandLightOutlineVariant = Color(0xFFC9C5B5)
internal val BrandLightSurfaceContainerLowest = Color(0xFFFFFFFF)
internal val BrandLightSurfaceContainerLow = Color(0xFFFFFFFF)
internal val BrandLightSurfaceContainer = Color(0xFFF3F1E8)
internal val BrandLightSurfaceContainerHigh = Color(0xFFEBE8DD)
internal val BrandLightSurfaceContainerHighest = Color(0xFFE5E2D6)

// Koyu tema
internal val BrandDarkPrimary = Color(0xFF97D989)
internal val BrandDarkOnPrimary = Color(0xFF0A390F)
internal val BrandDarkPrimaryContainer = Color(0xFF23361F)
internal val BrandDarkOnPrimaryContainer = Color(0xFFC3EDB8)
internal val BrandDarkSecondary = Color(0xFFFFB877)
internal val BrandDarkOnSecondary = Color(0xFF4A2800)
internal val BrandDarkSecondaryContainer = Color(0xFF3F2A12)
internal val BrandDarkOnSecondaryContainer = Color(0xFFFFD9AE)
internal val BrandDarkTertiary = Color(0xFFD0BCFF)
internal val BrandDarkOnTertiary = Color(0xFF381E72)
internal val BrandDarkTertiaryContainer = Color(0xFF4F378B)
internal val BrandDarkOnTertiaryContainer = Color(0xFFEADDFF)
internal val BrandDarkError = Color(0xFFFFB4AB)
internal val BrandDarkOnError = Color(0xFF690005)
internal val BrandDarkErrorContainer = Color(0xFF93000A)
internal val BrandDarkOnErrorContainer = Color(0xFFFFDAD6)
internal val BrandDarkBackground = Color(0xFF12160F)
internal val BrandDarkOnBackground = Color(0xFFE6EADF)
internal val BrandDarkSurface = Color(0xFF12160F)
internal val BrandDarkOnSurface = Color(0xFFE6EADF)
internal val BrandDarkSurfaceVariant = Color(0xFF2F382A)
// Issue #241 incelemesi: #BAC3B0 koyu temada %60 alfa ile kullanılan aşama metnini 4,36:1'e
// düşürdüğü için AA eşiğini koruyan #C2C9BD'ye çekildi (%60 alfada 4,64:1; surface üstünde 10,79:1).
internal val BrandDarkOnSurfaceVariant = Color(0xFFC2C9BD)
internal val BrandDarkOutline = Color(0xFF8C9388)
internal val BrandDarkOutlineVariant = Color(0xFF2F382A)
internal val BrandDarkSurfaceContainerLowest = Color(0xFF0D100B)
internal val BrandDarkSurfaceContainerLow = Color(0xFF1B2118)
internal val BrandDarkSurfaceContainer = Color(0xFF20271D)
internal val BrandDarkSurfaceContainerHigh = Color(0xFF252C21)
internal val BrandDarkSurfaceContainerHighest = Color(0xFF2F382A)
