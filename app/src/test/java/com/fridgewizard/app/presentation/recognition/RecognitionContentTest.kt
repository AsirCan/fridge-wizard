package com.fridgewizard.app.presentation.recognition

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Tanıma ekranının **etkileşim** testleri (issue #28).
 *
 * Üç kapı (görsel, erişilebilirlik, adaptif) ekranı yalnız **çizer**: düğmenin
 * yerinde ve etiketli olduğunu görürler, dokununca ne olduğunu görmezler. Bu
 * sınıf o boşluğu kapatır — hangi eylemin, hangi durumda dışarı verildiği.
 *
 * Emülatör gerekmez; Robolectric üzerinde `build-test-lint` içinde koşar.
 * `qualifiers` erişilebilirlik kapısıyla aynı yüzeyi verir, `LocalReduceMotion`
 * ise aday listesinin beliriş animasyonunu kapatır: animasyon ortasında
 * yapılan bir dokunuş, geçici bir yerleşime dokunmak olurdu.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
class RecognitionContentTest {

    private fun content(
        state: RecognitionUiState,
        onAction: (RecognitionAction) -> Unit = {},
        onPickPhoto: () -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                RecognitionContent(
                    state = state,
                    onAction = onAction,
                    onNavigateBack = {},
                    onPickPhoto = onPickPhoto,
                )
            }
        }
    }

    /**
     * Sonuç gelmeden onay düğmesi **hiç bestelenmez**. Pasif bir düğme
     * göstermek, kullanıcıya henüz var olmayan bir seçim üzerinde
     * çalışabileceğini ima ederdi.
     */
    @Test
    fun `sonuc gelmeden onay dugmesi cizilmez`() = runComposeUiTest {
        setContent(
            content(
                RecognitionUiState(
                    candidates = ScreenshotFixtures.recognitionCandidates,
                    hasResult = false,
                ),
            ),
        )

        onNodeWithTag("confirm_selection_button").assertDoesNotExist()
    }

    /** Sonuç var ama kullanıcı her adayın işaretini kaldırdı: onay pasiftir. */
    @Test
    fun `secim bosken onay dugmesi pasiftir`() = runComposeUiTest {
        setContent(
            content(
                ScreenshotFixtures.recognitionState.copy(selectedIds = emptySet()),
            ),
        )

        onNodeWithTag("confirm_selection_button")
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    @Test
    fun `en az bir aday seciliyken onay dugmesi etkindir`() = runComposeUiTest {
        setContent(content(ScreenshotFixtures.recognitionState))

        onNodeWithTag("confirm_selection_button").assertIsEnabled()
    }

    /**
     * Dokunma hedefi ayrık onay kutusu değil, **satırın tamamıdır** (issue #15).
     * Aday adına dokunmak da seçimi değiştirmeli.
     */
    @Test
    fun `aday satirina dokunmak o adayin secimini degistirir`() = runComposeUiTest {
        val actions = mutableListOf<RecognitionAction>()
        setContent(content(ScreenshotFixtures.recognitionState, onAction = { actions += it }))

        onNodeWithText("Patlıcan").performClick()

        assertEquals(listOf(RecognitionAction.ToggleCandidate("cand-3")), actions)
    }

    @Test
    fun `onay dugmesi secimi yayinlar`() = runComposeUiTest {
        val actions = mutableListOf<RecognitionAction>()
        setContent(content(ScreenshotFixtures.recognitionState, onAction = { actions += it }))

        onNodeWithTag("confirm_selection_button").performClick()

        assertEquals(listOf(RecognitionAction.ConfirmSelection), actions)
    }

    /**
     * Kamerası olmayan cihazda "fotoğraf çek" düğmesi çizilmez; galeri yolu
     * her koşulda durur. Pasif bir kamera düğmesi, cihazın yapamayacağı bir
     * şeyi vaat ederdi.
     */
    @Test
    fun `kamera yoksa fotograf cek dugmesi cizilmez ama galeri durur`() = runComposeUiTest {
        setContent(content(RecognitionUiState(isCameraAvailable = false)))

        onNodeWithTag("take_photo_button").assertDoesNotExist()
        onNodeWithTag("pick_photo_button").assertIsDisplayed().assertIsEnabled()
    }

    /** İşlem sürerken yeni görsel seçimi kapalı: ikinci bir AI çağrısı ücretlidir. */
    @Test
    fun `islem surerken gorsel secme dugmeleri pasiftir`() = runComposeUiTest {
        setContent(content(RecognitionUiState(isProcessing = true, isCameraAvailable = true)))

        onNodeWithTag("pick_photo_button").assertIsNotEnabled()
        onNodeWithTag("take_photo_button").assertIsNotEnabled()
    }

    @Test
    fun `hata durumunda hata metni gosterilir`() = runComposeUiTest {
        setContent(content(RecognitionUiState(error = AppError.Network)))

        onNodeWithTag("error_text").assertIsDisplayed()
    }
}
