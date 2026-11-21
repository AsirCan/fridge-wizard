package com.fridgewizard.app.presentation.settings

import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.app.core.model.RecipeRequest
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.domain.repository.AccountRepository
import com.fridgewizard.app.domain.repository.AisleOrderLearningRepository
import com.fridgewizard.app.domain.repository.FeatureFlagRepository
import com.fridgewizard.app.domain.repository.RecipeQuotaRepository
import com.fridgewizard.app.domain.usecase.ClearAllUserDataUseCase
import com.fridgewizard.app.domain.usecase.ObserveKitchenReadinessUseCase
import com.fridgewizard.app.presentation.account.GoogleSignInAvailability
import com.fridgewizard.app.presentation.common.AppLocaleApplier
import com.fridgewizard.app.presentation.mvi.MviViewModel
import com.fridgewizard.shared.contract.RecipeRequestLimits
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Dil (arayüz + tarif), tema, diyet ve alerjen tercihlerini DataStore üzerinden yönetir. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userPreferences: UserPreferencesRepository,
    private val dispatchers: DispatcherProvider,
    private val localeApplier: AppLocaleApplier,
    private val clearAllUserData: ClearAllUserDataUseCase,
    private val account: AccountRepository,
    private val aisleOrderLearning: AisleOrderLearningRepository,
    private val observeKitchenReadiness: ObserveKitchenReadinessUseCase,
    private val privacyPolicyUrlProvider: PrivacyPolicyUrlProvider,
    private val featureFlags: FeatureFlagRepository,
    private val quotaRepository: RecipeQuotaRepository,
    signInAvailability: GoogleSignInAvailability,
) : MviViewModel<SettingsUiState, SettingsAction, SettingsEffect>(
    SettingsUiState(isSignInAvailable = signInAvailability()),
) {

    /** Ayarlar ekranını besleyen tek tercih anlık görüntüsü. */
    private data class PreferencesSnapshot(
        val language: RecipeLanguage?,
        val themeMode: ThemeMode,
        val aisleOrderLearning: Boolean,
        val dietTags: Set<String>,
        val allergens: List<String>,
        val cuisine: String?,
        val defaultServings: Int,
        val defaultMaxTimeMinutes: Int?,
    )

    init {
        // Adres derleme zamanında sabit; akış içinde değişmiyor, bir kez okunuyor.
        setState { copy(privacyPolicyUrl = privacyPolicyUrlProvider.url()) }

        viewModelScope.launch(dispatchers.io) {
            // İç içe `combine`: `kotlinx.coroutines` yalnız beş akışa kadar
            // tipli aşırı yükleme sunuyor, altıncıda `Array<Any?>` alan vararg
            // sürümüne düşüyor ve tipler kayboluyor. Görünüm tercihleri
            // (dil + tema + öğrenme) tek bir demette toplanıp dışta dörde
            // indiriliyor; gruplama anlamlı, çünkü üçü de "ekran nasıl
            // görünsün" sorusunun cevabı.
            val appearance = combine(
                userPreferences.preferredRecipeLanguage,
                userPreferences.themeMode,
                userPreferences.isAisleOrderLearningEnabled,
            ) { language, themeMode, learning -> Triple(language, themeMode, learning) }

            // Mutfak varsayılanları (issue #199) kendi demetinde: ikisi de
            // "yeni tarif isteği nasıl başlasın" sorusunun cevabı ve tanıtımda
            // birlikte soruluyor. Dış `combine` böylece beş akışta kalır;
            // altıncıda tipli aşırı yükleme bittiği için ayrı gruplandı.
            val kitchenDefaults = combine(
                userPreferences.defaultServings,
                userPreferences.defaultMaxTimeMinutes,
            ) { servings, maxTimeMinutes -> servings to maxTimeMinutes }

            combine(
                appearance,
                kitchenDefaults,
                userPreferences.dietTags,
                userPreferences.allergens,
                userPreferences.preferredCuisine,
            ) { (language, themeMode, learning), (servings, maxTimeMinutes), dietTags, allergens, cuisine ->
                PreferencesSnapshot(
                    language = language,
                    themeMode = themeMode,
                    aisleOrderLearning = learning,
                    dietTags = dietTags,
                    allergens = allergens,
                    cuisine = cuisine,
                    defaultServings = servings,
                    defaultMaxTimeMinutes = maxTimeMinutes,
                )
            }.collect { snapshot ->
                setState {
                    copy(
                        isLoading = false,
                        preferredLanguage = snapshot.language,
                        dietTags = snapshot.dietTags,
                        allergens = snapshot.allergens,
                        isAllergenLimitReached = snapshot.allergens.size >= RecipeRequestLimits.MAX_ALLERGENS,
                        preferredCuisine = snapshot.cuisine,
                        themeMode = snapshot.themeMode,
                        isAisleOrderLearningEnabled = snapshot.aisleOrderLearning,
                        defaultServings = snapshot.defaultServings,
                        defaultMaxTimeMinutes = snapshot.defaultMaxTimeMinutes,
                    )
                }
            }
        }

        // Hesap oturumu ayrı bir akış (issue #103): tercihlerle `combine`
        // edilmiyor çünkü ayrı bir DataStore dosyasından geliyor ve
        // `PreferencesSnapshot`'a karışması iki kaynağı tek isimde birleştirip
        // okunabilirliği düşürürdü.
        viewModelScope.launch(dispatchers.io) {
            account.session.collect { session ->
                setState { copy(accountEmail = session?.email) }
            }
        }

        // Hazırlık kartı yalnız kapatılmışsa ve hazırlık %100 değilse geri
        // getirilebilir (issue #200); akış hata verirse düğme gizli kalır.
        viewModelScope.launch(dispatchers.main) {
            combine(
                observeKitchenReadiness(),
                userPreferences.isKitchenReadinessCardDismissed,
            ) { readiness, dismissed ->
                dismissed && !readiness.isComplete
            }
                .flowOn(dispatchers.io)
                .catch { emit(false) }
                .collect { canRestore ->
                    setState { copy(isRestoreKitchenReadinessVisible = canRestore) }
                }
        }

        // Kota bayrağı kapalıyken kota akışına hiç abone olunmaz (issue #204).
        viewModelScope.launch(dispatchers.io) {
            featureFlags.isQuotaUpgradeEnabled
                .catch { emit(false) }
                .flatMapLatest { enabled ->
                    if (enabled) {
                        quotaRepository.quota.catch { emit(null) }
                    } else {
                        flowOf(null)
                    }
                }
                .collect { quota ->
                    setState { copy(quota = quota) }
                }
        }
    }

    override fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SetPreferredLanguage -> setLanguage(action.language)
            is SettingsAction.ToggleDietTag -> toggleDietTag(action.tag)
            is SettingsAction.UpdateAllergenDraft -> setState {
                copy(allergenDraft = action.value.take(RecipeRequestLimits.MAX_PREFERENCE_LENGTH))
            }
            SettingsAction.AddAllergen -> addAllergen()
            is SettingsAction.RemoveAllergen -> removeAllergen(action.allergen)
            is SettingsAction.SetPreferredCuisine -> setCuisine(action.cuisine)
            is SettingsAction.SetThemeMode -> setThemeMode(action.mode)
            is SettingsAction.SetAisleOrderLearning -> viewModelScope.launch(dispatchers.io) {
                userPreferences.setAisleOrderLearningEnabled(action.enabled)
            }
            SettingsAction.ResetAisleOrderLearning -> viewModelScope.launch(dispatchers.io) {
                aisleOrderLearning.reset()
            }
            is SettingsAction.SetDefaultServings -> viewModelScope.launch(dispatchers.io) {
                // Durum tercihten akışla döner (tema ile aynı ilke): yazma
                // düşerse ekran da değişmez, kullanıcıya olmayan bir seçim
                // gösterilmez.
                userPreferences.setDefaultServings(action.servings)
            }
            is SettingsAction.SetDefaultMaxTime -> viewModelScope.launch(dispatchers.io) {
                userPreferences.setDefaultMaxTimeMinutes(action.minutes)
            }
            SettingsAction.RestoreKitchenReadinessCard -> launchCatching(dispatchers.io) {
                userPreferences.setKitchenReadinessCardDismissed(false)
            }
            SettingsAction.RequestClearAllData -> setState { copy(isClearDataDialogVisible = true) }
            SettingsAction.DismissClearDataDialog -> setState { copy(isClearDataDialogVisible = false) }
            SettingsAction.ConfirmClearAllData -> clearAllData()
        }
    }

    private fun clearAllData() {
        // Çift dokunmaya karşı: silme sürerken yeni istek yok sayılır.
        if (state.value.isClearingData) return
        setState { copy(isClearingData = true) }
        viewModelScope.launch(dispatchers.io) {
            val result = runCatching { clearAllUserData() }
            // Diğer tercih akışları combine ile durumu zaten sıfırlar; burada
            // yalnız diyalog/ilerleme durumu ve tek seferlik etki yönetilir.
            setState { copy(isClearingData = false, isClearDataDialogVisible = false) }
            sendEffect(
                if (result.isSuccess) SettingsEffect.UserDataCleared else SettingsEffect.ClearDataFailed,
            )
        }
    }

    private fun setLanguage(language: RecipeLanguage?) {
        viewModelScope.launch(dispatchers.io) {
            userPreferences.setPreferredRecipeLanguage(language)
            // Arayüz dili de aynı seçimi izler; setApplicationLocales aktiviteyi
            // yeniden oluşturduğu için ana thread'de çağrılır.
            withContext(dispatchers.main) {
                localeApplier.apply(language)
            }
        }
    }

    private fun toggleDietTag(tag: String) {
        val current = state.value.dietTags
        val updated = if (tag in current) current - tag else current + tag
        viewModelScope.launch(dispatchers.io) {
            userPreferences.setDietTags(updated)
        }
    }

    private fun addAllergen() {
        val draft = state.value.allergenDraft.trim()
        if (draft.isEmpty()) return
        val current = state.value.allergens
        if (current.size >= RecipeRequestLimits.MAX_ALLERGENS) {
            setState { copy(isAllergenLimitReached = true) }
            return
        }
        // Mükerrer girişler büyük/küçük harf duyarsız yok sayılır; taslak temizlenir.
        setState { copy(allergenDraft = "") }
        if (current.any { it.equals(draft, ignoreCase = true) }) return
        viewModelScope.launch(dispatchers.io) {
            userPreferences.setAllergens(current + draft)
        }
    }

    private fun removeAllergen(allergen: String) {
        viewModelScope.launch(dispatchers.io) {
            userPreferences.setAllergens(state.value.allergens - allergen)
        }
    }

    // Durum tercihten **akışla** döner, burada elle yazılmaz: tek doğruluk
    // kaynağı DataStore kalsın (alışveriş gruplamasıyla aynı ilke).
    private fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch(dispatchers.io) {
            userPreferences.setThemeMode(mode)
        }
    }

    private fun setCuisine(cuisine: String?) {
        viewModelScope.launch(dispatchers.io) {
            userPreferences.setPreferredCuisine(cuisine)
        }
    }
}
