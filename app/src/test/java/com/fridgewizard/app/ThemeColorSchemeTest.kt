package com.fridgewizard.app

import androidx.compose.ui.graphics.luminance
import com.fridgewizard.app.ui.theme.DarkColorScheme
import com.fridgewizard.app.ui.theme.LightColorScheme
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeColorSchemeTest {
    @Test
    fun lightThemeUsesALighterBackgroundThanDarkTheme() {
        assertTrue(
            LightColorScheme.background.luminance() >
                DarkColorScheme.background.luminance(),
        )
    }

    @Test
    fun lightThemeUsesDarkContentOnItsBackground() {
        assertTrue(
            LightColorScheme.onBackground.luminance() <
                LightColorScheme.background.luminance(),
        )
    }

    @Test
    fun darkThemeUsesLightContentOnItsBackground() {
        assertTrue(
            DarkColorScheme.onBackground.luminance() >
                DarkColorScheme.background.luminance(),
        )
    }
}