package com.fridgewizard.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DataStoreUserPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesRepository {

    override val preferredRecipeLanguage: Flow<RecipeLanguage?> =
        dataStore.data.map { preferences ->
            preferences[KEY_PREFERRED_RECIPE_LANGUAGE]?.let { code ->
                RecipeLanguage.entries.firstOrNull { it.code == code }
            }
        }

    override suspend fun setPreferredRecipeLanguage(language: RecipeLanguage?) {
        dataStore.edit { preferences ->
            if (language == null) {
                preferences.remove(KEY_PREFERRED_RECIPE_LANGUAGE)
            } else {
                preferences[KEY_PREFERRED_RECIPE_LANGUAGE] = language.code
            }
        }
    }

    companion object {
        val KEY_PREFERRED_RECIPE_LANGUAGE = stringPreferencesKey("preferred_recipe_language")
    }
}
