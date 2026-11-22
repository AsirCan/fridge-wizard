package com.fridgewizard.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.fridgewizard.app.R

internal val LightColorScheme = lightColorScheme(
    primary = BrandLightPrimary,
    onPrimary = BrandLightOnPrimary,
    primaryContainer = BrandLightPrimaryContainer,
    onPrimaryContainer = BrandLightOnPrimaryContainer,
    secondary = BrandLightSecondary,
    onSecondary = BrandLightOnSecondary,
    secondaryContainer = BrandLightSecondaryContainer,
    onSecondaryContainer = BrandLightOnSecondaryContainer,
    tertiary = BrandLightTertiary,
    onTertiary = BrandLightOnTertiary,
    tertiaryContainer = BrandLightTertiaryContainer,
    onTertiaryContainer = BrandLightOnTertiaryContainer,
    error = BrandLightError,
    onError = BrandLightOnError,
    errorContainer = BrandLightErrorContainer,
    onErrorContainer = BrandLightOnErrorContainer,
    background = BrandLightBackground,
    onBackground = BrandLightOnBackground,
    surface = BrandLightSurface,
    onSurface = BrandLightOnSurface,
    surfaceVariant = BrandLightSurfaceVariant,
    onSurfaceVariant = BrandLightOnSurfaceVariant,
    outline = BrandLightOutline,
    outlineVariant = BrandLightOutlineVariant,
    surfaceContainerLowest = BrandLightSurfaceContainerLowest,
    surfaceContainerLow = BrandLightSurfaceContainerLow,
    surfaceContainer = BrandLightSurfaceContainer,
    surfaceContainerHigh = BrandLightSurfaceContainerHigh,
    surfaceContainerHighest = BrandLightSurfaceContainerHighest,
)

internal val DarkColorScheme = darkColorScheme(
    primary = BrandDarkPrimary,
    onPrimary = BrandDarkOnPrimary,
    primaryContainer = BrandDarkPrimaryContainer,
    onPrimaryContainer = BrandDarkOnPrimaryContainer,
    secondary = BrandDarkSecondary,
    onSecondary = BrandDarkOnSecondary,
    secondaryContainer = BrandDarkSecondaryContainer,
    onSecondaryContainer = BrandDarkOnSecondaryContainer,
    tertiary = BrandDarkTertiary,
    onTertiary = BrandDarkOnTertiary,
    tertiaryContainer = BrandDarkTertiaryContainer,
    onTertiaryContainer = BrandDarkOnTertiaryContainer,
    error = BrandDarkError,
    onError = BrandDarkOnError,
    errorContainer = BrandDarkErrorContainer,
    onErrorContainer = BrandDarkOnErrorContainer,
    background = BrandDarkBackground,
    onBackground = BrandDarkOnBackground,
    surface = BrandDarkSurface,
    onSurface = BrandDarkOnSurface,
    surfaceVariant = BrandDarkSurfaceVariant,
    onSurfaceVariant = BrandDarkOnSurfaceVariant,
    outline = BrandDarkOutline,
    outlineVariant = BrandDarkOutlineVariant,
    surfaceContainerLowest = BrandDarkSurfaceContainerLowest,
    surfaceContainerLow = BrandDarkSurfaceContainerLow,
    surfaceContainer = BrandDarkSurfaceContainer,
    surfaceContainerHigh = BrandDarkSurfaceContainerHigh,
    surfaceContainerHighest = BrandDarkSurfaceContainerHighest,
)

/**
 * Marka yazı tipi ailesi — Plus Jakarta Sans (issue #241, OFL-1.1).
 *
 * `minSdk` 24 olduğu için değişken font yerine beş statik ağırlık gömülüdür.
 */
internal val PlusJakartaSansFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold),
)

/**
 * Büyük başlıklarda (`display*`, `headline*`) sıkı harf aralığı.
 *
 * Değer **em tabanlı** (`-0.02em`): sabit `-0.5.sp` yalnız tek bir punto için
 * doğruydu; em, 57 sp'lik `displayLarge` ile 24 sp'lik `headlineSmall`
 * arasında aynı oransal sıkılığı korur.
 */
internal val HeadingLetterSpacing = (-0.02).em

/**
 * Marka tipografisi (issue #241): tüm Material 3 stillerinde [PlusJakartaSansFontFamily]
 * kullanılır; boyut ve satır yükseklikleri M3 varsayılanında bırakılır (%200 font
 * ölçeği ve erişilebilirlik kapıları korunur).
 */
internal val BrandTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = HeadingLetterSpacing,
        ),
        displayMedium = base.displayMedium.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = HeadingLetterSpacing,
        ),
        displaySmall = base.displaySmall.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = HeadingLetterSpacing,
        ),
        headlineLarge = base.headlineLarge.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = HeadingLetterSpacing,
        ),
        headlineMedium = base.headlineMedium.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = HeadingLetterSpacing,
        ),
        headlineSmall = base.headlineSmall.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = HeadingLetterSpacing,
        ),
        titleLarge = base.titleLarge.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.Bold,
        ),
        titleMedium = base.titleMedium.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.SemiBold,
        ),
        titleSmall = base.titleSmall.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.SemiBold,
        ),
        bodyLarge = base.bodyLarge.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.Normal,
        ),
        bodyMedium = base.bodyMedium.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.Normal,
        ),
        bodySmall = base.bodySmall.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.Normal,
        ),
        labelLarge = base.labelLarge.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.SemiBold,
        ),
        labelMedium = base.labelMedium.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.SemiBold,
        ),
        labelSmall = base.labelSmall.copy(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.SemiBold,
        ),
    )
}

/** Yuvarlatılmış, kart tabanlı yüzey dili (ROADMAP 11a). */
private val BrandShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun FridgeWizardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Hareket tercihi tema seviyesinde bir kez okunur (issue #25): her animasyonlu
    // bileşen sistem ayarını ayrı ayrı sorgulamaz, tek kaynak buradan dağıtılır.
    val reduceMotion by rememberSystemReduceMotion()

    CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = BrandTypography,
            shapes = BrandShapes,
            content = content,
        )
    }
}
