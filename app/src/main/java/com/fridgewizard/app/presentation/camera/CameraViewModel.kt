package com.fridgewizard.app.presentation.camera

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.domain.model.CapturedPhoto
import com.fridgewizard.app.domain.repository.CapturedPhotoStore
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import kotlinx.coroutines.asExecutor

/**
 * CameraX çekim ve izin yönetimi ViewModel'ı (issue #4, #234).
 * Cihazın kamera donanımını kontrol eder, izin durumunu yönetir ve
 * çekilen fotoğrafı diske yazmadan bellek içi [CapturedPhotoStore] üzerinden
 * tanıma ekranına aktarır.
 *
 * Çekim yaşam döngüsü konfigürasyon değişikliğinden sağ çıkan bu ViewModel'e
 * bağlıdır: döndürme sırasında Composable yeniden kurulsa bile devam eden
 * çekim sonucu ViewModel'e ulaşır ya da deklanşör kilidi güvenle sıfırlanır.
 */
@HiltViewModel
class CameraViewModel @Inject constructor(
    private val dispatchers: DispatcherProvider,
    cameraAvailabilityChecker: CameraAvailabilityChecker,
    private val capturedPhotoStore: CapturedPhotoStore = CapturedPhotoStore.Empty,
) : MviViewModel<CameraUiState, CameraAction, CameraEffect>(
    CameraUiState(
        isCameraAvailable = cameraAvailabilityChecker.isAvailable(),
    ),
) {

    /** JPEG tampon kopyasının ana iş parçacığını bloklamaması için IO yürütücüsü. */
    internal val captureExecutor: Executor = dispatchers.io.asExecutor()

    private val captureInFlight = AtomicBoolean(false)
    private val photoDelivered = AtomicBoolean(false)
    private val cleared = AtomicBoolean(false)
    private val pendingHandoffToken = AtomicReference<String?>(null)

    /** ViewModel henüz temizlenmediği sürece (konfigürasyon değişikliği dahil) `true`. */
    fun isActive(): Boolean = !cleared.get()

    /**
     * Tek uçuşta tek çekim kilidi (issue #234).
     *
     * Compose yeniden-kompozisyon gecikmesinden etkilenmemek için atomik bayrakla
     * kapı açar; yalnız `true` dönen çağrı CameraX `takePicture` isteği başlatır.
     */
    fun tryBeginCapture(): Boolean {
        if (
            cleared.get() ||
            photoDelivered.get() ||
            pendingHandoffToken.get() != null ||
            !state.value.isCameraAvailable ||
            state.value.isCapturing
        ) {
            return false
        }
        if (!captureInFlight.compareAndSet(false, true)) return false
        setState { copy(isCapturing = true, error = null) }
        return true
    }

    override fun onAction(action: CameraAction) {
        when (action) {
            is CameraAction.PermissionResult -> handlePermissionResult(action.isGranted, action.shouldShowRationale)
            CameraAction.RequestPermission -> setState { copy(permissionState = CameraPermissionState.NOT_REQUESTED) }
            CameraAction.DismissRationale -> setState { copy(permissionState = CameraPermissionState.SHOW_RATIONALE) }
            CameraAction.CapturePhoto -> tryBeginCapture()
            is CameraAction.PhotoCaptured -> onPhotoCaptured(action.photo)
            is CameraAction.PhotoHandedOff -> onPhotoHandedOff(action.photoToken)
            is CameraAction.PhotoHandoffFailed -> onPhotoHandoffFailed(action.photoToken)
            CameraAction.CaptureCancelled -> onCaptureCancelled()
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

    private fun onPhotoCaptured(photo: CapturedPhoto) {
        captureInFlight.set(false)
        if (cleared.get() || photoDelivered.get() || pendingHandoffToken.get() != null) {
            photo.wipe()
            setState { copy(isCapturing = false) }
            return
        }
        val token = capturedPhotoStore.put(photo)
        if (!pendingHandoffToken.compareAndSet(null, token)) {
            capturedPhotoStore.discard(token)
            setState { copy(isCapturing = false) }
            return
        }
        if (cleared.get()) {
            discardOwnedPendingPhoto()
            setState { copy(isCapturing = false) }
            return
        }
        setState { copy(isCapturing = false) }
        sendEffect(CameraEffect.PhotoReady(token))
    }

    private fun onPhotoHandedOff(photoToken: String) {
        if (pendingHandoffToken.compareAndSet(photoToken, null)) {
            photoDelivered.set(true)
        }
    }

    private fun onPhotoHandoffFailed(photoToken: String) {
        if (pendingHandoffToken.compareAndSet(photoToken, null)) {
            capturedPhotoStore.discard(photoToken)
        }
        setState { copy(isCapturing = false) }
    }

    private fun onCaptureCancelled() {
        captureInFlight.set(false)
        setState { copy(isCapturing = false) }
    }

    private fun onCaptureFailed(error: AppError) {
        captureInFlight.set(false)
        // Yalnızca bu ViewModel'in henüz teslim edilmemiş fotoğrafını bırakır;
        // süreç geneli tutucudaki başka fotoğraflara dokunmaz.
        discardOwnedPendingPhoto()
        setState { copy(isCapturing = false, error = error) }
    }

    /**
     * Önizleme bağlama hatası kamerayı kullanılamaz duruma düşürür: boş bir
     * önizleme ve tepkisiz bir çekim butonu yerine kullanıcıya açık bir
     * "kamera kullanılamıyor" ekranı gösterilir.
     */
    private fun onPreviewFailed(error: AppError) {
        captureInFlight.set(false)
        setState { copy(isCameraAvailable = false, isCapturing = false, error = error) }
    }

    override fun onCleared() {
        cleared.set(true)
        captureInFlight.set(false)
        // El sıkışma tamamlanmadan ekran kapandıysa yalnızca bu çekimin
        // fotoğrafını temizler; devredilmiş fotoğrafa dokunmaz.
        discardOwnedPendingPhoto()
        super.onCleared()
    }

    private fun discardOwnedPendingPhoto() {
        pendingHandoffToken.getAndSet(null)?.let(capturedPhotoStore::discard)
    }
}
