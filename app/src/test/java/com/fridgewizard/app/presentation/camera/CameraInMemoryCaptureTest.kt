package com.fridgewizard.app.presentation.camera

import android.content.Context
import android.graphics.Bitmap
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.core.model.IngredientSource
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.data.image.AndroidImageEncoder
import com.fridgewizard.app.data.session.InMemoryCapturedPhotoStore
import com.fridgewizard.app.data.session.InMemoryRecognitionSessionRepository
import com.fridgewizard.app.domain.model.CapturedPhoto
import com.fridgewizard.app.domain.repository.IngredientRecognitionRepository
import com.fridgewizard.app.presentation.recognition.RecognitionAction
import com.fridgewizard.app.presentation.recognition.RecognitionViewModel
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.afterProcessDeath
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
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
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Kamera çekim → bellek içi kodlama → tanıma akışının `cacheDir`'e hiçbir
 * `capture_*` dosyası bırakmadığını ve başarı, hata ile kullanıcı iptali
 * sonrasında bellek içi referansı serbest bıraktığını doğrular (issue #234).
 *
 * `@GraphicsMode(NATIVE)` şarttır: varsayılan LEGACY modda `ShadowLegacyBitmapFactory`
 * (`allowInvalidImageData = true`) bozuk bayt dizileri için bile sentetik 100×100
 * bitmap üretir; NATIVE mod gerçek Android Skia/libjpeg çözme yolunu çalıştırarak
 * bozuk görsellerde `ImageUnreadable` dönüşünü gerçekçi biçimde doğrular.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CameraInMemoryCaptureTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private class ControllableRecognitionRepository(
        var result: AppResult<List<Ingredient>> = AppResult.success(emptyList()),
        var gate: CompletableDeferred<Unit>? = null,
    ) : IngredientRecognitionRepository {
        var callCount = 0
        var lastBase64: String? = null

        override suspend fun recognize(
            imageBase64: String,
            language: RecipeLanguage,
        ): AppResult<List<Ingredient>> {
            callCount++
            lastBase64 = imageBase64
            gate?.await()
            return result
        }
    }

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var imageEncoder: AndroidImageEncoder
    private lateinit var capturedPhotoStore: InMemoryCapturedPhotoStore
    private lateinit var recognitionSession: InMemoryRecognitionSessionRepository
    private lateinit var userPreferences: FakeUserPreferencesRepository
    private lateinit var recognitionRepository: ControllableRecognitionRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        context.cacheDir.listFiles().orEmpty().forEach { it.deleteRecursively() }
        imageEncoder = AndroidImageEncoder(context)
        capturedPhotoStore = InMemoryCapturedPhotoStore()
        recognitionSession = InMemoryRecognitionSessionRepository()
        userPreferences = FakeUserPreferencesRepository()
        recognitionRepository = ControllableRecognitionRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleJpegBytes(): ByteArray {
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val out = ByteArrayOutputStream()
        assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out))
        bitmap.recycle()
        return out.toByteArray()
    }

    private fun captureFilesInCache(): List<File> =
        context.cacheDir.listFiles().orEmpty().filter { it.name.startsWith("capture_") }

    private fun createCameraViewModel() = CameraViewModel(
        dispatchers = TestDispatcherProvider(testDispatcher),
        cameraAvailabilityChecker = { true },
        capturedPhotoStore = capturedPhotoStore,
    )

    private fun createRecognitionViewModel(
        savedState: SavedStateHandle = SavedStateHandle(),
        photoStore: InMemoryCapturedPhotoStore = capturedPhotoStore,
    ) = RecognitionViewModel(
        imageEncoder = imageEncoder,
        recognitionRepository = recognitionRepository,
        recognitionSession = recognitionSession,
        userPreferences = userPreferences,
        dispatchers = TestDispatcherProvider(testDispatcher),
        languageProvider = { RecipeLanguage.TURKISH },
        savedState = savedState,
        cameraAvailabilityChecker = { true },
        capturedPhotoStore = photoStore,
    )

    private fun createCameraViewModelInStore(store: ViewModelStore): CameraViewModel {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                createCameraViewModel() as T
        }
        return ViewModelProvider(store, factory)[CameraViewModel::class.java]
    }

    private fun createRecognitionViewModelInStore(store: ViewModelStore): RecognitionViewModel {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                createRecognitionViewModel() as T
        }
        return ViewModelProvider(store, factory)[RecognitionViewModel::class.java]
    }

    @Test
    fun `basarili analiz sonrasinda cacheDir bos kalir ve bellek referansi birakilir`() =
        runTest(testDispatcher) {
            recognitionRepository.result = AppResult.success(
                listOf(
                    Ingredient(
                        id = "ing-1",
                        name = "Domates",
                        source = IngredientSource.IMAGE,
                        confidence = 0.93,
                    ),
                ),
            )
            val jpegBytes = sampleJpegBytes()
            val cameraViewModel = createCameraViewModel()
            val recognitionViewModel = createRecognitionViewModel()

            cameraViewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(jpegBytes, rotationDegrees = 0)))
            advanceUntilIdle()
            val token = (cameraViewModel.effects.first() as CameraEffect.PhotoReady).photoToken
            recognitionViewModel.onAction(RecognitionAction.CapturedPhotoReady(token))
            advanceUntilIdle()

            assertEquals(listOf("Domates"), recognitionViewModel.state.value.candidates.map { it.name })
            assertNotNull("kodlanmış base64 servise iletilmeli", recognitionRepository.lastBase64)
            assertTrue("cacheDir'de capture_* dosyası bırakılmamalı", captureFilesInCache().isEmpty())
            assertNull("başarılı analiz sonrası tutucu boş olmalı", capturedPhotoStore.consume(token))
            assertTrue("başarılı analiz sonrası ham JPEG baytları sıfırlanmalı", jpegBytes.all { it == 0.toByte() })
        }

    @Test
    fun `basarisiz analiz sonrasinda cacheDir bos kalir ve bellek referansi birakilir`() =
        runTest(testDispatcher) {
            recognitionRepository.result = AppResult.failure(AppError.Network)
            val jpegBytes = sampleJpegBytes()
            val cameraViewModel = createCameraViewModel()
            val recognitionViewModel = createRecognitionViewModel()

            cameraViewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(jpegBytes, rotationDegrees = 90)))
            advanceUntilIdle()
            val token = (cameraViewModel.effects.first() as CameraEffect.PhotoReady).photoToken
            recognitionViewModel.onAction(RecognitionAction.CapturedPhotoReady(token))
            advanceUntilIdle()

            assertEquals(AppError.Network, recognitionViewModel.state.value.error)
            assertFalse(recognitionViewModel.state.value.isProcessing)
            assertTrue("cacheDir'de capture_* dosyası bırakılmamalı", captureFilesInCache().isEmpty())
            assertNull("başarısız analiz sonrası tutucu boş olmalı", capturedPhotoStore.consume(token))
            assertTrue("başarısız analiz sonrası ham JPEG baytları sıfırlanmalı", jpegBytes.all { it == 0.toByte() })
        }

    @Test
    fun `bozuk gorsel baytlari diske yazilmaz ve referans birakilir`() = runTest(testDispatcher) {
        val corruptBytes = byteArrayOf(0x00, 0x01, 0x02, 0x03)
        val cameraViewModel = createCameraViewModel()
        val recognitionViewModel = createRecognitionViewModel()

        cameraViewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(corruptBytes)))
        advanceUntilIdle()
        val token = (cameraViewModel.effects.first() as CameraEffect.PhotoReady).photoToken
        recognitionViewModel.onAction(RecognitionAction.CapturedPhotoReady(token))
        advanceUntilIdle()

        assertEquals(AppError.ImageUnreadable, recognitionViewModel.state.value.error)
        assertEquals(0, recognitionRepository.callCount)
        assertTrue("cacheDir'de capture_* dosyası bırakılmamalı", captureFilesInCache().isEmpty())
        assertNull("kodlama hatasında tutucu boş olmalı", capturedPhotoStore.consume(token))
        assertTrue("kodlama hatasında ham baytlar sıfırlanmalı", corruptBytes.all { it == 0.toByte() })
    }

    @Test
    fun `kullanici analiz surerken iptal ettiginde cacheDir bos kalir ve referans birakilir`() =
        runTest(testDispatcher) {
            val gate = CompletableDeferred<Unit>()
            recognitionRepository.gate = gate
            val jpegBytes = sampleJpegBytes()
            val cameraViewModel = createCameraViewModel()
            val viewModelStore = ViewModelStore()
            val recognitionViewModel = createRecognitionViewModelInStore(viewModelStore)

            cameraViewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(jpegBytes)))
            advanceUntilIdle()
            val token = (cameraViewModel.effects.first() as CameraEffect.PhotoReady).photoToken
            recognitionViewModel.onAction(RecognitionAction.CapturedPhotoReady(token))
            testScheduler.runCurrent()
            assertTrue(recognitionViewModel.state.value.isProcessing)

            // Kullanıcı geri basıp ekranı kapattığında ViewModelStore temizlenir.
            viewModelStore.clear()
            advanceUntilIdle()

            assertTrue("iptal sonrası cacheDir'de capture_* olmamalı", captureFilesInCache().isEmpty())
            assertNull("iptal sonrası tutucu boş olmalı", capturedPhotoStore.consume(token))
            assertTrue("iptal sonrası ham baytlar sıfırlanmalı", jpegBytes.all { it == 0.toByte() })
        }

    @Test
    fun `kullanici cekim sonrasi analiz baslamadan iptal ettiginde cacheDir bos ve tutucu temiz`() =
        runTest(testDispatcher) {
            val jpegBytes = sampleJpegBytes()
            val viewModelStore = ViewModelStore()
            val cameraViewModel = createCameraViewModelInStore(viewModelStore)
            createRecognitionViewModelInStore(viewModelStore)

            cameraViewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(jpegBytes)))
            advanceUntilIdle()
            val token = (cameraViewModel.effects.first() as CameraEffect.PhotoReady).photoToken
            // Analiz tetiklenmeden kullanıcı çıkış yapıyor: kamera ve tanıma
            // ViewModel'leri aynı store'da; temizlik ikisini de kapsıyor.
            viewModelStore.clear()

            assertTrue("cacheDir'de capture_* dosyası olmamalı", captureFilesInCache().isEmpty())
            assertNull("çıkış sonrası tutucu boş olmalı", capturedPhotoStore.consume(token))
            assertTrue("çıkış sonrası ham baytlar sıfırlanmalı", jpegBytes.all { it == 0.toByte() })
        }

    @Test
    fun `extractCapturedPhoto ImageProxy duzlemini bellekte okur kapatir ve diske yazmaz`() {
        val jpegBytes = sampleJpegBytes()
        val closed = AtomicBoolean(false)
        val proxy = fakeImageProxy(jpegBytes = jpegBytes, rotationDegrees = 270, closed = closed)

        val photo = extractCapturedPhoto(proxy)

        assertNotNull(photo)
        assertTrue("ImageProxy mutlaka kapatılmalı", closed.get())
        assertTrue(photo!!.jpegBytes.contentEquals(jpegBytes))
        assertEquals(270, photo.rotationDegrees)
        assertTrue("ImageProxy okuma cacheDir'e dosya yazmamalı", captureFilesInCache().isEmpty())
    }

    @Test
    fun `encodeBytesForUpload bos dizide ImageUnreadable doner ve diske yazmaz`() = runTest {
        val result = imageEncoder.encodeBytesForUpload(ByteArray(0), rotationDegrees = 0)

        assertTrue(result is AppResult.Failure)
        assertEquals(AppError.ImageUnreadable, (result as AppResult.Failure).error)
        assertTrue(captureFilesInCache().isEmpty())
    }

    @Test
    fun `surec olumu sonrasinda bos bellek tutucusu ile geri yukleme anlasilir hata verir`() =
        runTest(testDispatcher) {
            val savedState = SavedStateHandle()
            val cameraViewModel = createCameraViewModel()
            cameraViewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(sampleJpegBytes())))

            // Süreç ölümü: yeni süreçte InMemoryCapturedPhotoStore boştur,
            // ancak SavedStateHandle'daki kamera hazır sinyali geri yüklenip
            // CapturedPhotoReady eylemini tetikler.
            val restoredStore = InMemoryCapturedPhotoStore()
            val restoredRecognition = createRecognitionViewModel(
                savedState = savedState.afterProcessDeath(),
                photoStore = restoredStore,
            )

            // Yeni sürecin boş tutucusunda bu jetonun karşılığı yok.
            restoredRecognition.onAction(RecognitionAction.CapturedPhotoReady("lost-after-process-death"))
            advanceUntilIdle()

            assertFalse(restoredRecognition.state.value.isProcessing)
            assertEquals(AppError.ImageUnreadable, restoredRecognition.state.value.error)
            assertEquals(0, recognitionRepository.callCount)
            assertTrue("süreç ölümü kurtarmasında cacheDir boş kalmalı", captureFilesInCache().isEmpty())
        }

    private fun fakeImageProxy(
        jpegBytes: ByteArray,
        rotationDegrees: Int,
        closed: AtomicBoolean,
    ): ImageProxy {
        val classLoader = ImageProxy::class.java.classLoader
        val planeProxy = Proxy.newProxyInstance(
            classLoader,
            arrayOf(ImageProxy.PlaneProxy::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "getBuffer" -> ByteBuffer.wrap(jpegBytes)
                "getRowStride", "getPixelStride" -> 0
                else -> null
            }
        } as ImageProxy.PlaneProxy

        val imageInfo = Proxy.newProxyInstance(
            classLoader,
            arrayOf(ImageInfo::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "getRotationDegrees" -> rotationDegrees
                "getTimestamp" -> 0L
                else -> null
            }
        } as ImageInfo

        return Proxy.newProxyInstance(
            classLoader,
            arrayOf(ImageProxy::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "close" -> {
                    closed.set(true)
                    null
                }
                "getPlanes" -> arrayOf(planeProxy)
                "getImageInfo" -> imageInfo
                "getWidth", "getHeight", "getFormat" -> 0
                else -> null
            }
        } as ImageProxy
    }
}
