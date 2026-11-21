package com.fridgewizard.app.presentation.importrecipe

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * İçe aktarma önizlemesinde alerjen uyarı ve hatırlatma kartlarının görünürlük
 * ve erişilebilirlik testleri (issue #233, ADR-0024).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImportPreviewAllergenTest {

    @Test
    fun `kullanici alerjeni varken eslesme yoksa onizlemede hatirlatma karti gorunur`() = runComposeUiTest {
        val state = ScreenshotFixtures.importPreview.copy(
            allergenWarnings = emptyList(),
            userAllergens = listOf("yer fıstığı"),
            unmatchedAllergens = listOf("yer fıstığı"),
        )

        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    ImportPreviewContent(
                        state = state,
                        onAction = {},
                        onNavigateBack = {},
                    )
                }
            }
        }

        onNodeWithTag("import_allergen_warnings").assertDoesNotExist()
        onNodeWithTag("import_allergen_reminder").performScrollTo().assertIsDisplayed()
        onNodeWithText("yer fıstığı", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `onizlemede uyari varken eslesmeyen diger alerjen icin hatirlatma da gorunur ve a11y kapisindan gecer`() {
        val state = ScreenshotFixtures.importPreview.copy(
            allergenWarnings = listOf(
                "Otomatik kontrol: Bu tarif 'gluten' içerebilir. Malzemeleri ve ürün etiketlerini kontrol edin.",
            ),
            userAllergens = listOf("gluten", "yer fıstığı"),
            unmatchedAllergens = listOf("yer fıstığı"),
        )

        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        ImportPreviewContent(
                            state = state,
                            onAction = {},
                            onNavigateBack = {},
                        )
                    }
                }
            }

            onNodeWithTag("import_allergen_warnings").performScrollTo().assertIsDisplayed()
            onNodeWithTag("import_allergen_reminder").performScrollTo().assertIsDisplayed()
            onNodeWithText("yer fıstığı", substring = true).performScrollTo().assertIsDisplayed()
        }

        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditScreen {
                ImportPreviewContent(
                    state = state,
                    onAction = {},
                    onNavigateBack = {},
                )
            }.assertNoViolations("İçe aktarma önizlemesi — alerjen uyarısı ve hatırlatması")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
