package com.fridgewizard.app.presentation.main

import androidx.lifecycle.ViewModel
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * Ana aktivitenin tek işi: tema tercihini dinlemek.
 *
 * Tercih `MainActivity` içinde doğrudan okunabilirdi ama o zaman `Activity`
 * veri katmanına bağlanırdı; ayrıca tema tüm ekranların **üstünde** kurulduğu
 * için akışın aktivite ömrüne bağlı olması gerekiyor.
 *
 * `MviViewModel` değil düz `ViewModel`: ekran değil, kabuk. Aksiyonu, etkisi
 * ve kullanıcının düzenlediği bir durumu yok — tek yönlü bir okuma.
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    userPreferences: UserPreferencesRepository,
) : ViewModel() {
    val themeMode: Flow<ThemeMode> = userPreferences.themeMode
}
