package com.fridgewizard.app.testing

import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Bellek içi kullanıcı tercihi deposu. */
class FakeUserPreferencesRepository(
    initialLanguage: RecipeLanguage? = null,
    initialDietTags: Set<String> = emptySet(),
    initialAllergens: List<String> = emptyList(),
    initialCuisine: String? = null,
    initialShoppingGroupedByAisle: Boolean = true,
    initialThemeMode: ThemeMode = ThemeMode.SYSTEM,
    initialAisleOrderLearning: Boolean = false,
) : UserPreferencesRepository {

    /** Yazma hatası yolunu sürmek için; okuma akışları etkilenmez. */
    var failOnWrite: Boolean = false

    private val _language = MutableStateFlow(initialLanguage)
    private val _dietTags = MutableStateFlow(initialDietTags)
    private val _allergens = MutableStateFlow(initialAllergens)
    private val _cuisine = MutableStateFlow(initialCuisine)
    private val _shoppingGroupedByAisle = MutableStateFlow(initialShoppingGroupedByAisle)
    private val _themeMode = MutableStateFlow(initialThemeMode)
    private val _aisleOrderLearning = MutableStateFlow(initialAisleOrderLearning)

    override val preferredRecipeLanguage: Flow<RecipeLanguage?> = _language
    override val dietTags: Flow<Set<String>> = _dietTags
    override val allergens: Flow<List<String>> = _allergens
    override val preferredCuisine: Flow<String?> = _cuisine
    override val isShoppingGroupedByAisle: Flow<Boolean> = _shoppingGroupedByAisle
    override val themeMode: Flow<ThemeMode> = _themeMode
    override val isAisleOrderLearningEnabled: Flow<Boolean> = _aisleOrderLearning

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

    override suspend fun setShoppingGroupedByAisle(grouped: Boolean) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _shoppingGroupedByAisle.value = grouped
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _themeMode.value = mode
    }

    override suspend fun setAisleOrderLearningEnabled(enabled: Boolean) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _aisleOrderLearning.value = enabled
    }

    override suspend fun clear() {
        _language.value = null
        _dietTags.value = emptySet()
        _allergens.value = emptyList()
        _cuisine.value = null
        // Gerçek depoda anahtar silinince okuma `true`'ya döner; sahte de aynı
        // varsayılana dönmeli, yoksa "sıfırla" testi gerçekten olmayan bir
        // davranışı doğrular.
        _shoppingGroupedByAisle.value = true
        _themeMode.value = ThemeMode.SYSTEM
        _aisleOrderLearning.value = false
    }
}
