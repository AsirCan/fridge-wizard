package com.fridgewizard.app.presentation.update

import com.fridgewizard.app.domain.update.UpdateRequiredState
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * Zorunlu güncelleme ekranının MVI durum yönetimi (issue #237).
 *
 * ViewModel Play In-App Updates veya `Context` tutmaz: güncelleme başlatma
 * niyeti [UpdateRequiredEffect.StartImmediateUpdate] ile ekrana çıkar ve sonuç
 * [UpdateRequiredAction.UpdateFlowFinished] ile geri döner (`AccountViewModel`
 * ile aynı kalıp).
 *
 * Süreç ölümünde hiçbir alan korunmaz (Konsey kararı): güncelleme durumu
 * bellek içidir; süreç yeniden doğduğunda temiz başlar ve sonraki ağ isteği
 * sürüm kapısını yeniden denetler.
 */
@HiltViewModel
class UpdateRequiredViewModel @Inject constructor(
    private val updateRequiredState: UpdateRequiredState,
) : MviViewModel<UpdateRequiredUiState, UpdateRequiredAction, UpdateRequiredEffect>(
    UpdateRequiredUiState(),
) {

    override fun onAction(action: UpdateRequiredAction) {
        when (action) {
            UpdateRequiredAction.UpdateClicked -> startImmediateUpdate()
            is UpdateRequiredAction.UpdateFlowFinished -> handleUpdateOutcome(action.outcome)
            UpdateRequiredAction.ScreenResumed -> {
                if (state.value.isLaunchingUpdate) {
                    setState { copy(isLaunchingUpdate = false) }
                }
            }
            UpdateRequiredAction.BrowseSavedRecipesClicked -> {
                sendEffect(UpdateRequiredEffect.NavigateToSavedRecipes)
            }
            UpdateRequiredAction.RetryClicked -> {
                updateRequiredState.clear()
                sendEffect(UpdateRequiredEffect.NavigateBack)
            }
        }
    }

    private fun startImmediateUpdate() {
        if (state.value.isLaunchingUpdate) return
        setState { copy(isLaunchingUpdate = true) }
        sendEffect(UpdateRequiredEffect.StartImmediateUpdate)
    }

    private fun handleUpdateOutcome(outcome: InAppUpdateOutcome) {
        setState { copy(isLaunchingUpdate = false) }
        when (outcome) {
            InAppUpdateOutcome.FallbackToStore -> sendEffect(UpdateRequiredEffect.OpenPlayStore)
            // Kullanıcı iptal ettiğinde otomatik yeniden başlatma yok (döngü yok).
            InAppUpdateOutcome.Cancelled,
            InAppUpdateOutcome.Completed,
            -> Unit
        }
    }
}
