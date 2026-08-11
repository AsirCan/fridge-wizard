package com.fridgewizard.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Marka paleti (ROADMAP 11a — Faz 5b): taze yeşil (birincil), sıcak amber
 * (ikincil), yumuşak mor "sihirbaz" vurgusu (üçüncül). Tonlar Material 3
 * rol sözleşmesine göre seçilmiştir; on* renkleri WCAG kontrastını korur.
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
internal val BrandLightPrimaryContainer = Color(0xFFB8F1B3)
internal val BrandLightOnPrimaryContainer = Color(0xFF072209)
internal val BrandLightSecondary = Color(0xFF8F4F00)
internal val BrandLightOnSecondary = Color(0xFFFFFFFF)
internal val BrandLightSecondaryContainer = Color(0xFFFFDCBE)
internal val BrandLightOnSecondaryContainer = Color(0xFF2D1600)
internal val BrandLightTertiary = Color(0xFF6750A4)
internal val BrandLightOnTertiary = Color(0xFFFFFFFF)
internal val BrandLightTertiaryContainer = Color(0xFFEADDFF)
internal val BrandLightOnTertiaryContainer = Color(0xFF21005D)
internal val BrandLightError = Color(0xFFBA1A1A)
internal val BrandLightOnError = Color(0xFFFFFFFF)
internal val BrandLightErrorContainer = Color(0xFFFFDAD6)
internal val BrandLightOnErrorContainer = Color(0xFF410002)
internal val BrandLightBackground = Color(0xFFF8FBF2)
internal val BrandLightOnBackground = Color(0xFF1A1C18)
internal val BrandLightSurface = Color(0xFFF8FBF2)
internal val BrandLightOnSurface = Color(0xFF1A1C18)
internal val BrandLightSurfaceVariant = Color(0xFFDEE5D8)
internal val BrandLightOnSurfaceVariant = Color(0xFF424940)
internal val BrandLightOutline = Color(0xFF72796F)
internal val BrandLightOutlineVariant = Color(0xFFC2C9BD)
internal val BrandLightSurfaceContainerLowest = Color(0xFFFFFFFF)
internal val BrandLightSurfaceContainerLow = Color(0xFFF2F5EC)
internal val BrandLightSurfaceContainer = Color(0xFFECEFE6)
internal val BrandLightSurfaceContainerHigh = Color(0xFFE6EAE0)
internal val BrandLightSurfaceContainerHighest = Color(0xFFE0E4DB)

// Koyu tema
internal val BrandDarkPrimary = Color(0xFF97D989)
internal val BrandDarkOnPrimary = Color(0xFF0A390F)
internal val BrandDarkPrimaryContainer = Color(0xFF175E24)
internal val BrandDarkOnPrimaryContainer = Color(0xFFB8F1B3)
internal val BrandDarkSecondary = Color(0xFFFFB877)
internal val BrandDarkOnSecondary = Color(0xFF4A2800)
internal val BrandDarkSecondaryContainer = Color(0xFF6B3C00)
internal val BrandDarkOnSecondaryContainer = Color(0xFFFFDCBE)
internal val BrandDarkTertiary = Color(0xFFD0BCFF)
internal val BrandDarkOnTertiary = Color(0xFF381E72)
internal val BrandDarkTertiaryContainer = Color(0xFF4F378B)
internal val BrandDarkOnTertiaryContainer = Color(0xFFEADDFF)
internal val BrandDarkError = Color(0xFFFFB4AB)
internal val BrandDarkOnError = Color(0xFF690005)
internal val BrandDarkErrorContainer = Color(0xFF93000A)
internal val BrandDarkOnErrorContainer = Color(0xFFFFDAD6)
internal val BrandDarkBackground = Color(0xFF11140E)
internal val BrandDarkOnBackground = Color(0xFFE2E3DC)
internal val BrandDarkSurface = Color(0xFF11140E)
internal val BrandDarkOnSurface = Color(0xFFE2E3DC)
internal val BrandDarkSurfaceVariant = Color(0xFF424940)
internal val BrandDarkOnSurfaceVariant = Color(0xFFC2C9BD)
internal val BrandDarkOutline = Color(0xFF8C9388)
internal val BrandDarkOutlineVariant = Color(0xFF424940)
internal val BrandDarkSurfaceContainerLowest = Color(0xFF0C0F0A)
internal val BrandDarkSurfaceContainerLow = Color(0xFF191C16)
internal val BrandDarkSurfaceContainer = Color(0xFF1D201A)
internal val BrandDarkSurfaceContainerHigh = Color(0xFF272B24)
internal val BrandDarkSurfaceContainerHighest = Color(0xFF32362E)
