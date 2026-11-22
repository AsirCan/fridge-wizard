package com.fridgewizard.app.presentation.recognition

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Görselden malzeme tanıma ekranının MVI sözleşmesi. Düşük güvenli
 * adaylar varsayılan olarak seçili GELMEZ (ROADMAP ilke 2: AI sonucu
 * kesin bilgi değildir); kullanıcı seçimleri değiştirebilir.
 */
data class RecognitionUiState(
    val isProcessing: Boolean = false,
    val candidates: List<Ingredient> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val error: AppError? = null,
    val hasResult: Boolean = false,
    val isCameraAvailable: Boolean = true,
) : UiState {
    val canConfirm: Boolean
        get() = selectedIds.isNotEmpty() && !isProcessing
}

sealed interface RecognitionAction : UiAction {
    /** Kullanıcı galeriden/fotoğraf seçiciden bir görsel seçti. */
    data class ImagePicked(val uriString: String) : RecognitionAction

    /** Kamera ekranından bellek içi fotoğraf [photoToken] ile hazır olduğunda tetiklenir (issue #234). */
    data class CapturedPhotoReady(val photoToken: String) : RecognitionAction

    /** Kullanıcı kamera ile fotoğraf çek butonuna bastı. */
    data object TakePhotoClicked : RecognitionAction

    data class ToggleCandidate(val ingredientId: String) : RecognitionAction

    /** Seçili adayları doğrulanmış malzeme olarak malzeme ekranına gönderir. */
    data object ConfirmSelection : RecognitionAction
}

sealed interface RecognitionEffect : UiEffect {
    data object SelectionPublished : RecognitionEffect
    data object NavigateToCamera : RecognitionEffect
}
