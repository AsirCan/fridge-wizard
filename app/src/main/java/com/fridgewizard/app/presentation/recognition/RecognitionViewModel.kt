package com.fridgewizard.app.presentation.recognition

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.onFailure
import com.fridgewizard.app.core.common.onSuccess
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.domain.repository.CapturedPhotoStore
import com.fridgewizard.app.domain.repository.ImageEncoder
import com.fridgewizard.app.domain.repository.IngredientRecognitionRepository
import com.fridgewizard.app.domain.repository.RecognitionSessionRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.common.RecipeLanguageProvider
import com.fridgewizard.app.presentation.common.SavedStateCodec
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

import com.fridgewizard.app.presentation.camera.CameraAvailabilityChecker
import com.fridgewizard.app.presentation.navigation.KEY_CAMERA_PHOTO_TOKEN

/**
 * Görsel seçimi → ön işleme → tanıma → kullanıcı doğrulaması akışı.
 * Kullanıcının onayladığı adaylar userVerified=true olarak oturum
 * köprüsüne yayınlanır; malzeme ekranı bunları devralır.
 *
 * Tanıma sonucu süreç ölümünden sağ çıkar (issue #16, ADR-0014): aksi halde
 * kullanıcı fotoğrafı yeniden çekmek zorunda kalır ve **ücretli bir AI çağrısı**
 * ikinci kez yapılır. Korunan şey sonucun kendisidir, isteğin tekrarı değil.
 */
@HiltViewModel
class RecognitionViewModel @Inject constructor(
    private val imageEncoder: ImageEncoder,
    private val recognitionRepository: IngredientRecognitionRepository,
    private val recognitionSession: RecognitionSessionRepository,
    private val userPreferences: UserPreferencesRepository,
    private val dispatchers: DispatcherProvider,
    private val languageProvider: RecipeLanguageProvider,
    private val savedState: SavedStateHandle,
    cameraAvailabilityChecker: CameraAvailabilityChecker = CameraAvailabilityChecker { true },
    private val capturedPhotoStore: CapturedPhotoStore = CapturedPhotoStore.Empty,
) : MviViewModel<RecognitionUiState, RecognitionAction, RecognitionEffect>(
    savedState.restoredRecognitionState(cameraAvailabilityChecker.isAvailable()),
) {

    private var persistedCandidates: List<Ingredient> = state.value.candidates
    private val queueLock = Any()

    /** `onCleared()` sonrasında geç gelen eylem/coroutine çağrılarını durdurur (issue #234). */
    private var isCleared: Boolean = false

    /**
     * IO coroutine henüz [CapturedPhotoStore.consume] çağırmadan iptal edilirse
     * `onCleared()` tarafından sıfırlanacak aktif fotoğraf jetonu (issue #234).
     */
    private var pendingStartPhotoToken: String? = null

    /** Aktif bir analiz sürerken kameradan gelen en son fotoğraf jetonu (issue #234). */
    private var queuedPhotoToken: String? = null

    /**
     * Bilinçli olarak **korunmayan** iki alan var:
     * - [RecognitionUiState.isProcessing]: süreçle birlikte iş de öldü. `true`
     *   geri yüklenseydi ekran, hiçbir zaman bitmeyecek bir iskeletle sonsuza
     *   kadar beklerdi — kullanıcının kaçamayacağı bir hâl.
     * - [RecognitionUiState.error]: geçmiş bir denemenin hatası, dönüşte
     *   kullanıcının kendi eylemi gibi görünürdü.
     */
    override fun onStateChanged(state: RecognitionUiState) {
        if (state.candidates != persistedCandidates) {
            persistedCandidates = state.candidates
            savedState[KEY_CANDIDATES] = SavedStateCodec.encodeIngredients(state.candidates)
        }
        savedState[KEY_SELECTED_IDS] = SavedStateCodec.encodeStrings(state.selectedIds)
        savedState[KEY_HAS_RESULT] = state.hasResult
    }

    override fun onAction(action: RecognitionAction) {
        when (action) {
            is RecognitionAction.ImagePicked -> recognize(action.uriString)
            is RecognitionAction.CapturedPhotoReady -> recognizeCapturedPhoto(action.photoToken)
            RecognitionAction.TakePhotoClicked -> sendEffect(RecognitionEffect.NavigateToCamera)
            is RecognitionAction.ToggleCandidate -> toggle(action.ingredientId)
            RecognitionAction.ConfirmSelection -> confirm()
        }
    }

    private fun recognize(uriString: String) {
        val started = synchronized(queueLock) {
            if (isCleared || state.value.isProcessing) return@synchronized false
            setState { copy(isProcessing = true, error = null) }
            true
        }
        if (!started) return
        viewModelScope.launch(dispatchers.io) {
            val encoded = imageEncoder.encodeForUpload(uriString)
            coroutineContext.ensureActive()
            var nextState: (RecognitionUiState.() -> RecognitionUiState)? = null
            encoded
                .onFailure { error ->
                    nextState = { copy(isProcessing = false, error = error) }
                }
                .onSuccess { imageBase64 ->
                    nextState = recognizeEncoded(imageBase64)
                }
            finishProcessingAndDrainQueue(requireNotNull(nextState))
        }
    }

    /**
     * Kameradan diske hiç yazılmadan bellekte alınan fotoğrafı [photoToken] ile
     * tüketir ve tanır (issue #234).
     *
     * Aktif bir analiz sürerken yeni fotoğraf gelirse sessizce silinmez; en son
     * jeton kuyruğa alınır ve mevcut analiz bitince otomatik işlenir.
     */
    private fun recognizeCapturedPhoto(photoToken: String) {
        val shouldStartNow = synchronized(queueLock) {
            if (isCleared) {
                capturedPhotoStore.discard(photoToken)
                return@synchronized false
            }
            if (state.value.isProcessing) {
                val previous = queuedPhotoToken
                queuedPhotoToken = photoToken
                if (previous != null && previous != photoToken) {
                    capturedPhotoStore.discard(previous)
                }
                false
            } else {
                // `isProcessing` denetimi ile ataması ve `pendingStartPhotoToken`
                // kaydı aynı kritik bölgede yapılır: kilit boşluğunda paralel
                // coroutine başlayamaz ve coroutine başlamadan `onCleared()`
                // çalışsa bile fotoğraf bellekten sıfırlanır (issue #234).
                pendingStartPhotoToken = photoToken
                setState { copy(isProcessing = true, error = null) }
                true
            }
        }
        if (shouldStartNow) {
            launchCapturedPhotoRecognition(photoToken)
        }
    }

    private fun launchCapturedPhotoRecognition(photoToken: String) {
        viewModelScope.launch(dispatchers.io) {
            var clearedBeforeStart = false
            val photo = synchronized(queueLock) {
                if (isCleared) {
                    clearedBeforeStart = true
                    null
                } else {
                    if (pendingStartPhotoToken == photoToken) {
                        pendingStartPhotoToken = null
                    }
                    capturedPhotoStore.consume(photoToken)
                }
            }
            if (clearedBeforeStart) return@launch
            if (photo == null) {
                // Süreç ölümü sonrasında `SavedStateHandle`'daki kamera jetonu geri
                // yüklense de bellek içi fotoğraf tutucusu boştur (issue #234):
                // çökme veya sonsuz yükleme yerine kullanıcıya yeniden çekim/seçim
                // yapabileceği anlaşılır bir hata gösterilir.
                finishProcessingAndDrainQueue { copy(isProcessing = false, error = AppError.ImageUnreadable) }
                return@launch
            }
            val encoded = try {
                imageEncoder.encodeBytesForUpload(
                    jpegBytes = photo.jpegBytes,
                    rotationDegrees = photo.rotationDegrees,
                )
            } finally {
                // Ham bayt tamponu yalnız kodlayıcı okumayı bitirdikten sonra
                // (ve ağ çağrısından önce) sıfırlanır; başka bir fotoğrafın
                // jetonuna dokunulmaz (issue #234).
                photo.wipe()
            }
            coroutineContext.ensureActive()
            var nextState: (RecognitionUiState.() -> RecognitionUiState)? = null
            encoded
                .onFailure { error ->
                    nextState = { copy(isProcessing = false, error = error) }
                }
                .onSuccess { imageBase64 ->
                    nextState = recognizeEncoded(imageBase64)
                }
            finishProcessingAndDrainQueue(requireNotNull(nextState))
        }
    }

    private fun finishProcessingAndDrainQueue(
        reducer: RecognitionUiState.() -> RecognitionUiState,
    ) {
        val nextToken = synchronized(queueLock) {
            if (isCleared) return@synchronized null
            val queued = queuedPhotoToken
            queuedPhotoToken = null
            if (queued != null) {
                pendingStartPhotoToken = queued
                setState { reducer().copy(isProcessing = true, error = null) }
            } else {
                setState(reducer)
            }
            queued
        }
        if (nextToken != null) {
            launchCapturedPhotoRecognition(nextToken)
        }
    }

    private suspend fun recognizeEncoded(
        imageBase64: String,
    ): RecognitionUiState.() -> RecognitionUiState {
        val language = userPreferences.preferredRecipeLanguage.first() ?: languageProvider.current()
        var reducer: RecognitionUiState.() -> RecognitionUiState = { copy(isProcessing = false) }
        recognitionRepository.recognize(imageBase64, language)
            .onSuccess { candidates ->
                reducer = {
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
                reducer = { copy(isProcessing = false, error = error) }
            }
        return reducer
    }

    override fun onCleared() {
        // Yalnız bu ViewModel'e ait henüz tüketilmemiş (coroutine başlamadan
        // bekleyen, kuyruktaki veya rota `SavedStateHandle`'ında kalan) fotoğraf
        // jetonlarını bırakır; aktif kodlama IO iş parçacığındaki `finally`
        // bloğunda kendi sıfırlamasını yapar ve başka jetonlara dokunulmaz.
        val pendingTokens = synchronized(queueLock) {
            isCleared = true
            val tokens = buildList {
                pendingStartPhotoToken?.let(::add)
                queuedPhotoToken?.let(::add)
            }
            pendingStartPhotoToken = null
            queuedPhotoToken = null
            tokens
        }
        val unconsumedRouteToken = savedState.remove<String>(KEY_CAMERA_PHOTO_TOKEN)
        (pendingTokens + listOfNotNull(unconsumedRouteToken))
            .distinct()
            .forEach(capturedPhotoStore::discard)
        super.onCleared()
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

private const val KEY_CANDIDATES = "candidates"
private const val KEY_SELECTED_IDS = "selected_ids"
private const val KEY_HAS_RESULT = "has_result"

private fun SavedStateHandle.restoredRecognitionState(
    isCameraAvailable: Boolean,
): RecognitionUiState {
    val candidates = SavedStateCodec.decodeIngredients(get(KEY_CANDIDATES))
    return RecognitionUiState(
        candidates = candidates,
        // Seçim listeyle tutarlı kalmalı: aday çözülemediyse ona ait seçim de
        // düşer, aksi halde "onayla" düğmesi görünmeyen bir seçimle açılırdı.
        selectedIds = SavedStateCodec.decodeStringSet(get(KEY_SELECTED_IDS))
            .intersect(candidates.mapTo(mutableSetOf()) { it.id }),
        hasResult = get<Boolean>(KEY_HAS_RESULT) ?: false,
        isCameraAvailable = isCameraAvailable,
    )
}
