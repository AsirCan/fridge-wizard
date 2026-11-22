package com.fridgewizard.app.presentation.camera

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.adaptive.assertNoViolations
import com.fridgewizard.app.adaptive.auditAdaptive
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Kamera ve izin gerekçesi ekranlarının %200 yazı ölçeğinde kaydırma ve
 * erişilebilirlik testleri (issue #239).
 *
 * Robolectric JVM ortamında gerçek kamera donanımı, CameraX
 * `ProcessCameraProvider` yaşam döngüsü ve `PreviewView` yüzeyi çalışmadığı
 * için önizleme içeren `GRANTED` durumu burada değil, cihaz/emülatör
 * testlerinde doğrulanır; önizleme dışı durumlar ve izin gerekçesi ise
 * yerel Compose/Robolectric ortamında doğrudan sınanır.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CameraScreenAccessibilityTest {

    @Test
    @Config(sdk = [34], qualifiers = "tr-rTR-w320dp-h400dp-xhdpi")
    fun `izin gerekcesi 200 font olceginde dugmelere kaydirarak ulasilir`() = runComposeUiTest {
        var granted = 0
        var dismissed = 0
        setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, 2f)) {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        CameraPermissionRationaleContent(
                            onGrantClick = { granted++ },
                            onDismissClick = { dismissed++ },
                        )
                    }
                }
            }
        }

        // Küçük pencerede %200 yazı ölçeğiyle açıklama metni düğmeleri ekran dışına iter;
        // dikey kaydırma olmadan görünmezken kaydırılarak görünür ve tıklanabilir olurlar.
        onNodeWithTag("camera_rationale_deny_button").assertIsNotDisplayed()
        onNodeWithTag("camera_rationale_grant_button").assertIsNotDisplayed()

        onNodeWithTag("camera_rationale_deny_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        onNodeWithTag("camera_rationale_grant_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        assertEquals(1, dismissed)
        assertEquals(1, granted)
    }

    @Test
    @Config(sdk = [34], qualifiers = "tr-rTR-w320dp-h400dp-xhdpi")
    fun `izin kalici reddedildiginde 200 font olceginde ayarlar dugmesine kaydirarak ulasilir`() =
        runComposeUiTest {
            var openedSettings = 0
            setContent {
                val base = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(base.density, 2f)) {
                    FridgeWizardTheme {
                        CompositionLocalProvider(LocalReduceMotion provides true) {
                            CameraContent(
                                state = CameraUiState(
                                    isCameraAvailable = true,
                                    permissionState = CameraPermissionState.PERMANENTLY_DENIED,
                                ),
                                onNavigateBack = {},
                                onRequestPermission = {},
                                onDismissRationale = {},
                                onOpenSettings = { openedSettings++ },
                                onImageCaptureReady = {},
                                onBindError = {},
                                onCaptureClick = {},
                            )
                        }
                    }
                }
            }

            onNodeWithTag("open_settings_button").assertIsNotDisplayed()

            onNodeWithTag("open_settings_button")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()

            assertEquals(1, openedSettings)
        }

    @Test
    fun `kamera kullanilamiyorken 200 font olceginde geri dugmesi ulasilabilir ve kapilardan gecer`() {
        runComposeUiTest {
            var navigatedBack = 0
            setContent {
                val base = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(base.density, 2f)) {
                    FridgeWizardTheme {
                        CompositionLocalProvider(LocalReduceMotion provides true) {
                            CameraContent(
                                state = CameraUiState(isCameraAvailable = false),
                                onNavigateBack = { navigatedBack++ },
                                onRequestPermission = {},
                                onDismissRationale = {},
                                onOpenSettings = {},
                                onImageCaptureReady = {},
                                onBindError = {},
                                onCaptureClick = {},
                            )
                        }
                    }
                }
            }

            onNodeWithText("Geri").performScrollTo().assertIsDisplayed().performClick()
            assertEquals(1, navigatedBack)
        }

        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditScreen {
                CameraContent(
                    state = CameraUiState(isCameraAvailable = false),
                    onNavigateBack = {},
                    onRequestPermission = {},
                    onDismissRationale = {},
                    onOpenSettings = {},
                    onImageCaptureReady = {},
                    onBindError = {},
                    onCaptureClick = {},
                )
            }.assertNoViolations("Kamera — kullanılamıyor")

            auditAdaptive(
                requiredTags = listOf("back_button"),
                topLevel = false,
            ) {
                CameraContent(
                    state = CameraUiState(isCameraAvailable = false),
                    onNavigateBack = {},
                    onRequestPermission = {},
                    onDismissRationale = {},
                    onOpenSettings = {},
                    onImageCaptureReady = {},
                    onBindError = {},
                    onCaptureClick = {},
                )
            }.assertNoViolations("Kamera — kullanılamıyor")
        } finally {
            Locale.setDefault(originalLocale)
            RuntimeEnvironment.setQualifiers("tr-rTR-w411dp-h891dp-xhdpi")
        }
    }
}
