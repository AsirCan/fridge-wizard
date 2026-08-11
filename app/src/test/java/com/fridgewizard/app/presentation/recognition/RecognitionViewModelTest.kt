package com.fridgewizard.app.presentation.recognition

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.data.session.InMemoryRecognitionSessionRepository
import com.fridgewizard.app.domain.model.Ingredient
import com.fridgewizard.app.domain.model.IngredientSource
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.repository.ImageEncoder
import com.fridgewizard.app.domain.repository.IngredientRecognitionRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.afterProcessDeath
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RecognitionViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private class FakeImageEncoder(
        var result: AppResult<String> = AppResult.success("aGVsbG8="),
    ) : ImageEncoder {
        var lastUriString: String? = null
        override suspend fun encodeForUpload(uriString: String): AppResult<String> {
            lastUriString = uriString
            return result
        }
    }

    private class FakeRecognitionRepository(
        var result: AppResult<List<Ingredient>> = AppResult.success(emptyList()),
    ) : IngredientRecognitionRepository {
        var lastLanguage: RecipeLanguage? = null
        var callCount = 0
        override suspend fun recognize(
            imageBase64: String,
            language: RecipeLanguage,
        ): AppResult<List<Ingredient>> {
            callCount++
            lastLanguage = language
            return result
        }
    }

    private val testDispatcher = StandardTestDispatcher()
    private val encoder = FakeImageEncoder()
    private val recognition = FakeRecognitionRepository()
    private val session = InMemoryRecognitionSessionRepository()
    private val userPreferences = FakeUserPreferencesRepository()

    private fun candidate(id: String, name: String, confidence: Double) = Ingredient(
        id = id,
        name = name,
        source = IngredientSource.IMAGE,
        confidence = confidence,
        userVerified = false,
    )

    private fun createViewModel(
        deviceLanguage: RecipeLanguage = RecipeLanguage.TURKISH,
        hasCamera: Boolean = true,
        savedState: SavedStateHandle = SavedStateHandle(),
    ) = RecognitionViewModel(
        imageEncoder = encoder,
        recognitionRepository = recognition,
        recognitionSession = session,
        userPreferences = userPreferences,
        dispatchers = TestDispatcherProvider(testDispatcher),
        languageProvider = { deviceLanguage },
        savedState = savedState,
        cameraAvailabilityChecker = { hasCamera },
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `picked image flows through encoding and recognition`() = runTest(testDispatcher) {
        recognition.result = AppResult.success(
            listOf(
                candidate("ing-1", "domates", confidence = 0.94),
                candidate("ing-2", "maydanoz", confidence = 0.42),
            ),
        )
        val viewModel = createViewModel()

        viewModel.onAction(RecognitionAction.ImagePicked("content://photo/1"))
        assertTrue(viewModel.state.value.isProcessing)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isProcessing)
        assertTrue(state.hasResult)
        assertNull(state.error)
        assertEquals(2, state.candidates.size)
        assertEquals("content://photo/1", encoder.lastUriString)
        // Yüksek güvenli aday seçili gelir; düşük güvenli gelmez (ROADMAP ilke 2).
        assertEquals(setOf("ing-1"), state.selectedIds)
    }

    @Test
    fun `unreadable image surfaces image error without calling the service`() = runTest(testDispatcher) {
        encoder.result = AppResult.failure(AppError.ImageUnreadable)
        val viewModel = createViewModel()

        viewModel.onAction(RecognitionAction.ImagePicked("content://photo/1"))
        advanceUntilIdle()

        assertEquals(AppError.ImageUnreadable, viewModel.state.value.error)
        assertEquals(0, recognition.callCount)
    }

    @Test
    fun `recognition failure is surfaced`() = runTest(testDispatcher) {
        recognition.result = AppResult.failure(AppError.Network)
        val viewModel = createViewModel()

        viewModel.onAction(RecognitionAction.ImagePicked("content://photo/1"))
        advanceUntilIdle()

        assertEquals(AppError.Network, viewModel.state.value.error)
        assertFalse(viewModel.state.value.hasResult)
    }

    @Test
    fun `preferred language overrides device language for recognition`() = runTest(testDispatcher) {
        userPreferences.setPreferredRecipeLanguage(RecipeLanguage.ENGLISH)
        val viewModel = createViewModel(deviceLanguage = RecipeLanguage.TURKISH)

        viewModel.onAction(RecognitionAction.ImagePicked("content://photo/1"))
        advanceUntilIdle()

        assertEquals(RecipeLanguage.ENGLISH, recognition.lastLanguage)
    }

    @Test
    fun `toggle adds and removes candidate selection`() = runTest(testDispatcher) {
        recognition.result = AppResult.success(listOf(candidate("ing-1", "domates", 0.9)))
        val viewModel = createViewModel()
        viewModel.onAction(RecognitionAction.ImagePicked("content://photo/1"))
        advanceUntilIdle()

        viewModel.onAction(RecognitionAction.ToggleCandidate("ing-1"))
        assertTrue(viewModel.state.value.selectedIds.isEmpty())

        viewModel.onAction(RecognitionAction.ToggleCandidate("ing-1"))
        assertEquals(setOf("ing-1"), viewModel.state.value.selectedIds)
    }

    @Test
    fun `confirm publishes only selected candidates as user verified`() = runTest(testDispatcher) {
        recognition.result = AppResult.success(
            listOf(
                candidate("ing-1", "domates", 0.94),
                candidate("ing-2", "maydanoz", 0.42),
            ),
        )
        val viewModel = createViewModel()
        viewModel.onAction(RecognitionAction.ImagePicked("content://photo/1"))
        advanceUntilIdle()

        viewModel.onAction(RecognitionAction.ConfirmSelection)
        advanceUntilIdle()

        val published = session.recognizedIngredients.value
        assertEquals(1, published.size)
        assertEquals("domates", published.single().name)
        assertTrue(published.single().userVerified)
        assertEquals(IngredientSource.IMAGE, published.single().source)
        assertEquals(RecognitionEffect.SelectionPublished, viewModel.effects.first())
    }

    @Test
    fun `confirm with empty selection is ignored`() = runTest(testDispatcher) {
        recognition.result = AppResult.success(listOf(candidate("ing-1", "maydanoz", 0.42)))
        val viewModel = createViewModel()
        viewModel.onAction(RecognitionAction.ImagePicked("content://photo/1"))
        advanceUntilIdle()

        viewModel.onAction(RecognitionAction.ConfirmSelection)
        advanceUntilIdle()

        assertTrue(session.recognizedIngredients.value.isEmpty())
    }

    @Test
    fun `duplicate image pick while processing is ignored`() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        viewModel.onAction(RecognitionAction.ImagePicked("content://photo/1"))
        viewModel.onAction(RecognitionAction.ImagePicked("content://photo/2"))
        advanceUntilIdle()

        assertEquals(1, recognition.callCount)
    }

    @Test
    fun `camera availability is set in state`() {
        val viewModelWithCamera = createViewModel(hasCamera = true)
        assertTrue(viewModelWithCamera.state.value.isCameraAvailable)

        val viewModelWithoutCamera = createViewModel(hasCamera = false)
        assertFalse(viewModelWithoutCamera.state.value.isCameraAvailable)
    }

    @Test
    fun `take photo clicked sends NavigateToCamera effect`() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        viewModel.onAction(RecognitionAction.TakePhotoClicked)

        assertEquals(RecognitionEffect.NavigateToCamera, viewModel.effects.first())
    }

    // --- Süreç ölümü (issue #16, ADR-0014) ---

    /**
     * Tanıma sonucu **ücretli** bir çağrının çıktısıdır. Süreç ölümünde
     * kaybolursa kullanıcı fotoğrafı yeniden çeker ve aynı çağrı ikinci kez
     * yapılır; test bunu [FakeRecognitionRepository.callCount] ile sabitliyor.
     */
    @Test
    fun `sürec olumunde adaylar ve secim korunur, tanima tekrar cagrilmaz`() = runTest(testDispatcher) {
        recognition.result = AppResult.success(
            listOf(candidate("c-1", "domates", 0.9), candidate("c-2", "biber", 0.4)),
        )
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState = savedState)
        viewModel.onAction(RecognitionAction.ImagePicked("content://photo/1"))
        advanceUntilIdle()
        // Düşük güvenli aday seçili gelmez; kullanıcı onu elle işaretliyor.
        viewModel.onAction(RecognitionAction.ToggleCandidate("c-2"))
        advanceUntilIdle()

        val restored = createViewModel(savedState = savedState.afterProcessDeath())
        advanceUntilIdle()

        val state = restored.state.value
        assertEquals(listOf("domates", "biber"), state.candidates.map { it.name })
        assertEquals(setOf("c-1", "c-2"), state.selectedIds)
        assertTrue(state.hasResult)
        // Güven değeri de dönmeli: düşük güvenli aday ekranda öyle işaretleniyor.
        assertTrue(state.candidates[1].isLowConfidence)
        assertEquals("tanıma isteği süreç ölümünden sonra tekrarlanmış", 1, recognition.callCount)
    }

    /**
     * Süreç ölürken uçan bir iş vardı. `isProcessing` geri yüklenseydi ekran,
     * hiçbir zaman bitmeyecek bir iskeletle açılırdı; kullanıcının bundan
     * kaçış yolu yok.
     */
    @Test
    fun `sürec olumu isleniyor halini tasimaz`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState = savedState)
        viewModel.onAction(RecognitionAction.ImagePicked("content://photo/1"))
        // advanceUntilIdle yok: iş bilinçli olarak uçarken bırakılıyor.
        assertTrue(viewModel.state.value.isProcessing)

        val restored = createViewModel(savedState = savedState.afterProcessDeath())

        assertFalse(restored.state.value.isProcessing)
    }

    /** Geri yüklenen adaylar yalnız görünmez, kullanılabilir de olmalı. */
    @Test
    fun `geri yuklenen secim onaylanip oturuma yayinlanabilir`() = runTest(testDispatcher) {
        recognition.result = AppResult.success(listOf(candidate("c-1", "domates", 0.9)))
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState = savedState)
        viewModel.onAction(RecognitionAction.ImagePicked("content://photo/1"))
        advanceUntilIdle()

        val restored = createViewModel(savedState = savedState.afterProcessDeath())
        restored.onAction(RecognitionAction.ConfirmSelection)
        advanceUntilIdle()

        val published = session.recognizedIngredients.value
        assertEquals(listOf("domates"), published.map { it.name })
        assertTrue(published.single().userVerified)
    }
}
