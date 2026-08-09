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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

/** Başlıklarda belirgin ağırlık, gövdede rahat satır aralığı. */
private val BrandTypography = Typography().let { base ->
    base.copy(
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.copy(lineHeight = 24.sp),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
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
