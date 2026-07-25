package com.fridgewizard.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.fridgewizard.app.domain.model.RecipeLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Bellek içi fake DataStore ile anahtar/eşleme mantığı test edilir.
 * (Gerçek dosya tabanlı FileStorage, Windows'ta var olan dosyanın üzerine
 * rename yapamadığı için JVM testlerinde güvenilir değildir; DAO benzeri
 * gerçek G/Ç davranışı cihaz testlerinin konusudur.)
 */
class DataStoreUserPreferencesRepositoryTest {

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

    private val repository = DataStoreUserPreferencesRepository(InMemoryDataStore())

    @Test
    fun `default preference is null (device language)`() = runTest {
        assertNull(repository.preferredRecipeLanguage.first())
    }

    @Test
    fun `set and read preferred language`() = runTest {
        repository.setPreferredRecipeLanguage(RecipeLanguage.TURKISH)
        assertEquals(RecipeLanguage.TURKISH, repository.preferredRecipeLanguage.first())
    }

    @Test
    fun `clearing preference returns to null`() = runTest {
        repository.setPreferredRecipeLanguage(RecipeLanguage.ENGLISH)
        assertEquals(RecipeLanguage.ENGLISH, repository.preferredRecipeLanguage.first())
        repository.setPreferredRecipeLanguage(null)
        assertNull(repository.preferredRecipeLanguage.first())
    }

    @Test
    fun `diet tags and allergens default to empty`() = runTest {
        assertEquals(emptySet<String>(), repository.dietTags.first())
        assertEquals(emptyList<String>(), repository.allergens.first())
    }

    @Test
    fun `diet tags and allergens roundtrip preserving allergen order`() = runTest {
        repository.setDietTags(setOf("vegetarian", "gluten-free"))
        repository.setAllergens(listOf("fındık", "süt", "yumurta"))

        assertEquals(setOf("vegetarian", "gluten-free"), repository.dietTags.first())
        assertEquals(listOf("fındık", "süt", "yumurta"), repository.allergens.first())
    }

    @Test
    fun `cuisine defaults to null and roundtrips, blank clears it`() = runTest {
        assertNull(repository.preferredCuisine.first())

        repository.setPreferredCuisine("italian")
        assertEquals("italian", repository.preferredCuisine.first())

        repository.setPreferredCuisine("  ")
        assertNull(repository.preferredCuisine.first())
    }

    @Test
    fun `clear resets all preferences to defaults`() = runTest {
        repository.setPreferredRecipeLanguage(RecipeLanguage.TURKISH)
        repository.setDietTags(setOf("vegetarian"))
        repository.setAllergens(listOf("fındık", "süt"))
        repository.setPreferredCuisine("turkish")

        repository.clear()

        assertNull(repository.preferredRecipeLanguage.first())
        assertEquals(emptySet<String>(), repository.dietTags.first())
        assertEquals(emptyList<String>(), repository.allergens.first())
        assertNull(repository.preferredCuisine.first())
    }

    @Test
    fun `unknown stored code is treated as null`() = runTest {
        val dataStore = InMemoryDataStore()
        val repo = DataStoreUserPreferencesRepository(dataStore)
        dataStore.updateData { prefs ->
            val mutable = prefs.toMutablePreferences()
            mutable[DataStoreUserPreferencesRepository.KEY_PREFERRED_RECIPE_LANGUAGE] = "klingon"
            mutable
        }
        assertNull(repo.preferredRecipeLanguage.first())
    }
}
