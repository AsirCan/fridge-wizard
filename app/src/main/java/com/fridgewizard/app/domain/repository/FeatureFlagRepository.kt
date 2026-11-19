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

    /**
     * Bulut senkronizasyonu ve yedekleme çerçevesi yüzeyinin etkinlik durumu
     * (#104 kapısı, issue #203). Varsayılan `false`.
     */
    val isCloudBackupEnabled: Flow<Boolean>

    suspend fun setCloudBackupEnabled(enabled: Boolean)

    /**
     * Kota göstergesi ve yükseltme yüzeyi (issue #204). #105 ve #107 gelmeden
     * açılmaz. Varsayılan `false`.
     */
    val isQuotaUpgradeEnabled: Flow<Boolean>

    suspend fun setQuotaUpgradeEnabled(enabled: Boolean)
}
