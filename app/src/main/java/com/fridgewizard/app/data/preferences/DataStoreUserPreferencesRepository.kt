package com.fridgewizard.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.shared.contract.RecipeRequestLimits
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

    // Tanınmayan bir anahtar `SYSTEM`'e düşer: saklanan değer eski bir
    // sürümden gelebilir ve o durumda sistem temasına uymak, uygulamayı
    // kullanıcının hiç seçmediği bir temaya kilitlemekten iyidir.
    override val themeMode: Flow<ThemeMode> =
        dataStore.data.map { preferences ->
            preferences[KEY_THEME_MODE]?.let { stored ->
                ThemeMode.entries.firstOrNull { it.storageKey == stored }
            } ?: ThemeMode.SYSTEM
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

    // Varsayılan seçildiğinde anahtar **silinir**, "system" yazılmaz: okuma
    // zaten anahtar yokken SYSTEM veriyor. Yazmak, kullanıcının varsayılana
    // dönmesini "bir tercih kaydetmek" hâline getirir ve `clear()` sonrası
    // davranışla ayrışırdı.
    // Varsayılan **kapalı** (issue #155): öğrenme, kullanıcının #154'te elle
    // kurduğu düzeni sessizce ezmemeli. Açmak kullanıcının kararı.
    override val isAisleOrderLearningEnabled: Flow<Boolean> =
        dataStore.data.map { preferences -> preferences[KEY_AISLE_ORDER_LEARNING] ?: false }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { preferences ->
            if (mode == ThemeMode.SYSTEM) {
                preferences.remove(KEY_THEME_MODE)
            } else {
                preferences[KEY_THEME_MODE] = mode.storageKey
            }
        }
    }

    override suspend fun setAisleOrderLearningEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[KEY_AISLE_ORDER_LEARNING] = enabled }
    }

    // ── Akıllı varsayılanlar (issue #199) ───────────────────────────────────

    // Anahtar yoksa tanıtımın sorusu hiç sorulmamış demektir; 2 porsiyon
    // makul bir başlangıçtır ve kullanıcıyı boş bir alanla baş başa bırakmaz.
    override val defaultServings: Flow<Int> =
        dataStore.data.map { preferences -> preferences[KEY_DEFAULT_SERVINGS] ?: UserPreferencesRepository.DEFAULT_SERVINGS }

    // "Süre sınırı yok" ile "henüz seçilmedi" aynı görünmemeli: ikisi de
    // dakika anahtarının yokluğuyla temsil edilseydi, 60dk+ seçimi okunduğunda
    // varsayılan 30'a dönerdi. Bu yüzden sınırsız seçimi ayrı bir işaretle
    // saklanır; dakika anahtarı yine silinir.
    override val defaultMaxTimeMinutes: Flow<Int?> =
        dataStore.data.map { preferences ->
            if (preferences[KEY_DEFAULT_MAX_TIME_UNLIMITED] == true) {
                null
            } else {
                preferences[KEY_DEFAULT_MAX_TIME_MINUTES] ?: UserPreferencesRepository.DEFAULT_MAX_TIME_MINUTES
            }
        }

    // Tanıtım kiler tohumunu yazmadıysa gösterilecek bir bilgi satırı yoktur;
    // bu yüzden varsayılan `false`.
    override val isPantrySeedNoticePending: Flow<Boolean> =
        dataStore.data.map { preferences -> preferences[KEY_PANTRY_SEED_NOTICE_PENDING] ?: false }

    // ── Mutfağın hazırlığı (issue #200) ──────────────────────────────────────

    // Varsayılan porsiyon okuması her zaman bir sayı verdiği için "seçildi"
    // bilgisi ancak anahtarın **varlığından** okunabilir. #199 öncesi
    // tanıtımı bitirmiş kullanıcıda anahtar yoktur → `false` ve kart porsiyon
    // adımını haklı olarak tamamlanmamış sayar.
    override val hasChosenDefaultServings: Flow<Boolean> =
        dataStore.data.map { preferences -> preferences.contains(KEY_DEFAULT_SERVINGS) }

    override val kitchenReadinessLatchedSteps: Flow<Set<String>> =
        dataStore.data.map { preferences -> preferences[KEY_KITCHEN_READINESS_LATCHED_STEPS] ?: emptySet() }

    override val isKitchenReadinessCardDismissed: Flow<Boolean> =
        dataStore.data.map { preferences -> preferences[KEY_KITCHEN_READINESS_CARD_DISMISSED] ?: false }

    // ── İlk kayıt sonrası giriş teklifi (issue #201) ─────────────────────────

    // Varsayılan `false`: kullanıcı henüz hiç tarif kaydetmeden teklif
    // gösterilmemiş demektir; gösterildiği anda `true` olarak mühürlenir.
    override val signInOfferShown: Flow<Boolean> =
        dataStore.data.map { preferences -> preferences[KEY_SIGN_IN_OFFER_SHOWN] ?: false }

    // ── Kayıptan kaçınma bildirim tercihleri (issue #203) ────────────────────

    override val dismissedUnsavedRecipeIds: Flow<Set<String>> =
        dataStore.data.map { preferences ->
            preferences[KEY_DISMISSED_UNSAVED_RECIPE_IDS] ?: emptySet()
        }

    override val isBackupPromptDismissed: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[KEY_BACKUP_PROMPT_DISMISSED] ?: false
        }

    override suspend fun setDefaultServings(servings: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_DEFAULT_SERVINGS] = servings.coerceIn(RecipeRequestLimits.SERVINGS_RANGE)
        }
    }

    override suspend fun setDefaultMaxTimeMinutes(minutes: Int?) {
        dataStore.edit { preferences ->
            if (minutes == null) {
                preferences.remove(KEY_DEFAULT_MAX_TIME_MINUTES)
                preferences[KEY_DEFAULT_MAX_TIME_UNLIMITED] = true
            } else {
                preferences[KEY_DEFAULT_MAX_TIME_MINUTES] = minutes
                preferences.remove(KEY_DEFAULT_MAX_TIME_UNLIMITED)
            }
        }
    }

    override suspend fun setPantrySeedNoticePending(pending: Boolean) {
        dataStore.edit { preferences -> preferences[KEY_PANTRY_SEED_NOTICE_PENDING] = pending }
    }

    /**
     * Birleşim tek `edit` bloğunda yazılır (issue #200): mevcut küme aynı
     * blokta okunur. Ayrı okuma + yazma olsaydı iki çağrı birbirinin adımını
     * ezebilirdi.
     *
     * Boş küme anahtar **oluşturmaz**: boş yazma, "mandal var" ile "mandal
     * yok" arasında gereksiz bir fark yaratırdı.
     */
    override suspend fun latchKitchenReadinessSteps(steps: Set<String>) {
        if (steps.isEmpty()) return
        dataStore.edit { preferences ->
            val existing = preferences[KEY_KITCHEN_READINESS_LATCHED_STEPS] ?: emptySet()
            preferences[KEY_KITCHEN_READINESS_LATCHED_STEPS] = existing + steps
        }
    }

    override suspend fun setKitchenReadinessCardDismissed(dismissed: Boolean) {
        dataStore.edit { preferences -> preferences[KEY_KITCHEN_READINESS_CARD_DISMISSED] = dismissed }
    }

    override suspend fun markSignInOfferShown() {
        dataStore.edit { preferences -> preferences[KEY_SIGN_IN_OFFER_SHOWN] = true }
    }

    override suspend fun dismissUnsavedRecipeNotice(recipeId: String) {
        if (recipeId.isBlank()) return
        dataStore.edit { preferences ->
            val existing = preferences[KEY_DISMISSED_UNSAVED_RECIPE_IDS] ?: emptySet()
            preferences[KEY_DISMISSED_UNSAVED_RECIPE_IDS] = existing + recipeId
        }
    }

    override suspend fun markBackupPromptDismissed() {
        dataStore.edit { preferences -> preferences[KEY_BACKUP_PROMPT_DISMISSED] = true }
    }

    // "Tüm verilerimi sil" akışı (issue #18): tüm anahtarları kaldırır; okuma
    // akışları böylece varsayılana (dil null, diyet/alerjen boş, mutfak null, tema SYSTEM,
    // gruplama açık, porsiyon 2, süre 30, bilgi satırı kapalı) döner.
    // `preferences.clear()` hazırlık mandalını ve kartın gizlenme tercihini de
    // siler (issue #200); ayrı bir adım gerekmez, çünkü aynı dosyadadır.
    override suspend fun clear() {
        dataStore.edit { preferences -> preferences.clear() }
    }

    companion object {
        val KEY_PREFERRED_RECIPE_LANGUAGE = stringPreferencesKey("preferred_recipe_language")
        val KEY_DIET_TAGS = stringSetPreferencesKey("diet_tags")
        val KEY_ALLERGENS_JSON = stringPreferencesKey("allergens_json")
        val KEY_PREFERRED_CUISINE = stringPreferencesKey("preferred_cuisine")
        val KEY_SHOPPING_GROUPED_BY_AISLE = booleanPreferencesKey("shopping_grouped_by_aisle")
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_AISLE_ORDER_LEARNING = booleanPreferencesKey("aisle_order_learning_enabled")
        val KEY_DEFAULT_SERVINGS = intPreferencesKey("default_servings")
        val KEY_DEFAULT_MAX_TIME_MINUTES = intPreferencesKey("default_max_time_minutes")
        val KEY_DEFAULT_MAX_TIME_UNLIMITED = booleanPreferencesKey("default_max_time_unlimited")
        val KEY_PANTRY_SEED_NOTICE_PENDING = booleanPreferencesKey("pantry_seed_notice_pending")
        val KEY_KITCHEN_READINESS_LATCHED_STEPS =
            stringSetPreferencesKey("kitchen_readiness_latched_steps")
        val KEY_KITCHEN_READINESS_CARD_DISMISSED =
            booleanPreferencesKey("kitchen_readiness_card_dismissed")
        val KEY_SIGN_IN_OFFER_SHOWN = booleanPreferencesKey("sign_in_offer_shown")
        val KEY_DISMISSED_UNSAVED_RECIPE_IDS =
            stringSetPreferencesKey("dismissed_unsaved_recipe_ids")
        val KEY_BACKUP_PROMPT_DISMISSED = booleanPreferencesKey("backup_prompt_dismissed")
    }
}
