package com.fridgewizard.app

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.fridgewizard.app.ui.theme.DarkColorScheme
import com.fridgewizard.app.ui.theme.LightColorScheme
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Marka paletinin kontrast denetimi (issue #15, ADR-0013).
 *
 * Bu testin eski hâli yalnız **sıralama** kontrol ediyordu: açık temanın zemini
 * koyu temanınkinden aydınlık mı, içerik zeminden koyu mu. İkisi de doğruydu ve
 * hiçbir şey söylemiyordu — sıralaması doğru ama okunmayan bir palet de aynı
 * testleri geçerdi. Burada ölçülen şey artık gerçek **kontrast oranı**.
 *
 * Eşik WCAG 2.1 AA: normal gövde metni için 4,5:1. AAA (7:1) hedeflenmedi;
 * marka renklerini koruyarak her rolde 7:1 tutturmak paleti griye çeker.
 */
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

    /**
     * Material 3 rol sözleşmesi: her `on*` rengi, eşi olan zeminde okunabilmeli.
     * Bir rol çifti bozulursa bu, o rolü kullanan **her** bileşende bozuktur.
     */
    @Test
    fun materialRolePairsMeetAaContrast() {
        forEachScheme { name, scheme ->
            listOf(
                "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
                "onPrimaryContainer/primaryContainer" to
                    (scheme.onPrimaryContainer to scheme.primaryContainer),
                "onSecondary/secondary" to (scheme.onSecondary to scheme.secondary),
                "onSecondaryContainer/secondaryContainer" to
                    (scheme.onSecondaryContainer to scheme.secondaryContainer),
                "onTertiary/tertiary" to (scheme.onTertiary to scheme.tertiary),
                "onTertiaryContainer/tertiaryContainer" to
                    (scheme.onTertiaryContainer to scheme.tertiaryContainer),
                "onError/error" to (scheme.onError to scheme.error),
                "onErrorContainer/errorContainer" to
                    (scheme.onErrorContainer to scheme.errorContainer),
                "onBackground/background" to (scheme.onBackground to scheme.background),
                "onSurface/surface" to (scheme.onSurface to scheme.surface),
                "onSurfaceVariant/surfaceVariant" to
                    (scheme.onSurfaceVariant to scheme.surfaceVariant),
            ).forEach { (pair, colors) ->
                assertAaContrast(name, pair, colors.first, colors.second)
            }
        }
    }

    /**
     * Yüzey tonları arasında gezinen içerik renkleri.
     *
     * M3'te kart, sayfa ve alt sayfa farklı `surfaceContainer*` tonları kullanır;
     * aynı metin rengi bunların hepsinin üstüne düşebilir. Yalnız `surface`e karşı
     * ölçmek yanıltıcıydı: `primary` orada 4,90 ile geçerken en koyu kart tonunda
     * 3,98'e iniyordu (issue #15 bulgusu — palet bu yüzden koyultuldu).
     */
    @Test
    fun contentColorsMeetAaOnEverySurfaceTone() {
        forEachScheme { name, scheme ->
            val surfaces = listOf(
                "surface" to scheme.surface,
                "surfaceContainerLowest" to scheme.surfaceContainerLowest,
                "surfaceContainerLow" to scheme.surfaceContainerLow,
                "surfaceContainer" to scheme.surfaceContainer,
                "surfaceContainerHigh" to scheme.surfaceContainerHigh,
                "surfaceContainerHighest" to scheme.surfaceContainerHighest,
            )
            val contents = listOf(
                "onSurface" to scheme.onSurface,
                "onSurfaceVariant" to scheme.onSurfaceVariant,
                // `primary` gövde metni olarak kullanılıyor (ör. seçici sayfasının
                // grup başlıkları), yalnız düğme zemini değil.
                "primary" to scheme.primary,
                "error" to scheme.error,
            )
            surfaces.forEach { (surfaceName, surface) ->
                contents.forEach { (contentName, content) ->
                    assertAaContrast(name, "$contentName/$surfaceName", content, surface)
                }
            }
        }
    }

    /**
     * `outline` gerçek bir sınır rengidir — giriş alanlarının kenarlığı buradan
     * gelir ve kontrolü tanımlar; WCAG 1.4.11 metin dışı 3:1 eşiği geçerlidir.
     *
     * **`outline` denetleniyor, `outlineVariant` denetlenmiyor.** Ayrım bilinçli:
     * `outlineVariant` M3'te ayraç (divider) rengidir, bir kontrolü tanımlamaz.
     * Ölçülen değerleri 1,62 (açık) ve 2,00 (koyu) — 3:1'in altında ve öyle
     * kalması doğru. Ayraçları 3:1'e çıkarmak, sayfayı bölen çizgileri metin
     * kadar baskın hâle getirir. Sessizce atlamak yerine burada yazılı bir
     * istisna olarak duruyor.
     */
    @Test
    fun outlineMeetsNonTextContrast() {
        forEachScheme { name, scheme ->
            assertContrast(
                scheme = name,
                pair = "outline/surface",
                foreground = scheme.outline,
                background = scheme.surface,
                minimum = NON_TEXT_MINIMUM,
            )
        }
    }

    private fun forEachScheme(block: (String, ColorScheme) -> Unit) {
        block("açık", LightColorScheme)
        block("koyu", DarkColorScheme)
    }

    private fun assertAaContrast(
        scheme: String,
        pair: String,
        foreground: Color,
        background: Color,
    ) = assertContrast(scheme, pair, foreground, background, AA_TEXT_MINIMUM)

    private fun assertContrast(
        scheme: String,
        pair: String,
        foreground: Color,
        background: Color,
        minimum: Double,
    ) {
        val ratio = contrastRatio(foreground, background)
        assertTrue(
            "$scheme tema — $pair kontrastı %.2f:1, en az %.1f:1 olmalı"
                .format(ratio, minimum),
            ratio >= minimum,
        )
    }

    private companion object {
        /** WCAG 2.1 AA, normal gövde metni. */
        const val AA_TEXT_MINIMUM = 4.5

        /** WCAG 2.1 AA, metin dışı içerik (1.4.11) — kontrolü tanımlayan sınırlar. */
        const val NON_TEXT_MINIMUM = 3.0
    }
}

/**
 * WCAG 2.1 kontrast oranı: `(L1 + 0,05) / (L2 + 0,05)`.
 *
 * Compose'un `Color.luminance()`'ı da göreli parlaklık verir ama sRGB
 * doğrusallaştırmasını WCAG'ın eşiğiyle birebir aynı yapmayabilir; ölçüt bir
 * standarda dayandığı için hesap burada standardın kendi formülüyle açıkça
 * yazılıyor.
 */
private fun contrastRatio(foreground: Color, background: Color): Double {
    val l1 = relativeLuminance(foreground)
    val l2 = relativeLuminance(background)
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}

private fun relativeLuminance(color: Color): Double {
    fun channel(value: Float): Double {
        val c = value.toDouble()
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }
    return 0.2126 * channel(color.red) +
        0.7152 * channel(color.green) +
        0.0722 * channel(color.blue)
}
