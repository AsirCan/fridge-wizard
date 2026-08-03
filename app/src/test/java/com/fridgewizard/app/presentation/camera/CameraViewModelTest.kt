package com.fridgewizard.app.presentation.camera

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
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

    private fun createViewModel(hasCamera: Boolean = true): CameraViewModel = CameraViewModel(
        dispatchers = TestDispatcherProvider(testDispatcher),
        cameraAvailabilityChecker = { hasCamera },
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
    fun `photo captured sends PhotoReady effect and resets isCapturing`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        viewModel.onAction(CameraAction.CapturePhoto)

        viewModel.onAction(CameraAction.PhotoCaptured("file:///cache/photo.jpg"))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isCapturing)
        assertEquals(CameraEffect.PhotoReady("file:///cache/photo.jpg"), viewModel.effects.first())
    }

    @Test
    fun `capture failed updates error and resets isCapturing`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        viewModel.onAction(CameraAction.CapturePhoto)

        viewModel.onAction(CameraAction.CaptureFailed(AppError.ImageUnreadable))

        assertFalse(viewModel.state.value.isCapturing)
        assertEquals(AppError.ImageUnreadable, viewModel.state.value.error)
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
}
