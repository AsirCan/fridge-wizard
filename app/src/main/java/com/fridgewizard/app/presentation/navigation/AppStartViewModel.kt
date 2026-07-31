package com.fridgewizard.app.presentation.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.domain.repository.OnboardingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** Uygulamanın hangi ekranla açılacağı (issue #22). */
enum class AppStartState {
    /** Bayrak henüz okunmadı; NavHost kurulmaz. */
    LOADING,
    ONBOARDING,
    MAIN,
}

/**
 * Başlangıç hedefini **bir kez** belirler (issue #22).
 *
 * Bayrak akışı bilinçli olarak dinlenmez, yalnız ilk değeri okunur: Ayarlar'daki
 * "tüm verilerimi sil" tercihleri temizlediğinde bayrak da sıfırlanır ve
 * tepkisel bir akış tanıtım ekranını kullanıcının üzerine açardı. Silme sonrası
 * tanıtım, bir sonraki uygulama açılışında görünür (ürün sahibi kararı).
 * Ayarlar'dan elle tekrar açma bu karardan bağımsızdır.
 */
@HiltViewModel
class AppStartViewModel @Inject constructor(
    onboardingRepository: OnboardingRepository,
) : ViewModel() {

    val state: StateFlow<AppStartState> = flow {
        val completed = onboardingRepository.hasCompletedOnboarding.first()
        emit(if (completed) AppStartState.MAIN else AppStartState.ONBOARDING)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppStartState.LOADING,
    )
}
