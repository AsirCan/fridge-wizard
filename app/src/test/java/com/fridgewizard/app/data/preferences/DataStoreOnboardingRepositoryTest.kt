package com.fridgewizard.app.data.preferences

import com.fridgewizard.app.testing.InMemoryPreferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataStoreOnboardingRepositoryTest {

    private val dataStore = InMemoryPreferencesDataStore()
    private val repository = DataStoreOnboardingRepository(dataStore)

    @Test
    fun `onboarding is not completed on a clean install`() = runTest {
        assertFalse(repository.hasCompletedOnboarding.first())
    }

    @Test
    fun `setCompleted persists the flag`() = runTest {
        repository.setCompleted(true)
        assertTrue(repository.hasCompletedOnboarding.first())

        repository.setCompleted(false)
        assertFalse(repository.hasCompletedOnboarding.first())
    }

    /**
     * Ürün sahibi kararı (31 Tem 2026): "tüm verilerimi sil" uygulamayı
     * fabrika ayarına döndürür, tanıtım da yeniden gösterilir. Bayrak
     * tercihlerle aynı DataStore dosyasında olduğu için bu davranış
     * [DataStoreUserPreferencesRepository.clear] üzerinden gelir — burada
     * bilinçli olduğu sabitlenir.
     */
    @Test
    fun `clearing all user preferences resets the onboarding flag`() = runTest {
        val preferences = DataStoreUserPreferencesRepository(dataStore)
        repository.setCompleted(true)

        preferences.clear()

        assertFalse(repository.hasCompletedOnboarding.first())
    }
}
