package com.fridgewizard.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class DataStoreUserPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesRepository {

    private val json = Json
    private val stringListSerializer = ListSerializer(String.serializer())

    override val preferredRecipeLanguage: Flow<RecipeLanguage?> =
        dataStore.data.map { preferences ->
            preferences[KEY_PREFERRED_RECIPE_LANGUAGE]?.let { code ->
                RecipeLanguage.entries.firstOrNull { it.code == code }
            }
        }

    override val dietTags: Flow<Set<String>> =
        dataStore.data.map { preferences ->
            preferences[KEY_DIET_TAGS] ?: emptySet()
        }

    // Alerjenler kullanıcının girdiği sırayı korur; bu nedenle Set yerine
    // JSON listesi olarak saklanır.
    override val allergens: Flow<List<String>> =
        dataStore.data.map { preferences ->
            preferences[KEY_ALLERGENS_JSON]?.let { stored ->
                runCatching { json.decodeFromString(stringListSerializer, stored) }.getOrNull()
            } ?: emptyList()
        }

    override val preferredCuisine: Flow<String?> =
        dataStore.data.map { preferences -> preferences[KEY_PREFERRED_CUISINE] }

    override suspend fun setPreferredRecipeLanguage(language: RecipeLanguage?) {
        dataStore.edit { preferences ->
            if (language == null) {
                preferences.remove(KEY_PREFERRED_RECIPE_LANGUAGE)
            } else {
                preferences[KEY_PREFERRED_RECIPE_LANGUAGE] = language.code
            }
        }
    }

    override suspend fun setDietTags(tags: Set<String>) {
        dataStore.edit { preferences ->
            if (tags.isEmpty()) {
                preferences.remove(KEY_DIET_TAGS)
            } else {
                preferences[KEY_DIET_TAGS] = tags
            }
        }
    }

    override suspend fun setAllergens(allergens: List<String>) {
        dataStore.edit { preferences ->
            if (allergens.isEmpty()) {
                preferences.remove(KEY_ALLERGENS_JSON)
            } else {
                preferences[KEY_ALLERGENS_JSON] = json.encodeToString(stringListSerializer, allergens)
            }
        }
    }

    override suspend fun setPreferredCuisine(cuisine: String?) {
        dataStore.edit { preferences ->
            if (cuisine.isNullOrBlank()) {
                preferences.remove(KEY_PREFERRED_CUISINE)
            } else {
                preferences[KEY_PREFERRED_CUISINE] = cuisine
            }
        }
    }

    // "Tüm verilerimi sil" akışı (issue #18): tüm anahtarları kaldırır; okuma
    // akışları böylece varsayılana (dil null, diyet/alerjen boş, mutfak null) döner.
    override suspend fun clear() {
        dataStore.edit { preferences -> preferences.clear() }
    }

    companion object {
        val KEY_PREFERRED_RECIPE_LANGUAGE = stringPreferencesKey("preferred_recipe_language")
        val KEY_DIET_TAGS = stringSetPreferencesKey("diet_tags")
        val KEY_ALLERGENS_JSON = stringPreferencesKey("allergens_json")
        val KEY_PREFERRED_CUISINE = stringPreferencesKey("preferred_cuisine")
    }
}
