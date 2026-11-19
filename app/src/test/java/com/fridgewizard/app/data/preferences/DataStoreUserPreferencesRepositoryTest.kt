package com.fridgewizard.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.shared.contract.RecipeRequestLimits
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

    // ── Tema tercihi ────────────────────────────────────────────────────────

    @Test
    fun `theme mode defaults to system`() = runTest {
        assertEquals(ThemeMode.SYSTEM, repository.themeMode.first())
    }

    @Test
    fun `theme mode round trips`() = runTest {
        repository.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, repository.themeMode.first())

        repository.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, repository.themeMode.first())
    }

    /**
     * Varsayılan seçildiğinde anahtar **silinir**, "system" yazılmaz: okuma
     * zaten anahtar yokken SYSTEM veriyor ve iki yol tek davranışta buluşuyor.
     */
    @Test
    fun `choosing system removes the stored key`() = runTest {
        val dataStore = InMemoryDataStore()
        val repo = DataStoreUserPreferencesRepository(dataStore)
        repo.setThemeMode(ThemeMode.DARK)

        repo.setThemeMode(ThemeMode.SYSTEM)

        assertEquals(ThemeMode.SYSTEM, repo.themeMode.first())
        assertNull(
            "SYSTEM tercihinde anahtar saklanmamalı",
            dataStore.data.first()[DataStoreUserPreferencesRepository.KEY_THEME_MODE],
        )
    }

    /** Tanınmayan saklı değer tahmin edilmez; sistem temasına düşer. */
    @Test
    fun `unknown stored theme falls back to system`() = runTest {
        val dataStore = InMemoryDataStore()
        val repo = DataStoreUserPreferencesRepository(dataStore)
        dataStore.updateData { prefs ->
            val mutable = prefs.toMutablePreferences()
            mutable[DataStoreUserPreferencesRepository.KEY_THEME_MODE] = "solarized"
            mutable
        }

        assertEquals(ThemeMode.SYSTEM, repo.themeMode.first())
    }

    @Test
    fun `clear resets theme to system`() = runTest {
        repository.setThemeMode(ThemeMode.DARK)

        repository.clear()

        assertEquals(ThemeMode.SYSTEM, repository.themeMode.first())
    }

    // ── Öğrenilen alışveriş sırası (issue #155) ─────────────────────────────

    /**
     * "Tüm verilerimi sil" akışı (#18, #106) öğrenilen sırayı da **siler**.
     *
     * Bu, tasarımın bel bağladığı davranış: öğrenme verisi tercihlerle aynı
     * DataStore dosyasında tutuluyor ve `clear()` tüm anahtarları kaldırıyor.
     * İki depo ayrı olsaydı silme akışına elle eklenmesi gerekirdi ve
     * eklenmesi unutulabilirdi — kilerde tam olarak bu olmuştu (TEST_LOG,
     * 30 Ağustos 2026). Test o bağı **kapıya** bağlıyor: biri veriyi ayrı bir
     * dosyaya taşırsa burası kırmızıya döner.
     */
    @Test
    fun `clear also wipes learned shopping order`() = runTest {
        val dataStore = InMemoryDataStore()
        val preferences = DataStoreUserPreferencesRepository(dataStore)
        val learning = DataStoreAisleOrderLearningRepository(dataStore)

        learning.recordCheck("PRODUCE", atEpochMillis = 1_000L)
        learning.recordCheck("BAKERY", atEpochMillis = 2_000L)
        assertEquals(1, learning.observeTrips().first().size)

        preferences.clear()

        assertEquals(emptyList<Any>(), learning.observeTrips().first())
    }

    @Test
    fun `aisle order learning defaults to off and round trips`() = runTest {
        assertEquals(false, repository.isAisleOrderLearningEnabled.first())

        repository.setAisleOrderLearningEnabled(true)
        assertEquals(true, repository.isAisleOrderLearningEnabled.first())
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

    // ── Akıllı varsayılanlar (issue #199) ───────────────────────────────────

    @Test
    fun `akıllı varsayılanlar 2 porsiyon, 30 dakika ve kapalı bilgi satırıdır`() = runTest {
        assertEquals(2, repository.defaultServings.first())
        assertEquals(30, repository.defaultMaxTimeMinutes.first())
        assertEquals(false, repository.isPantrySeedNoticePending.first())
    }

    @Test
    fun `akıllı varsayılanlar yazılıp okunur`() = runTest {
        repository.setDefaultServings(5)
        repository.setDefaultMaxTimeMinutes(45)
        repository.setPantrySeedNoticePending(true)

        assertEquals(5, repository.defaultServings.first())
        assertEquals(45, repository.defaultMaxTimeMinutes.first())
        assertEquals(true, repository.isPantrySeedNoticePending.first())
    }

    /**
     * "60dk+" seçimi `null` yazar ve dakika anahtarını **siler**; okuma yine
     * `null` dönmelidir, varsayılan 30'a değil. Ayrı işaret anahtarı bu iki
     * durumu ayırır.
     */
    @Test
    fun `süre sınırı yok seçimi null olarak saklanır ve anahtar silinir`() = runTest {
        val dataStore = InMemoryDataStore()
        val repo = DataStoreUserPreferencesRepository(dataStore)
        repo.setDefaultMaxTimeMinutes(60)

        repo.setDefaultMaxTimeMinutes(null)

        assertNull(repo.defaultMaxTimeMinutes.first())
        assertNull(
            "Süre sınırı yok seçiminde dakika anahtarı saklanmamalı",
            dataStore.data.first()[DataStoreUserPreferencesRepository.KEY_DEFAULT_MAX_TIME_MINUTES],
        )
    }

    @Test
    fun `porsiyon aralık dışı değeri sınırlar`() = runTest {
        repository.setDefaultServings(0)
        assertEquals(RecipeRequestLimits.SERVINGS_RANGE.first, repository.defaultServings.first())

        repository.setDefaultServings(99)
        assertEquals(RecipeRequestLimits.SERVINGS_RANGE.last, repository.defaultServings.first())
    }

    @Test
    fun `clear akıllı varsayılanları da sıfırlar`() = runTest {
        repository.setDefaultServings(8)
        repository.setDefaultMaxTimeMinutes(null)
        repository.setPantrySeedNoticePending(true)

        repository.clear()

        assertEquals(2, repository.defaultServings.first())
        assertEquals(30, repository.defaultMaxTimeMinutes.first())
        assertEquals(false, repository.isPantrySeedNoticePending.first())
    }

    // ── Mutfağın hazırlığı (issue #200) ─────────────────────────────────────

    /**
     * Porsiyon okuması her zaman bir sayı verdiği için "seçildi" bilgisi
     * anahtarın **varlığından** okunur. #199 öncesi tanıtımı bitirmiş
     * kullanıcıda anahtar yoktur; varsayılan değeri okumak onu "seçti"
     * saymaz.
     */
    @Test
    fun `porsiyon secilmeden once secildi false, yazinca true`() = runTest {
        assertEquals(false, repository.hasChosenDefaultServings.first())

        repository.setDefaultServings(4)

        assertEquals(true, repository.hasChosenDefaultServings.first())
    }

    @Test
    fun `mandal mevcut kumeyle birlesim yazar`() = runTest {
        repository.latchKitchenReadinessSteps(setOf("ONBOARDING", "PANTRY"))

        repository.latchKitchenReadinessSteps(setOf("PANTRY", "FIRST_RECIPE"))

        assertEquals(
            setOf("ONBOARDING", "PANTRY", "FIRST_RECIPE"),
            repository.kitchenReadinessLatchedSteps.first(),
        )
    }

    @Test
    fun `kartin gizlenme tercihi kalicidir`() = runTest {
        assertEquals(false, repository.isKitchenReadinessCardDismissed.first())

        repository.setKitchenReadinessCardDismissed(true)

        assertEquals(true, repository.isKitchenReadinessCardDismissed.first())
    }

    @Test
    fun `clear hazirlik durumunu da sifirlar`() = runTest {
        repository.setDefaultServings(6)
        repository.latchKitchenReadinessSteps(setOf("ONBOARDING", "COOKING_MODE"))
        repository.setKitchenReadinessCardDismissed(true)

        repository.clear()

        assertEquals(false, repository.hasChosenDefaultServings.first())
        assertEquals(emptySet<String>(), repository.kitchenReadinessLatchedSteps.first())
        assertEquals(false, repository.isKitchenReadinessCardDismissed.first())
    }

    // ── İlk kayıt sonrası giriş teklifi (issue #201) ────────────────────────

    @Test
    fun `giris teklifi bayragi baslangicta false, isaretlenince true, clear ile sifirlanir`() = runTest {
        assertEquals(false, repository.signInOfferShown.first())

        repository.markSignInOfferShown()
        assertEquals(true, repository.signInOfferShown.first())

        repository.clear()
        assertEquals(false, repository.signInOfferShown.first())
    }

    // ── Kayıptan kaçınma bildirim tercihleri (issue #203) ────────────────────

    @Test
    fun `kayıtsız tarif reddi tarife ozeldir, yeniden olusturulan depoda kalicidir ve clear ile sifirlanir`() = runTest {
        val dataStore = InMemoryDataStore()
        val firstRepo = DataStoreUserPreferencesRepository(dataStore)
        assertEquals(emptySet<String>(), firstRepo.dismissedUnsavedRecipeIds.first())

        firstRepo.dismissUnsavedRecipeNotice("rcp-1")
        firstRepo.dismissUnsavedRecipeNotice("   ")

        // Uygulama yeniden açıldığında aynı DataStore üzerinden yeni örnek okur.
        val recreatedRepo = DataStoreUserPreferencesRepository(dataStore)
        assertEquals(setOf("rcp-1"), recreatedRepo.dismissedUnsavedRecipeIds.first())

        recreatedRepo.clear()
        assertEquals(emptySet<String>(), recreatedRepo.dismissedUnsavedRecipeIds.first())
    }

    @Test
    fun `yedekleme teklifi reddi yeniden olusturulan depoda kalicidir ve clear ile sifirlanir`() = runTest {
        val dataStore = InMemoryDataStore()
        val firstRepo = DataStoreUserPreferencesRepository(dataStore)
        assertEquals(false, firstRepo.isBackupPromptDismissed.first())

        firstRepo.markBackupPromptDismissed()

        val recreatedRepo = DataStoreUserPreferencesRepository(dataStore)
        assertEquals(true, recreatedRepo.isBackupPromptDismissed.first())

        recreatedRepo.clear()
        assertEquals(false, recreatedRepo.isBackupPromptDismissed.first())
    }
}
