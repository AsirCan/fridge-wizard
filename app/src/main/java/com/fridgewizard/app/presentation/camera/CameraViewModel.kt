package com.fridgewizard.app.presentation.camera

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * CameraX çekim ve izin yönetimi ViewModel'ı (issue #4).
 * Cihazın kamera donanımını kontrol eder, izin durumunu yönetir ve
 * çekim sonrası URI'yi tanıma ekranına iletir.
 */
@HiltViewModel
class CameraViewModel @Inject constructor(
    private val dispatchers: DispatcherProvider,
    cameraAvailabilityChecker: CameraAvailabilityChecker,
) : MviViewModel<CameraUiState, CameraAction, CameraEffect>(
    CameraUiState(
        isCameraAvailable = cameraAvailabilityChecker.isAvailable(),
    ),
) {

    override fun onAction(action: CameraAction) {
        when (action) {
            is CameraAction.PermissionResult -> handlePermissionResult(action.isGranted, action.shouldShowRationale)
            CameraAction.RequestPermission -> setState { copy(permissionState = CameraPermissionState.NOT_REQUESTED) }
            CameraAction.DismissRationale -> setState { copy(permissionState = CameraPermissionState.SHOW_RATIONALE) }
            CameraAction.CapturePhoto -> startCapture()
            is CameraAction.PhotoCaptured -> onPhotoCaptured(action.uriString)
            is CameraAction.CaptureFailed -> onCaptureFailed(action.error)
            is CameraAction.PreviewFailed -> onPreviewFailed(action.error)
            CameraAction.ErrorShown -> setState { copy(error = null) }
        }
    }

    private fun handlePermissionResult(isGranted: Boolean, shouldShowRationale: Boolean) {
        setState {
            if (isGranted) {
                copy(permissionState = CameraPermissionState.GRANTED, error = null)
            } else if (shouldShowRationale) {
                copy(permissionState = CameraPermissionState.SHOW_RATIONALE)
            } else {
                copy(permissionState = CameraPermissionState.PERMANENTLY_DENIED)
            }
        }
    }

    private fun startCapture() {
        if (state.value.isCapturing || !state.value.isCameraAvailable) return
        setState { copy(isCapturing = true, error = null) }
    }

    private fun onPhotoCaptured(uriString: String) {
        setState { copy(isCapturing = false) }
        sendEffect(CameraEffect.PhotoReady(uriString))
    }

    private fun onCaptureFailed(error: AppError) {
        setState { copy(isCapturing = false, error = error) }
    }

    /**
     * Önizleme bağlama hatası kamerayı kullanılamaz duruma düşürür: boş bir
     * önizleme ve tepkisiz bir çekim butonu yerine kullanıcıya açık bir
     * "kamera kullanılamıyor" ekranı gösterilir.
     */
    private fun onPreviewFailed(error: AppError) {
        setState { copy(isCameraAvailable = false, isCapturing = false, error = error) }
    }
}
