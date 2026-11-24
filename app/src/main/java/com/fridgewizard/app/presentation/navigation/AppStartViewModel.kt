package com.fridgewizard.app.presentation.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.domain.repository.OnboardingRepository
import com.fridgewizard.app.domain.update.UpdateRequiredState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** Uygulamanın hangi ekranla açılacağı (issue #22). */
enum class AppStartState {
    /** Bayrak henüz okunmadı; NavHost kurulmaz, sistem açılış ekranı tutulur. */
    LOADING,
    ONBOARDING,
    MAIN,
}

/**
 * Sistem açılış ekranının ekranda tutulup tutulmayacağını belirler (issue #239).
 *
 * Yalnızca [AppStartState.LOADING] boyunca `true` döner; başlangıç hedefi
 * belirlendiğinde (`ONBOARDING` veya `MAIN`) `false` olur.
 */
internal fun shouldKeepSplashOnScreen(state: AppStartState): Boolean =
    state == AppStartState.LOADING

/**
 * Başlangıç hedefini **bir kez** belirler (issue #22, #239).
 *
 * Bayrak akışı bilinçli olarak dinlenmez, yalnız ilk değeri okunur: Ayarlar'daki
 * "tüm verilerimi sil" tercihleri temizlediğinde bayrak da sıfırlanır ve
 * tepkisel bir akış tanıtım ekranını kullanıcının üzerine açardı. Silme sonrası
 * tanıtım, bir sonraki uygulama açılışında görünür (ürün sahibi kararı).
 * Ayarlar'dan elle tekrar açma bu karardan bağımsızdır.
 *
 * **Sonsuz açılış ekranı koruması:** yerel DataStore ilk değeri hemen yayar
 * (dosya yoksa boş `Preferences` → `false`). Disk okuma veya bozulma hatası
 * fırlarsa `.catch` bloğu (`CancellationException`'ı dışlayarak) güvenli
 * varsayılan olan [AppStartState.ONBOARDING] değerini yayar; böylece [state]
 * hiçbir koşulda [AppStartState.LOADING] durumunda kilitli kalmaz.
 */
@HiltViewModel
class AppStartViewModel @Inject constructor(
    onboardingRepository: OnboardingRepository,
    updateRequiredState: UpdateRequiredState = UpdateRequiredState(),
) : ViewModel() {

    /**
     * Süreç genelinde 426 `UPGRADE_REQUIRED` olayları (issue #237).
     *
     * `FridgeWizardNavHost` bu akışı gözler ve hangi ekranda (tanıtım dahil)
     * olunursa olunsun güncelleme ekranını açar.
     */
    val updateRequiredEvents: Flow<Unit> = updateRequiredState.events

    val state: StateFlow<AppStartState> = flow {
        val completed = onboardingRepository.hasCompletedOnboarding.first()
        emit(if (completed) AppStartState.MAIN else AppStartState.ONBOARDING)
    }.catch {
        // Okuma hatasında LOADING'de kilitlenip sonsuz splash üretmemek için
        // güvenli varsayılan olan tanıtım ekranına geçilir.
        emit(AppStartState.ONBOARDING)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppStartState.LOADING,
    )

    /** Sistem açılış ekranının mevcut durumda ekranda tutulup tutulmayacağı. */
    fun shouldKeepSplashOnScreen(): Boolean = shouldKeepSplashOnScreen(state.value)
}
