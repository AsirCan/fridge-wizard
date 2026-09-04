package com.fridgewizard.app.presentation.onboarding

import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.presentation.account.GoogleSignInAvailability
import com.fridgewizard.app.domain.repository.OnboardingRepository
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * Tanıtım akışı (issue #22). Atlama ve son sayfadaki "Başlayalım" aynı sonucu
 * üretir: bayrak yazılır ve ekran kapanır.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val onboardingRepository: OnboardingRepository,
    private val dispatchers: DispatcherProvider,
    signInAvailability: GoogleSignInAvailability,
) : MviViewModel<OnboardingUiState, OnboardingAction, OnboardingEffect>(
    OnboardingUiState(isSignInAvailable = signInAvailability()),
) {

    override fun onAction(action: OnboardingAction) {
        when (action) {
            OnboardingAction.Skip, OnboardingAction.Finish -> complete(toAccount = false)
            OnboardingAction.FinishWithSignIn -> complete(toAccount = true)
        }
    }

    private fun complete(toAccount: Boolean) {
        if (state.value.isCompleting) return
        setState { copy(isCompleting = true) }
        val effect = if (toAccount) {
            OnboardingEffect.CompletedWithSignIn
        } else {
            OnboardingEffect.Completed
        }
        // Disk hatasında kullanıcıyı tanıtım ekranında hapsetmeyiz: her iki
        // yolda da ekran kapanır, en kötü ihtimalle tanıtım sonraki açılışta
        // yeniden görünür. Giriş isteği de korunur — bayrağın yazılamaması
        // kullanıcının niyetini geçersiz kılmaz.
        launchCatching(
            dispatchers.io,
            onError = { sendEffect(effect) },
        ) {
            onboardingRepository.setCompleted(true)
            sendEffect(effect)
        }
    }
}
