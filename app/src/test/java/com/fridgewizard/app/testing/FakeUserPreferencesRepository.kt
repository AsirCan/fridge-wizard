package com.fridgewizard.app.testing

import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Bellek içi kullanıcı tercihi deposu. */
class FakeUserPreferencesRepository(
    initialLanguage: RecipeLanguage? = null,
    initialDietTags: Set<String> = emptySet(),
    initialAllergens: List<String> = emptyList(),
    initialCuisine: String? = null,
) : UserPreferencesRepository {

    private val _language = MutableStateFlow(initialLanguage)
    private val _dietTags = MutableStateFlow(initialDietTags)
    private val _allergens = MutableStateFlow(initialAllergens)
    private val _cuisine = MutableStateFlow(initialCuisine)

    override val preferredRecipeLanguage: Flow<RecipeLanguage?> = _language
    override val dietTags: Flow<Set<String>> = _dietTags
    override val allergens: Flow<List<String>> = _allergens
    override val preferredCuisine: Flow<String?> = _cuisine

    override suspend fun setPreferredRecipeLanguage(language: RecipeLanguage?) {
        _language.value = language
    }

    override suspend fun setDietTags(tags: Set<String>) {
        _dietTags.value = tags
    }

    override suspend fun setAllergens(allergens: List<String>) {
        _allergens.value = allergens
    }

    override suspend fun setPreferredCuisine(cuisine: String?) {
        _cuisine.value = cuisine?.takeUnless { it.isBlank() }
    }

    override suspend fun clear() {
        _language.value = null
        _dietTags.value = emptySet()
        _allergens.value = emptyList()
        _cuisine.value = null
    }
}
