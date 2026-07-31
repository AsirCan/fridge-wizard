package com.fridgewizard.app.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Özellik bayraklarının (feature flags) sözleşmesi (ROADMAP §12.6.1, ADR-0005).
 * Fiyat karşılaştırma gibi koşullu modüller dinamik bayraklar arkasında tutulur.
 */
interface FeatureFlagRepository {
    /** Fiyat karşılaştırma pilot özelliğinin etkinlik durumu. Varsayılan `false`. */
    val isPriceComparisonEnabled: Flow<Boolean>

    suspend fun setPriceComparisonEnabled(enabled: Boolean)
}
