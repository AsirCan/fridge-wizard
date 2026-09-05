package com.fridgewizard.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.fridgewizard.app.core.model.RecipeLanguage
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

    // Anahtar yoksa `true`: gruplama varsayılan görünümdür (issue #151). Bu,
    // `clear()` sonrası da doğru davranışı verir — "sıfırla" özelliği kapatmaz.
    override val isShoppingGroupedByAisle: Flow<Boolean> =
        dataStore.data.map { preferences -> preferences[KEY_SHOPPING_GROUPED_BY_AISLE] ?: true }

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

    override suspend fun setShoppingGroupedByAisle(grouped: Boolean) {
        dataStore.edit { preferences -> preferences[KEY_SHOPPING_GROUPED_BY_AISLE] = grouped }
    }

    // "Tüm verilerimi sil" akışı (issue #18): tüm anahtarları kaldırır; okuma
    // akışları böylece varsayılana (dil null, diyet/alerjen boş, mutfak null,
    // gruplama açık) döner.
    override suspend fun clear() {
        dataStore.edit { preferences -> preferences.clear() }
    }

    companion object {
        val KEY_PREFERRED_RECIPE_LANGUAGE = stringPreferencesKey("preferred_recipe_language")
        val KEY_DIET_TAGS = stringSetPreferencesKey("diet_tags")
        val KEY_ALLERGENS_JSON = stringPreferencesKey("allergens_json")
        val KEY_PREFERRED_CUISINE = stringPreferencesKey("preferred_cuisine")
        val KEY_SHOPPING_GROUPED_BY_AISLE = booleanPreferencesKey("shopping_grouped_by_aisle")
    }
}
