package com.fridgewizard.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.fridgewizard.app.domain.repository.OnboardingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Tanıtım bayrağının DataStore uygulaması (issue #22).
 *
 * Anahtar bulunmadığında `false` döner: temiz kurulumda tanıtım gösterilir.
 * Tercihlerle aynı dosyada tutulur, bu nedenle toplu silmeden etkilenir
 * (bkz. [OnboardingRepository]).
 */
class DataStoreOnboardingRepository(
    private val dataStore: DataStore<Preferences>,
) : OnboardingRepository {

    override val hasCompletedOnboarding: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[KEY_ONBOARDING_COMPLETED] ?: DEFAULT_COMPLETED
        }

    override suspend fun setCompleted(completed: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_ONBOARDING_COMPLETED] = completed
        }
    }

    companion object {
        const val DEFAULT_COMPLETED = false
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }
}
