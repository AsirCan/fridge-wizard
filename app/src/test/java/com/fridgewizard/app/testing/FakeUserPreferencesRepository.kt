package com.fridgewizard.app.testing

import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.shared.contract.RecipeRequestLimits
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
    initialDefaultServings: Int = UserPreferencesRepository.DEFAULT_SERVINGS,
    initialDefaultMaxTimeMinutes: Int? = UserPreferencesRepository.DEFAULT_MAX_TIME_MINUTES,
    initialPantrySeedNoticePending: Boolean = false,
    initialHasChosenDefaultServings: Boolean = false,
    initialKitchenReadinessLatchedSteps: Set<String> = emptySet(),
    initialKitchenReadinessCardDismissed: Boolean = false,
    initialSignInOfferShown: Boolean = false,
    initialDismissedUnsavedRecipeIds: Set<String> = emptySet(),
    initialBackupPromptDismissed: Boolean = false,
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
    private val _defaultServings = MutableStateFlow(initialDefaultServings)
    private val _defaultMaxTimeMinutes = MutableStateFlow(initialDefaultMaxTimeMinutes)
    private val _pantrySeedNoticePending = MutableStateFlow(initialPantrySeedNoticePending)
    private val _hasChosenDefaultServings = MutableStateFlow(initialHasChosenDefaultServings)
    private val _kitchenReadinessLatchedSteps =
        MutableStateFlow(initialKitchenReadinessLatchedSteps)
    private val _kitchenReadinessCardDismissed =
        MutableStateFlow(initialKitchenReadinessCardDismissed)
    private val _signInOfferShown = MutableStateFlow(initialSignInOfferShown)
    private val _dismissedUnsavedRecipeIds = MutableStateFlow(initialDismissedUnsavedRecipeIds)
    private val _isBackupPromptDismissed = MutableStateFlow(initialBackupPromptDismissed)

    override val preferredRecipeLanguage: Flow<RecipeLanguage?> = _language
    override val dietTags: Flow<Set<String>> = _dietTags
    override val allergens: Flow<List<String>> = _allergens
    override val preferredCuisine: Flow<String?> = _cuisine
    override val isShoppingGroupedByAisle: Flow<Boolean> = _shoppingGroupedByAisle
    override val themeMode: Flow<ThemeMode> = _themeMode
    override val isAisleOrderLearningEnabled: Flow<Boolean> = _aisleOrderLearning

    override val defaultServings: Flow<Int> = _defaultServings
    override val defaultMaxTimeMinutes: Flow<Int?> = _defaultMaxTimeMinutes
    override val isPantrySeedNoticePending: Flow<Boolean> = _pantrySeedNoticePending
    override val hasChosenDefaultServings: Flow<Boolean> = _hasChosenDefaultServings
    override val kitchenReadinessLatchedSteps: Flow<Set<String>> = _kitchenReadinessLatchedSteps
    override val isKitchenReadinessCardDismissed: Flow<Boolean> = _kitchenReadinessCardDismissed
    override val signInOfferShown: Flow<Boolean> = _signInOfferShown
    override val dismissedUnsavedRecipeIds: Flow<Set<String>> = _dismissedUnsavedRecipeIds
    override val isBackupPromptDismissed: Flow<Boolean> = _isBackupPromptDismissed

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

    override suspend fun setDefaultServings(servings: Int) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _defaultServings.value = servings.coerceIn(RecipeRequestLimits.SERVINGS_RANGE)
        // Gerçek depoda yazma anahtarı **oluşturur**; "seçildi" bilgisi bu
        // anahtarın varlığından okunur (issue #200).
        _hasChosenDefaultServings.value = true
    }

    override suspend fun setDefaultMaxTimeMinutes(minutes: Int?) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _defaultMaxTimeMinutes.value = minutes
    }

    override suspend fun setPantrySeedNoticePending(pending: Boolean) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _pantrySeedNoticePending.value = pending
    }

    override suspend fun latchKitchenReadinessSteps(steps: Set<String>) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        if (steps.isEmpty()) return
        // Gerçek depo gibi birleşim yazar; ikinci çağrı öncekini ezmez.
        _kitchenReadinessLatchedSteps.value = _kitchenReadinessLatchedSteps.value + steps
    }

    override suspend fun setKitchenReadinessCardDismissed(dismissed: Boolean) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _kitchenReadinessCardDismissed.value = dismissed
    }

    override suspend fun markSignInOfferShown() {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _signInOfferShown.value = true
    }

    override suspend fun dismissUnsavedRecipeNotice(recipeId: String) {
        if (failOnWrite) throw IOException("simulated persistence failure")
        if (recipeId.isBlank()) return
        _dismissedUnsavedRecipeIds.value = _dismissedUnsavedRecipeIds.value + recipeId
    }

    override suspend fun markBackupPromptDismissed() {
        if (failOnWrite) throw IOException("simulated persistence failure")
        _isBackupPromptDismissed.value = true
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
        _defaultServings.value = UserPreferencesRepository.DEFAULT_SERVINGS
        _defaultMaxTimeMinutes.value = UserPreferencesRepository.DEFAULT_MAX_TIME_MINUTES
        _pantrySeedNoticePending.value = false
        // Hazırlık durumu da sıfırlanır (issue #200): "seçildi" işareti
        // geri döner, mandal boşalır, kart yeniden görünür.
        _hasChosenDefaultServings.value = false
        _kitchenReadinessLatchedSteps.value = emptySet()
        _kitchenReadinessCardDismissed.value = false
        _signInOfferShown.value = false
        _dismissedUnsavedRecipeIds.value = emptySet()
        _isBackupPromptDismissed.value = false
    }
}
