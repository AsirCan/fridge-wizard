package com.fridgewizard.app.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Tanıtım (onboarding) akışının "görüldü" bayrağı (issue #22, ROADMAP §12a F7).
 *
 * Bayrak diğer tercihlerle aynı DataStore dosyasında tutulur; "tüm verilerimi
 * sil" akışı ([UserPreferencesRepository.clear]) bayrağı da temizler ve
 * uygulama fabrika ayarına döner — sonraki açılışta tanıtım yeniden gösterilir
 * (ürün sahibi kararı, 31 Tem 2026).
 */
interface OnboardingRepository {
    /** `false` = tanıtım henüz tamamlanmadı (varsayılan). */
    val hasCompletedOnboarding: Flow<Boolean>

    suspend fun setCompleted(completed: Boolean)
}
