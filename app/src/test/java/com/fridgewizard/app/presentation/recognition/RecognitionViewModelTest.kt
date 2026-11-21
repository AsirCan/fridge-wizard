package com.fridgewizard.app.presentation.recognition

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.data.session.InMemoryCapturedPhotoStore
import com.fridgewizard.app.data.session.InMemoryRecognitionSessionRepository
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.core.model.IngredientSource
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.domain.model.CapturedPhoto
import com.fridgewizard.app.domain.repository.CapturedPhotoStore
import com.fridgewizard.app.domain.repository.ImageEncoder
import com.fridgewizard.app.domain.repository.IngredientRecognitionRepository
import com.fridgewizard.app.presentation.navigation.KEY_CAMERA_PHOTO_TOKEN
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.afterProcessDeath
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertNotNull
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
        var lastBytes: ByteArray? = null
        var lastRotationDegrees: Int? = null
        override suspend fun encodeForUpload(uriString: String): AppResult<String> {
            lastUriString = uriString
            return result
        }

        override suspend fun encodeBytesForUpload(
            jpegBytes: ByteArray,
            rotationDegrees: Int,
        ): AppResult<String> {
            lastBytes = jpegBytes.copyOf()
            lastRotationDegrees = rotationDegrees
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
    private val capturedPhotoStore = InMemoryCapturedPhotoStore()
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
        photoStore: CapturedPhotoStore = capturedPhotoStore,
    ) = RecognitionViewModel(
        imageEncoder = encoder,
        recognitionRepository = recognition,
        recognitionSession = session,
        userPreferences = userPreferences,
        dispatchers = TestDispatcherProvider(testDispatcher),
        languageProvider = { deviceLanguage },
        savedState = savedState,
        cameraAvailabilityChecker = { hasCamera },
        capturedPhotoStore = photoStore,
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

    // --- Bellek içi kamera fotoğrafı akışı (issue #234) ---

    @Test
    fun `captured photo flows through in-memory encoder and releases reference on success`() =
        runTest(testDispatcher) {
            recognition.result = AppResult.success(listOf(candidate("ing-1", "domates", 0.92)))
            val rawBytes = byteArrayOf(1, 2, 3, 4)
            val photo = CapturedPhoto(jpegBytes = rawBytes, rotationDegrees = 90)
            val token = capturedPhotoStore.put(photo)
            val viewModel = createViewModel()

            viewModel.onAction(RecognitionAction.CapturedPhotoReady(token))
            advanceUntilIdle()

            assertNull("tutucudaki fotoğraf referansı analiz sonrası bırakılmalı", capturedPhotoStore.consume(token))
            assertTrue("ham bayt tamponu analiz sonrası sıfırlanmalı", rawBytes.all { it == 0.toByte() })
            assertTrue(encoder.lastBytes?.contentEquals(byteArrayOf(1, 2, 3, 4)) == true)
            assertEquals(90, encoder.lastRotationDegrees)
            assertNull("galeri URI yolu çağrılmamalı", encoder.lastUriString)
            assertEquals(listOf("domates"), viewModel.state.value.candidates.map { it.name })
        }

    @Test
    fun `captured photo reference is released on recognition failure and preserves unrelated photos`() =
        runTest(testDispatcher) {
            recognition.result = AppResult.failure(AppError.Network)
            val rawBytes = byteArrayOf(5, 6, 7, 8)
            val unrelatedBytes = byteArrayOf(11, 12, 13)
            val token = capturedPhotoStore.put(CapturedPhoto(jpegBytes = rawBytes))
            val unrelatedToken = capturedPhotoStore.put(CapturedPhoto(jpegBytes = unrelatedBytes))
            val viewModel = createViewModel()

            viewModel.onAction(RecognitionAction.CapturedPhotoReady(token))
            advanceUntilIdle()

            assertEquals(AppError.Network, viewModel.state.value.error)
            assertNull("hata sonrası kendi jetonu boş olmalı", capturedPhotoStore.consume(token))
            assertTrue("hata sonrası ham baytlar sıfırlanmalı", rawBytes.all { it == 0.toByte() })
            val preserved = capturedPhotoStore.consume(unrelatedToken)
            assertNotNull("başka fotoğrafın jetonu silinmemeli", preserved)
            assertTrue(preserved!!.jpegBytes.contentEquals(byteArrayOf(11, 12, 13)))
        }

    @Test
    fun `captured photo arriving while processing is queued and processed after current job finishes`() =
        runTest(testDispatcher) {
            val firstGate = CompletableDeferred<Unit>()
            val secondBytes = byteArrayOf(9, 8, 7, 6)
            val secondToken = capturedPhotoStore.put(CapturedPhoto(jpegBytes = secondBytes, rotationDegrees = 180))
            val customEncoder = object : ImageEncoder {
                var callIndex = 0
                val seenBytes = mutableListOf<ByteArray>()
                override suspend fun encodeForUpload(uriString: String): AppResult<String> {
                    callIndex++
                    firstGate.await()
                    return AppResult.success("Zmlyc3Q=")
                }

                override suspend fun encodeBytesForUpload(
                    jpegBytes: ByteArray,
                    rotationDegrees: Int,
                ): AppResult<String> {
                    seenBytes += jpegBytes.copyOf()
                    return AppResult.success("c2Vjb25k")
                }
            }
            val viewModel = RecognitionViewModel(
                imageEncoder = customEncoder,
                recognitionRepository = recognition,
                recognitionSession = session,
                userPreferences = userPreferences,
                dispatchers = TestDispatcherProvider(testDispatcher),
                languageProvider = { RecipeLanguage.TURKISH },
                savedState = SavedStateHandle(),
                cameraAvailabilityChecker = { true },
                capturedPhotoStore = capturedPhotoStore,
            )

            // İlk galeri analizi sürerken kameradan yeni fotoğraf gelir.
            viewModel.onAction(RecognitionAction.ImagePicked("content://photo/first"))
            advanceUntilIdle()
            assertTrue(viewModel.state.value.isProcessing)

            viewModel.onAction(RecognitionAction.CapturedPhotoReady(secondToken))
            // Yeni fotoğraf sessizce imha edilmemeli; kuyrukta beklemeli.
            assertTrue("kuyruktaki fotoğraf baytları henüz sıfırlanmamalı", secondBytes.any { it != 0.toByte() })

            // İlk analiz bitince kuyruktaki ikinci fotoğraf otomatik işlenmeli.
            recognition.result = AppResult.success(listOf(candidate("ing-2", "biber", 0.91)))
            firstGate.complete(Unit)
            advanceUntilIdle()

            assertFalse(viewModel.state.value.isProcessing)
            assertEquals(2, recognition.callCount)
            assertEquals(1, customEncoder.seenBytes.size)
            assertTrue(customEncoder.seenBytes.single().contentEquals(byteArrayOf(9, 8, 7, 6)))
            assertTrue("işlenen kuyruk fotoğrafı sıfırlanmalı", secondBytes.all { it == 0.toByte() })
            assertEquals(listOf("biber"), viewModel.state.value.candidates.map { it.name })
        }

    @Test
    fun `clearing viewModel while encoder is reading does not wipe buffer before encoder finishes`() =
        runTest(testDispatcher) {
            val encoderStarted = CompletableDeferred<Unit>()
            val allowEncoderFinish = CompletableDeferred<Unit>()
            var bytesZeroedDuringRead = false
            val rawBytes = byteArrayOf(21, 22, 23, 24)
            val token = capturedPhotoStore.put(CapturedPhoto(jpegBytes = rawBytes))
            val blockingEncoder = object : ImageEncoder {
                override suspend fun encodeForUpload(uriString: String): AppResult<String> =
                    AppResult.success("aGVsbG8=")

                override suspend fun encodeBytesForUpload(
                    jpegBytes: ByteArray,
                    rotationDegrees: Int,
                ): AppResult<String> {
                    encoderStarted.complete(Unit)
                    try {
                        allowEncoderFinish.await()
                    } finally {
                        bytesZeroedDuringRead = jpegBytes.all { it == 0.toByte() }
                    }
                    return AppResult.success("aGVsbG8=")
                }
            }
            val store = ViewModelStore()
            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = RecognitionViewModel(
                    imageEncoder = blockingEncoder,
                    recognitionRepository = recognition,
                    recognitionSession = session,
                    userPreferences = userPreferences,
                    dispatchers = TestDispatcherProvider(testDispatcher),
                    languageProvider = { RecipeLanguage.TURKISH },
                    savedState = SavedStateHandle(),
                    cameraAvailabilityChecker = { true },
                    capturedPhotoStore = capturedPhotoStore,
                ) as T
            }
            val viewModel = ViewModelProvider(store, factory)[RecognitionViewModel::class.java]

            viewModel.onAction(RecognitionAction.CapturedPhotoReady(token))
            testDispatcher.scheduler.runCurrent()
            assertTrue(encoderStarted.isCompleted)

            // Kullanıcı geri basar; kodlayıcı henüz okumayı bitirmeden tampon sıfırlanmamalı.
            store.clear()
            testDispatcher.scheduler.runCurrent()

            assertFalse("kodlayıcı okurken tampon sıfırlanmamalı", bytesZeroedDuringRead)
            assertTrue("kodlayıcı bittikten sonra tampon sıfırlanmalı", rawBytes.all { it == 0.toByte() })
            assertEquals("iptal edilen analiz ağa çıkmamalı", 0, recognition.callCount)
        }

    @Test
    fun `surec olumu sonrasinda bos tutucu ile CapturedPhotoReady anlasilir hata gosterir`() =
        runTest(testDispatcher) {
            val savedState = SavedStateHandle()
            val restored = createViewModel(
                savedState = savedState.afterProcessDeath(),
                photoStore = InMemoryCapturedPhotoStore(),
            )

            restored.onAction(RecognitionAction.CapturedPhotoReady("lost-after-process-death"))
            advanceUntilIdle()

            assertFalse(restored.state.value.isProcessing)
            assertEquals(0, recognition.callCount)
            assertEquals(AppError.ImageUnreadable, restored.state.value.error)

            // Kullanıcı hatadan hemen sonra kameraya dönüp yeniden çekebilir.
            restored.onAction(RecognitionAction.TakePhotoClicked)
            assertEquals(RecognitionEffect.NavigateToCamera, restored.effects.first())
        }

    @Test
    fun `surec olumu kamera analizi surerken geri yuklendiginde sonsuz yukleme olmaz`() =
        runTest(testDispatcher) {
            val savedState = SavedStateHandle()
            val viewModel = createViewModel(savedState = savedState)
            val token = capturedPhotoStore.put(CapturedPhoto(jpegBytes = byteArrayOf(1, 2, 3, 4)))

            viewModel.onAction(RecognitionAction.CapturedPhotoReady(token))
            // advanceUntilIdle yok: süreç analiz sürerken ölüyor.
            assertTrue(viewModel.state.value.isProcessing)

            // Yeni süreçte InMemoryCapturedPhotoStore boştur; ekran çökmeden ve
            // sonsuz yüklemeye girmeden yeniden çekim/seçim yapılabilecek hâlde açılır.
            val restored = createViewModel(
                savedState = savedState.afterProcessDeath(),
                photoStore = InMemoryCapturedPhotoStore(),
            )

            assertFalse(restored.state.value.isProcessing)
            assertFalse(restored.state.value.hasResult)
            assertNull(restored.state.value.error)
            restored.onAction(RecognitionAction.TakePhotoClicked)
            assertEquals(RecognitionEffect.NavigateToCamera, restored.effects.first())
        }

    @Test
    fun `clearing viewModel discards only its own queued photo and preserves unrelated photos`() =
        runTest(testDispatcher) {
            val queuedBytes = byteArrayOf(9, 10, 11)
            val unrelatedBytes = byteArrayOf(12, 13, 14)
            val queuedToken = capturedPhotoStore.put(CapturedPhoto(jpegBytes = queuedBytes))
            val unrelatedToken = capturedPhotoStore.put(CapturedPhoto(jpegBytes = unrelatedBytes))
            val store = ViewModelStore()
            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = createViewModel() as T
            }
            val viewModel = ViewModelProvider(store, factory)[RecognitionViewModel::class.java]
            // Aktif iş başlatıp kameradan gelen ikinci fotoğrafı kuyruğa al.
            viewModel.onAction(RecognitionAction.ImagePicked("content://photo/in-flight"))
            viewModel.onAction(RecognitionAction.CapturedPhotoReady(queuedToken))

            store.clear()

            assertNull("ekran iptalinde kuyruktaki fotoğraf temizlenmeli", capturedPhotoStore.consume(queuedToken))
            assertTrue("kuyruktaki fotoğrafın bayt tamponu sıfırlanmalı", queuedBytes.all { it == 0.toByte() })
            val preserved = capturedPhotoStore.consume(unrelatedToken)
            assertNotNull("başka ekrana/çekime ait fotoğraf korunmalı", preserved)
            assertTrue(preserved!!.jpegBytes.contentEquals(byteArrayOf(12, 13, 14)))
        }

    @Test
    fun `clearing viewModel before IO coroutine starts still wipes and discards captured photo`() =
        runTest(testDispatcher) {
            val rawBytes = byteArrayOf(31, 32, 33, 34)
            val token = capturedPhotoStore.put(CapturedPhoto(jpegBytes = rawBytes))
            val store = ViewModelStore()
            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = createViewModel() as T
            }
            val viewModel = ViewModelProvider(store, factory)[RecognitionViewModel::class.java]

            viewModel.onAction(RecognitionAction.CapturedPhotoReady(token))
            assertTrue(viewModel.state.value.isProcessing)

            // runCurrent() / advanceUntilIdle() yok: IO coroutine henüz gövdeye
            // girmeden ekran kapatılıyor; fotoğraf yine de sıfırlanmalı.
            store.clear()
            advanceUntilIdle()

            assertNull("coroutine başlamadan iptalde tutucu boş olmalı", capturedPhotoStore.consume(token))
            assertTrue("coroutine başlamadan iptalde ham baytlar sıfırlanmalı", rawBytes.all { it == 0.toByte() })
            assertEquals(0, recognition.callCount)
        }

    @Test
    fun `clearing viewModel discards unconsumed route photo token remaining in SavedStateHandle`() =
        runTest(testDispatcher) {
            val rawBytes = byteArrayOf(41, 42, 43, 44)
            val token = capturedPhotoStore.put(CapturedPhoto(jpegBytes = rawBytes))
            val savedState = SavedStateHandle()
            val store = ViewModelStore()
            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    createViewModel(savedState = savedState) as T
            }
            ViewModelProvider(store, factory)[RecognitionViewModel::class.java]

            // Kamera ekranı jetonu rota SavedStateHandle'ına yazdı ama
            // LaunchedEffect çalışmadan RecognitionRoute yığından düşüyor.
            savedState[KEY_CAMERA_PHOTO_TOKEN] = token
            store.clear()

            assertNull(savedState.get<String>(KEY_CAMERA_PHOTO_TOKEN))
            assertNull("tüketilmemiş rota jetonu onCleared'da bırakılmalı", capturedPhotoStore.consume(token))
            assertTrue("tüketilmemiş rota fotoğrafının baytları sıfırlanmalı", rawBytes.all { it == 0.toByte() })
        }

    @Test
    fun `second CapturedPhotoReady arriving during consume queues instead of running in parallel`() =
        runTest(testDispatcher) {
            val firstBytes = byteArrayOf(51, 52, 53)
            val secondBytes = byteArrayOf(61, 62, 63)
            val firstToken = capturedPhotoStore.put(CapturedPhoto(jpegBytes = firstBytes))
            val secondToken = capturedPhotoStore.put(CapturedPhoto(jpegBytes = secondBytes))
            val activeEncodes = AtomicInteger(0)
            var maxConcurrentEncodes = 0
            val firstGate = CompletableDeferred<Unit>()
            var encodeCallIndex = 0
            val serialEncoder = object : ImageEncoder {
                override suspend fun encodeForUpload(uriString: String): AppResult<String> =
                    AppResult.success("aGVsbG8=")

                override suspend fun encodeBytesForUpload(
                    jpegBytes: ByteArray,
                    rotationDegrees: Int,
                ): AppResult<String> {
                    val current = activeEncodes.incrementAndGet()
                    if (current > maxConcurrentEncodes) maxConcurrentEncodes = current
                    try {
                        if (encodeCallIndex++ == 0) firstGate.await()
                        return AppResult.success("aGVsbG8=")
                    } finally {
                        activeEncodes.decrementAndGet()
                    }
                }
            }
            lateinit var viewModel: RecognitionViewModel
            var isProcessingDuringFirstConsume = false
            val reentrantStore = object : CapturedPhotoStore {
                override fun put(photo: CapturedPhoto): String = capturedPhotoStore.put(photo)
                override fun discard(token: String) = capturedPhotoStore.discard(token)
                override fun consume(token: String): CapturedPhoto? {
                    if (token == firstToken) {
                        isProcessingDuringFirstConsume = viewModel.state.value.isProcessing
                        // Kilit boşluğu olsaydı ikinci eylem paralel coroutine başlatırdı.
                        viewModel.onAction(RecognitionAction.CapturedPhotoReady(secondToken))
                    }
                    return capturedPhotoStore.consume(token)
                }
            }
            viewModel = RecognitionViewModel(
                imageEncoder = serialEncoder,
                recognitionRepository = recognition,
                recognitionSession = session,
                userPreferences = userPreferences,
                dispatchers = TestDispatcherProvider(testDispatcher),
                languageProvider = { RecipeLanguage.TURKISH },
                savedState = SavedStateHandle(),
                cameraAvailabilityChecker = { true },
                capturedPhotoStore = reentrantStore,
            )

            viewModel.onAction(RecognitionAction.CapturedPhotoReady(firstToken))
            testDispatcher.scheduler.runCurrent()
            assertTrue("consume anında isProcessing zaten true olmalı", isProcessingDuringFirstConsume)
            assertEquals("paralel kodlama başlamamalı", 1, maxConcurrentEncodes)

            firstGate.complete(Unit)
            advanceUntilIdle()

            assertEquals("iki fotoğraf sırayla işlenmeli", 1, maxConcurrentEncodes)
            assertEquals(2, recognition.callCount)
            assertFalse(viewModel.state.value.isProcessing)
            assertTrue(firstBytes.all { it == 0.toByte() })
            assertTrue(secondBytes.all { it == 0.toByte() })
        }
}
