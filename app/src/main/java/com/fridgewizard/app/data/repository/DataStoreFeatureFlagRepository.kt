package com.fridgewizard.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.fridgewizard.app.domain.repository.FeatureFlagRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * DataStore tabanlı özellik bayrakları uygulaması (ROADMAP §12.6.1, ADR-0005).
 * Bayraklar varsayılan olarak `false` döner.
 */
class DataStoreFeatureFlagRepository(
    private val dataStore: DataStore<Preferences>,
) : FeatureFlagRepository {

    override val isPriceComparisonEnabled: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[KEY_PRICE_COMPARISON_ENABLED] ?: DEFAULT_PRICE_COMPARISON_ENABLED
        }

    override suspend fun setPriceComparisonEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_PRICE_COMPARISON_ENABLED] = enabled
        }
    }

    override val isCloudBackupEnabled: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[KEY_CLOUD_BACKUP_ENABLED] ?: DEFAULT_CLOUD_BACKUP_ENABLED
        }

    override suspend fun setCloudBackupEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_CLOUD_BACKUP_ENABLED] = enabled
        }
    }

    override val isQuotaUpgradeEnabled: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[KEY_QUOTA_UPGRADE_ENABLED] ?: DEFAULT_QUOTA_UPGRADE_ENABLED
        }

    override suspend fun setQuotaUpgradeEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_QUOTA_UPGRADE_ENABLED] = enabled
        }
    }

    companion object {
        const val DEFAULT_PRICE_COMPARISON_ENABLED = false
        val KEY_PRICE_COMPARISON_ENABLED = booleanPreferencesKey("feature_price_comparison_enabled")
        const val DEFAULT_CLOUD_BACKUP_ENABLED = false
        val KEY_CLOUD_BACKUP_ENABLED = booleanPreferencesKey("feature_cloud_backup_enabled")
        const val DEFAULT_QUOTA_UPGRADE_ENABLED = false
        val KEY_QUOTA_UPGRADE_ENABLED = booleanPreferencesKey("feature_quota_upgrade_enabled")
    }
}
