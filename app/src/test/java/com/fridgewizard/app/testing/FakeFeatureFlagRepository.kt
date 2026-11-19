package com.fridgewizard.app.testing

import com.fridgewizard.app.domain.repository.FeatureFlagRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Bellek içi özellik bayrakları deposu; testlerde bayrak kapılarını sürmek için kullanılır. */
class FakeFeatureFlagRepository(
    initialPriceComparisonEnabled: Boolean = false,
    initialCloudBackupEnabled: Boolean = false,
    initialQuotaUpgradeEnabled: Boolean = false,
) : FeatureFlagRepository {

    private val _isPriceComparisonEnabled = MutableStateFlow(initialPriceComparisonEnabled)
    private val _isCloudBackupEnabled = MutableStateFlow(initialCloudBackupEnabled)
    private val _isQuotaUpgradeEnabled = MutableStateFlow(initialQuotaUpgradeEnabled)

    override val isPriceComparisonEnabled: Flow<Boolean> = _isPriceComparisonEnabled
    override val isCloudBackupEnabled: Flow<Boolean> = _isCloudBackupEnabled
    override val isQuotaUpgradeEnabled: Flow<Boolean> = _isQuotaUpgradeEnabled

    override suspend fun setPriceComparisonEnabled(enabled: Boolean) {
        _isPriceComparisonEnabled.value = enabled
    }

    override suspend fun setCloudBackupEnabled(enabled: Boolean) {
        _isCloudBackupEnabled.value = enabled
    }

    override suspend fun setQuotaUpgradeEnabled(enabled: Boolean) {
        _isQuotaUpgradeEnabled.value = enabled
    }
}
