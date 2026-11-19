package com.fridgewizard.app.data.repository

import com.fridgewizard.app.testing.InMemoryPreferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataStoreFeatureFlagRepositoryTest {

    private val repository = DataStoreFeatureFlagRepository(InMemoryPreferencesDataStore())

    @Test
    fun `default price comparison feature flag is false`() = runTest {
        assertFalse(repository.isPriceComparisonEnabled.first())
    }

    @Test
    fun `setPriceComparisonEnabled updates feature flag value`() = runTest {
        repository.setPriceComparisonEnabled(true)
        assertTrue(repository.isPriceComparisonEnabled.first())

        repository.setPriceComparisonEnabled(false)
        assertFalse(repository.isPriceComparisonEnabled.first())
    }

    @Test
    fun `default cloud backup feature flag is false`() = runTest {
        assertFalse(repository.isCloudBackupEnabled.first())
    }

    @Test
    fun `setCloudBackupEnabled updates feature flag value`() = runTest {
        repository.setCloudBackupEnabled(true)
        assertTrue(repository.isCloudBackupEnabled.first())

        repository.setCloudBackupEnabled(false)
        assertFalse(repository.isCloudBackupEnabled.first())
    }

    @Test
    fun `default quota upgrade feature flag is false`() = runTest {
        assertFalse(repository.isQuotaUpgradeEnabled.first())
    }

    @Test
    fun `setQuotaUpgradeEnabled updates feature flag value`() = runTest {
        repository.setQuotaUpgradeEnabled(true)
        assertTrue(repository.isQuotaUpgradeEnabled.first())

        repository.setQuotaUpgradeEnabled(false)
        assertFalse(repository.isQuotaUpgradeEnabled.first())
    }
}
