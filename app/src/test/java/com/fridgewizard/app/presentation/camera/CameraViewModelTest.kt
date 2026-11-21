package com.fridgewizard.app.presentation.camera

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.data.session.InMemoryCapturedPhotoStore
import com.fridgewizard.app.domain.model.CapturedPhoto
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

class CameraViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val capturedPhotoStore = InMemoryCapturedPhotoStore()

    private fun createViewModel(hasCamera: Boolean = true): CameraViewModel = CameraViewModel(
        dispatchers = TestDispatcherProvider(testDispatcher),
        cameraAvailabilityChecker = { hasCamera },
        capturedPhotoStore = capturedPhotoStore,
    )

    @Test
    fun `initial state reflects camera availability`() {
        val viewModelAvailable = createViewModel(hasCamera = true)
        assertTrue(viewModelAvailable.state.value.isCameraAvailable)

        val viewModelUnavailable = createViewModel(hasCamera = false)
        assertFalse(viewModelUnavailable.state.value.isCameraAvailable)
    }

    @Test
    fun `permission granted updates permission state to GRANTED`() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        viewModel.onAction(CameraAction.PermissionResult(isGranted = true, shouldShowRationale = false))

        assertEquals(CameraPermissionState.GRANTED, viewModel.state.value.permissionState)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `permission denied with rationale updates state to SHOW_RATIONALE`() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        viewModel.onAction(CameraAction.PermissionResult(isGranted = false, shouldShowRationale = true))

        assertEquals(CameraPermissionState.SHOW_RATIONALE, viewModel.state.value.permissionState)
    }

    @Test
    fun `permission denied permanently updates state to PERMANENTLY_DENIED`() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        viewModel.onAction(CameraAction.PermissionResult(isGranted = false, shouldShowRationale = false))

        assertEquals(CameraPermissionState.PERMANENTLY_DENIED, viewModel.state.value.permissionState)
    }

    @Test
    fun `capture photo sets isCapturing to true`() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        viewModel.onAction(CameraAction.CapturePhoto)

        assertTrue(viewModel.state.value.isCapturing)
    }

    @Test
    fun `tryBeginCapture allows only one in-flight capture at a time`() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        assertTrue("ilk çekim kilidi alabilmeli", viewModel.tryBeginCapture())
        assertFalse("ikinci hızlı dokunuş engellenmeli", viewModel.tryBeginCapture())
        assertTrue(viewModel.state.value.isCapturing)

        // Döndürme/iptal sonrası kilit tekrar açılmalı.
        viewModel.onAction(CameraAction.CaptureCancelled)
        assertFalse(viewModel.state.value.isCapturing)
        assertNull(viewModel.state.value.error)
        assertTrue("iptal sonrası yeniden çekilebilmeli", viewModel.tryBeginCapture())
    }

    @Test
    fun `photo captured stores bytes with token sends PhotoReady once and resets isCapturing`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val expectedBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
            assertTrue(viewModel.tryBeginCapture())

            viewModel.onAction(
                CameraAction.PhotoCaptured(
                    CapturedPhoto(jpegBytes = expectedBytes, rotationDegrees = 90),
                ),
            )
            advanceUntilIdle()

            assertFalse(viewModel.state.value.isCapturing)
            val effect = viewModel.effects.first() as CameraEffect.PhotoReady
            assertTrue("jeton boş olmamalı", effect.photoToken.isNotEmpty())
            val stored = capturedPhotoStore.consume(effect.photoToken)
            assertTrue(stored != null && stored.jpegBytes.contentEquals(expectedBytes))
            assertEquals(90, stored?.rotationDegrees)
            assertNull(capturedPhotoStore.consume(effect.photoToken))
        }

    @Test
    fun `duplicate PhotoCaptured emits PhotoReady only once and wipes extra photo`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val effects = mutableListOf<CameraEffect>()
            val collector = launch { viewModel.effects.collect { effects += it } }
            val firstBytes = byteArrayOf(1, 2, 3)
            val extraBytes = byteArrayOf(4, 5, 6)

            assertTrue(viewModel.tryBeginCapture())
            viewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(firstBytes)))
            viewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(extraBytes)))
            advanceUntilIdle()

            assertEquals("PhotoReady tek sefer yayınlanmalı", 1, effects.size)
            assertFalse("fotoğraf teslim edildikten sonra yeni çekim başlamamalı", viewModel.tryBeginCapture())
            assertTrue("fazla fotoğrafın tamponu sıfırlanmalı", extraBytes.all { it == 0.toByte() })
            collector.cancel()
        }

    @Test
    fun `capture failed updates error resets isCapturing and preserves unrelated photo in store`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val otherBytes = byteArrayOf(1, 2, 3)
            val otherToken = capturedPhotoStore.put(CapturedPhoto(otherBytes))
            assertTrue(viewModel.tryBeginCapture())

            viewModel.onAction(CameraAction.CaptureFailed(AppError.ImageUnreadable))

            assertFalse(viewModel.state.value.isCapturing)
            assertEquals(AppError.ImageUnreadable, viewModel.state.value.error)
            val preserved = capturedPhotoStore.consume(otherToken)
            assertNotNull("başarısız çekim başka akışın fotoğrafını silmemeli", preserved)
            assertTrue(preserved!!.jpegBytes.contentEquals(byteArrayOf(1, 2, 3)))
        }

    @Test
    fun `clearing viewModel discards unhanded photo but preserves handed-off and unrelated photos`() =
        runTest(testDispatcher) {
            val unrelatedBytes = byteArrayOf(7, 8, 9)
            val unrelatedToken = capturedPhotoStore.put(CapturedPhoto(unrelatedBytes))

            // 1. El sıkışması yapılmadan kapanan ekran kendi fotoğrafını temizlemeli.
            val unhandedBytes = byteArrayOf(1, 2, 3)
            val store1 = ViewModelStore()
            val vm1 = ViewModelProvider(
                store1,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T = createViewModel() as T
                },
            )[CameraViewModel::class.java]
            assertTrue(vm1.tryBeginCapture())
            vm1.onAction(CameraAction.PhotoCaptured(CapturedPhoto(unhandedBytes)))
            advanceUntilIdle()
            val unhandedEffect = vm1.effects.first() as CameraEffect.PhotoReady
            assertTrue(vm1.isActive())

            store1.clear()

            assertFalse(vm1.isActive())
            assertNull("el sıkışılmamış fotoğraf onCleared'da silinmeli", capturedPhotoStore.consume(unhandedEffect.photoToken))
            assertTrue("el sıkışılmamış fotoğraf tamponu sıfırlanmalı", unhandedBytes.all { it == 0.toByte() })

            // 2. El sıkışması tamamlanan fotoğraf onCleared'da korunmalı.
            val handedBytes = byteArrayOf(4, 5, 6)
            val store2 = ViewModelStore()
            val vm2 = ViewModelProvider(
                store2,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T = createViewModel() as T
                },
            )[CameraViewModel::class.java]
            assertTrue(vm2.tryBeginCapture())
            vm2.onAction(CameraAction.PhotoCaptured(CapturedPhoto(handedBytes)))
            advanceUntilIdle()
            val handedEffect = vm2.effects.first() as CameraEffect.PhotoReady
            vm2.onAction(CameraAction.PhotoHandedOff(handedEffect.photoToken))

            store2.clear()

            val consumedHanded = capturedPhotoStore.consume(handedEffect.photoToken)
            assertNotNull("el sıkışılmış fotoğraf onCleared sonrası tanıma ekranına kalmalı", consumedHanded)
            assertTrue(consumedHanded!!.jpegBytes.contentEquals(byteArrayOf(4, 5, 6)))

            // 3. İlgisiz fotoğraf hiç etkilenmemiş olmalı.
            val consumedUnrelated = capturedPhotoStore.consume(unrelatedToken)
            assertNotNull("ilgisiz fotoğraf korunmalı", consumedUnrelated)
            assertTrue(consumedUnrelated!!.jpegBytes.contentEquals(byteArrayOf(7, 8, 9)))
        }

    @Test
    fun `preview failed marks camera unavailable and stops capturing`() = runTest(testDispatcher) {
        val viewModel = createViewModel(hasCamera = true)
        viewModel.onAction(CameraAction.CapturePhoto)

        viewModel.onAction(CameraAction.PreviewFailed(AppError.CameraUnavailable))

        assertFalse(viewModel.state.value.isCameraAvailable)
        assertFalse(viewModel.state.value.isCapturing)
        assertEquals(AppError.CameraUnavailable, viewModel.state.value.error)
    }

    @Test
    fun `error shown clears error state`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        viewModel.onAction(CameraAction.CaptureFailed(AppError.ImageUnreadable))
        assertEquals(AppError.ImageUnreadable, viewModel.state.value.error)

        viewModel.onAction(CameraAction.ErrorShown)

        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `photo handoff failure discards photo and unlocks shutter until confirmed handoff`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val failedBytes = byteArrayOf(1, 2, 3)
            assertTrue(viewModel.tryBeginCapture())

            viewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(failedBytes)))
            advanceUntilIdle()
            val firstToken = (viewModel.effects.first() as CameraEffect.PhotoReady).photoToken
            assertFalse("el sıkışma beklerken yeni çekim başlamamalı", viewModel.tryBeginCapture())

            viewModel.onAction(CameraAction.PhotoHandoffFailed(firstToken))

            assertNull("teslim başarısızsa tutucu temizlenmeli", capturedPhotoStore.consume(firstToken))
            assertTrue("teslim başarısızsa ham baytlar sıfırlanmalı", failedBytes.all { it == 0.toByte() })
            assertTrue("teslim başarısızsa deklanşör yeniden açılmalı", viewModel.tryBeginCapture())

            val confirmedBytes = byteArrayOf(4, 5, 6)
            viewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(confirmedBytes)))
            advanceUntilIdle()
            val secondToken = (viewModel.effects.first() as CameraEffect.PhotoReady).photoToken
            viewModel.onAction(CameraAction.PhotoHandedOff(secondToken))

            assertFalse("el sıkışma onaylandıktan sonra yeni çekim başlamamalı", viewModel.tryBeginCapture())
            val stored = capturedPhotoStore.consume(secondToken)
            assertNotNull(stored)
            assertTrue(stored!!.jpegBytes.contentEquals(byteArrayOf(4, 5, 6)))
        }
}
