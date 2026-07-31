package com.fridgewizard.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataStoreFeatureFlagRepositoryTest {

    private class InMemoryDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        private val mutex = Mutex()

        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock {
                val updated = transform(state.value)
                state.value = updated
                updated
            }
    }

    private val repository = DataStoreFeatureFlagRepository(InMemoryDataStore())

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
}
