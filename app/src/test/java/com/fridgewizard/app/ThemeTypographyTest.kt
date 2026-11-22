package com.fridgewizard.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.ResourceFont
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.ui.theme.BrandTypography
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.HeadingLetterSpacing
import com.fridgewizard.app.ui.theme.PlusJakartaSansFontFamily
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Marka tipografisi sözleşmesi (issue #241).
 *
 * Tüm Material 3 stillerinin Plus Jakarta Sans ailesini ve beklenen ağırlıkları
 * kullandığını, başlık/gövde harf aralığı ile M3 varsayılan boyut/satır
 * yüksekliği değerlerinin korunduğunu ve marka tipografisinin temaya bağlandığını
 * doğrular.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ThemeTypographyTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val defaultTypography = Typography()

    private val allStyles: List<Pair<String, TextStyle>> = listOf(
        "displayLarge" to BrandTypography.displayLarge,
        "displayMedium" to BrandTypography.displayMedium,
        "displaySmall" to BrandTypography.displaySmall,
        "headlineLarge" to BrandTypography.headlineLarge,
        "headlineMedium" to BrandTypography.headlineMedium,
        "headlineSmall" to BrandTypography.headlineSmall,
        "titleLarge" to BrandTypography.titleLarge,
        "titleMedium" to BrandTypography.titleMedium,
        "titleSmall" to BrandTypography.titleSmall,
        "bodyLarge" to BrandTypography.bodyLarge,
        "bodyMedium" to BrandTypography.bodyMedium,
        "bodySmall" to BrandTypography.bodySmall,
        "labelLarge" to BrandTypography.labelLarge,
        "labelMedium" to BrandTypography.labelMedium,
        "labelSmall" to BrandTypography.labelSmall,
    )

    @Test
    fun fontFamilyContainsAllFiveStaticWeights() {
        val fonts = (PlusJakartaSansFontFamily as FontListFontFamily).fonts
            .map { it as ResourceFont }
            .associate { it.weight to it.resId }

        assertEquals(
            mapOf(
                FontWeight.W400 to R.font.plus_jakarta_sans_regular,
                FontWeight.W500 to R.font.plus_jakarta_sans_medium,
                FontWeight.W600 to R.font.plus_jakarta_sans_semibold,
                FontWeight.W700 to R.font.plus_jakarta_sans_bold,
                FontWeight.W800 to R.font.plus_jakarta_sans_extrabold,
            ),
            fonts,
        )
    }

    @Test
    fun allMaterial3StylesUseBrandFontFamily() {
        allStyles.forEach { (name, style) ->
            assertEquals(
                "$name stili PlusJakartaSansFontFamily kullanmalı",
                PlusJakartaSansFontFamily,
                style.fontFamily,
            )
        }
    }

    @Test
    fun displayAndHeadlineStylesUseW800AndTightLetterSpacing() {
        listOf(
            "displayLarge" to BrandTypography.displayLarge,
            "displayMedium" to BrandTypography.displayMedium,
            "displaySmall" to BrandTypography.displaySmall,
            "headlineLarge" to BrandTypography.headlineLarge,
            "headlineMedium" to BrandTypography.headlineMedium,
            "headlineSmall" to BrandTypography.headlineSmall,
        ).forEach { (name, style) ->
            assertEquals("$name ağırlığı W800 olmalı", FontWeight.W800, style.fontWeight)
            assertEquals("$name letterSpacing değeri", HeadingLetterSpacing, style.letterSpacing)
        }
    }

    @Test
    fun titleAndLabelStylesUseExpectedWeights() {
        assertEquals("titleLarge ağırlığı W700 olmalı", FontWeight.W700, BrandTypography.titleLarge.fontWeight)
        listOf(
            "titleMedium" to BrandTypography.titleMedium,
            "titleSmall" to BrandTypography.titleSmall,
            "labelLarge" to BrandTypography.labelLarge,
            "labelMedium" to BrandTypography.labelMedium,
            "labelSmall" to BrandTypography.labelSmall,
        ).forEach { (name, style) ->
            assertEquals("$name ağırlığı W600 olmalı", FontWeight.W600, style.fontWeight)
        }
    }

    @Test
    fun bodyStylesUseW400AndPreserveDefaultLetterSpacing() {
        listOf(
            Triple("bodyLarge", BrandTypography.bodyLarge, defaultTypography.bodyLarge),
            Triple("bodyMedium", BrandTypography.bodyMedium, defaultTypography.bodyMedium),
            Triple("bodySmall", BrandTypography.bodySmall, defaultTypography.bodySmall),
        ).forEach { (name, brand, base) ->
            assertEquals("$name ağırlığı W400 olmalı", FontWeight.W400, brand.fontWeight)
            assertEquals("$name letterSpacing M3 varsayılanında kalmalı", base.letterSpacing, brand.letterSpacing)
        }
    }

    /**
     * Tema bağlantısı kapısı: `typography = BrandTypography` silinirse bu test
     * kırılır; tipografi sözleşmesi yalnız veri sınıfında değil temada da geçerli.
     */
    @Test
    fun fridgeWizardThemeUsesBrandTypographyInMaterialTheme() {
        lateinit var observed: Typography
        composeRule.setContent {
            FridgeWizardTheme {
                observed = MaterialTheme.typography
            }
        }
        assertEquals(BrandTypography, observed)
    }

    @Test
    fun allStylesPreserveMaterial3DefaultFontSizeAndLineHeight() {
        val defaultStyles = listOf(
            defaultTypography.displayLarge,
            defaultTypography.displayMedium,
            defaultTypography.displaySmall,
            defaultTypography.headlineLarge,
            defaultTypography.headlineMedium,
            defaultTypography.headlineSmall,
            defaultTypography.titleLarge,
            defaultTypography.titleMedium,
            defaultTypography.titleSmall,
            defaultTypography.bodyLarge,
            defaultTypography.bodyMedium,
            defaultTypography.bodySmall,
            defaultTypography.labelLarge,
            defaultTypography.labelMedium,
            defaultTypography.labelSmall,
        )
        allStyles.zip(defaultStyles).forEach { (namedBrand, base) ->
            val (name, brand) = namedBrand
            assertEquals("$name fontSize M3 varsayılanında kalmalı", base.fontSize, brand.fontSize)
            assertEquals("$name lineHeight M3 varsayılanında kalmalı", base.lineHeight, brand.lineHeight)
        }
    }
}
