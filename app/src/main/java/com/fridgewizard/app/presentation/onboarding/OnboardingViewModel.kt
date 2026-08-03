package com.fridgewizard.app.presentation.onboarding

import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.domain.repository.OnboardingRepository
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Tanıtım akışı (issue #22). Atlama ve son sayfadaki "Başlayalım" aynı sonucu
 * üretir: bayrak yazılır ve ekran kapanır.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val onboardingRepository: OnboardingRepository,
    private val dispatchers: DispatcherProvider,
) : MviViewModel<OnboardingUiState, OnboardingAction, OnboardingEffect>(OnboardingUiState()) {

    override fun onAction(action: OnboardingAction) {
        when (action) {
            OnboardingAction.Skip, OnboardingAction.Finish -> complete()
        }
    }

    private fun complete() {
        if (state.value.isCompleting) return
        setState { copy(isCompleting = true) }
        viewModelScope.launch(dispatchers.io) {
            try {
                onboardingRepository.setCompleted(true)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // Disk hatasında kullanıcıyı tanıtım ekranında hapsetmeyiz:
                // en kötü ihtimalle tanıtım sonraki açılışta yeniden görünür.
            }
            sendEffect(OnboardingEffect.Completed)
        }
    }
}
