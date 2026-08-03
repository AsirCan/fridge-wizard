package com.fridgewizard.app.presentation.recognition

import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.onFailure
import com.fridgewizard.app.core.common.onSuccess
import com.fridgewizard.app.domain.repository.ImageEncoder
import com.fridgewizard.app.domain.repository.IngredientRecognitionRepository
import com.fridgewizard.app.domain.repository.RecognitionSessionRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.common.RecipeLanguageProvider
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

import com.fridgewizard.app.presentation.camera.CameraAvailabilityChecker

/**
 * Görsel seçimi → ön işleme → tanıma → kullanıcı doğrulaması akışı.
 * Kullanıcının onayladığı adaylar userVerified=true olarak oturum
 * köprüsüne yayınlanır; malzeme ekranı bunları devralır.
 */
@HiltViewModel
class RecognitionViewModel @Inject constructor(
    private val imageEncoder: ImageEncoder,
    private val recognitionRepository: IngredientRecognitionRepository,
    private val recognitionSession: RecognitionSessionRepository,
    private val userPreferences: UserPreferencesRepository,
    private val dispatchers: DispatcherProvider,
    private val languageProvider: RecipeLanguageProvider,
    cameraAvailabilityChecker: CameraAvailabilityChecker = CameraAvailabilityChecker { true },
) : MviViewModel<RecognitionUiState, RecognitionAction, RecognitionEffect>(
    RecognitionUiState(isCameraAvailable = cameraAvailabilityChecker.isAvailable()),
) {

    override fun onAction(action: RecognitionAction) {
        when (action) {
            is RecognitionAction.ImagePicked -> recognize(action.uriString)
            RecognitionAction.TakePhotoClicked -> sendEffect(RecognitionEffect.NavigateToCamera)
            is RecognitionAction.ToggleCandidate -> toggle(action.ingredientId)
            RecognitionAction.ConfirmSelection -> confirm()
        }
    }

    private fun recognize(uriString: String) {
        if (state.value.isProcessing) return
        setState { copy(isProcessing = true, error = null) }
        viewModelScope.launch(dispatchers.io) {
            imageEncoder.encodeForUpload(uriString)
                .onFailure { error ->
                    setState { copy(isProcessing = false, error = error) }
                }
                .onSuccess { imageBase64 ->
                    val language = userPreferences.preferredRecipeLanguage.first() ?: languageProvider.current()
                    recognitionRepository.recognize(imageBase64, language)
                        .onSuccess { candidates ->
                            setState {
                                copy(
                                    isProcessing = false,
                                    candidates = candidates,
                                    // Düşük güvenli sonuçlar kesin sonuç gibi sunulmaz.
                                    selectedIds = candidates
                                        .filterNot { it.isLowConfidence }
                                        .map { it.id }
                                        .toSet(),
                                    error = null,
                                    hasResult = true,
                                )
                            }
                        }
                        .onFailure { error ->
                            setState { copy(isProcessing = false, error = error) }
                        }
                }
        }
    }

    private fun toggle(ingredientId: String) {
        setState {
            copy(
                selectedIds = if (ingredientId in selectedIds) {
                    selectedIds - ingredientId
                } else {
                    selectedIds + ingredientId
                },
            )
        }
    }

    private fun confirm() {
        val current = state.value
        if (!current.canConfirm) return
        val verified = current.candidates
            .filter { it.id in current.selectedIds }
            .map { it.copy(userVerified = true) }
        recognitionSession.publish(verified)
        sendEffect(RecognitionEffect.SelectionPublished)
    }
}
