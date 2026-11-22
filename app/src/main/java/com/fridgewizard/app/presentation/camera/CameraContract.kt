package com.fridgewizard.app.presentation.camera

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.domain.model.CapturedPhoto
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * CameraX uygulama içi fotoğraf çekim ekranının MVI sözleşmesi (issue #4, #234).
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

    /** Fotoğraf diske yazılmadan bellekte yakalandığında (issue #234). */
    data class PhotoCaptured(val photo: CapturedPhoto) : CameraAction

    /**
     * Çekim jetonu tanıma ekranına başarıyla aktarıldığında çağrılır (issue #234).
     * Böylece kamera ekranı kapanırken [CameraViewModel.onCleared] teslim edilmiş
     * fotoğrafı silmez.
     */
    data class PhotoHandedOff(val photoToken: String) : CameraAction

    /**
     * Çekim jetonu tanıma ekranına teslim edilemediğinde çağrılır (issue #234).
     * Yetim kalan fotoğraf bellekten temizlenir ve deklanşör yeniden açılır.
     */
    data class PhotoHandoffFailed(val photoToken: String) : CameraAction

    /**
     * Döndürme veya yaşam döngüsü değişikliği nedeniyle devam eden çekim kamera
     * kapatılarak iptal edildiğinde hata göstermeden deklanşörü yeniden açar.
     */
    data object CaptureCancelled : CameraAction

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
    /** Çekilen fotoğraf [photoToken] ile bellek içi tutucuya kondu; tanıma ekranına geri dönülür. */
    data class PhotoReady(val photoToken: String) : CameraEffect

    /** Uygulama ayarlarına yönlendirme. */
    data object OpenAppSettings : CameraEffect
}
