package com.fridgewizard.app.presentation.onboarding

import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Tanıtım ekranının MVI sözleşmesi (issue #22).
 *
 * Sayfa numarası bilinçli olarak durumun parçası değildir: `PagerState`
 * `rememberSaveable` üzerinden süreç ölümünden de sağ çıkar, ViewModel'e
 * taşımak ikinci bir doğruluk kaynağı üretirdi.
 */
data class OnboardingUiState(
    /** Bayrak yazılırken düğmeler tekrar tetiklenmesin diye. */
    val isCompleting: Boolean = false,
) : UiState

sealed interface OnboardingAction : UiAction {
    /** "Atla" — tanıtım tamamlanmış sayılır, bir daha gösterilmez. */
    data object Skip : OnboardingAction

    /** Son sayfadaki "Başlayalım". */
    data object Finish : OnboardingAction
}

sealed interface OnboardingEffect : UiEffect {
    /** Bayrak yazıldı (ya da yazılamadı); ekran kapatılabilir. */
    data object Completed : OnboardingEffect
}
