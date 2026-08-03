package com.fridgewizard.app.presentation.camera

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * CameraX uygulama içi fotoğraf çekim ekranının MVI sözleşmesi (issue #4).
 */
data class CameraUiState(
    val isCameraAvailable: Boolean = true,
    val permissionState: CameraPermissionState = CameraPermissionState.NOT_REQUESTED,
    val isCapturing: Boolean = false,
    val error: AppError? = null,
) : UiState

sealed interface CameraAction : UiAction {
    /** İzin sonucu alındığında çağrılır. */
    data class PermissionResult(
        val isGranted: Boolean,
        val shouldShowRationale: Boolean,
    ) : CameraAction

    /** Rationale bottom sheet'inde "Kameraya izin ver" seçildiğinde. */
    data object RequestPermission : CameraAction

    /** Rationale bottom sheet'inde "Şimdi değil" seçildiğinde. */
    data object DismissRationale : CameraAction

    /** Fotoğraf çekimi tetiklendiğinde. */
    data object CapturePhoto : CameraAction

    /** Fotoğraf başarıyla geçici dosyaya kaydedildiğinde. */
    data class PhotoCaptured(val uriString: String) : CameraAction

    /** Fotoğraf çekim hatası meydana geldiğinde. */
    data class CaptureFailed(val error: AppError) : CameraAction

    /**
     * Kamera önizlemesi yaşam döngüsüne bağlanamadığında (CameraX
     * `bindToLifecycle` hatası) çağrılır. Sessizce yutulmak yerine
     * kullanıcıya görünür bir duruma çevrilir.
     */
    data class PreviewFailed(val error: AppError) : CameraAction

    /** Hata kullanıcıya (snackbar ile) gösterildikten sonra durumdan temizlenir. */
    data object ErrorShown : CameraAction
}

sealed interface CameraEffect : UiEffect {
    /** Çekilen fotoğrafın URI'si ile tanıma ekranına geri dönülür. */
    data class PhotoReady(val uriString: String) : CameraEffect

    /** Uygulama ayarlarına yönlendirme. */
    data object OpenAppSettings : CameraEffect
}
