package com.fridgewizard.app.presentation.settings

import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.model.DietTags
import com.fridgewizard.app.core.model.KitchenReadinessStep
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeRequest
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.app.data.session.InMemoryRecipeSessionRepository
import com.fridgewizard.app.domain.model.RecipeQuota
import com.fridgewizard.app.domain.usecase.ClearAllUserDataUseCase
import com.fridgewizard.app.domain.usecase.ObserveKitchenReadinessUseCase
import com.fridgewizard.app.presentation.common.AppLocaleApplier
import com.fridgewizard.app.testing.FakeAccountRepository
import com.fridgewizard.app.testing.FakeAisleOrderLearningRepository
import com.fridgewizard.app.testing.FakeFeatureFlagRepository
import com.fridgewizard.app.testing.FakeOnboardingRepository
import com.fridgewizard.app.testing.FakeRecipeHistoryRepository
import com.fridgewizard.app.testing.FakeRecipeQuotaRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
import com.fridgewizard.app.testing.FakePantryRepository
import com.fridgewizard.app.testing.FakeShoppingListRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.sampleRecipe
import com.fridgewizard.shared.contract.RecipeRequestLimits
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SettingsViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    /** Uygulanan arayüz dillerini kaydeder; null = cihaz dili seçimi. */
    private class RecordingLocaleApplier : AppLocaleApplier {
        val applied = mutableListOf<RecipeLanguage?>()
        override fun apply(language: RecipeLanguage?) {
            applied += language
        }
    }

    private val testDispatcher = StandardTestDispatcher()
    private val localeApplier = RecordingLocaleApplier()
    private val savedRepo = FakeSavedRecipeRepository()
    private val historyRepo = FakeRecipeHistoryRepository()
    private val shoppingRepo = FakeShoppingListRepository()
    private val pantryRepo = FakePantryRepository()
    private val accountRepo = FakeAccountRepository()
    private val learningRepo = FakeAisleOrderLearningRepository()
    private val onboardingRepo = FakeOnboardingRepository()
    private val featureFlags = FakeFeatureFlagRepository()
    private val quotaRepository = FakeRecipeQuotaRepository()

    /**
     * Adres derleme zamanından geliyor; testte değiştirilebilir olması
     * "yapılandırılmadı" hâlinin de denetlenebilmesi için (issue #9).
     */
    private var privacyPolicyUrl: String? = "https://ornek.test/gizlilik"

    /** Derleme zamanı giriş uygunluğu; Ayarlar'da Hesap bölümünü yönetir (issue #230). */
    private var isSignInAvailable: Boolean = true

    private fun createViewModel(repository: FakeUserPreferencesRepository) = SettingsViewModel(
        userPreferences = repository,
        dispatchers = TestDispatcherProvider(testDispatcher),
        localeApplier = localeApplier,
        // Aynı tercih deposu örneği use-case'e verilir; böylece silme sonrası
        // combine akışı VM durumunu gerçek uygulamadaki gibi sıfırlar.
        clearAllUserData = ClearAllUserDataUseCase(
            savedRepo,
            historyRepo,
            shoppingRepo,
            pantryRepo,
            repository,
            InMemoryRecipeSessionRepository(),
            accountRepo,
        ),
        account = accountRepo,
        aisleOrderLearning = learningRepo,
        observeKitchenReadiness = ObserveKitchenReadinessUseCase(
            onboardingRepository = onboardingRepo,
            pantryRepository = pantryRepo,
            userPreferencesRepository = repository,
            recipeHistoryRepository = historyRepo,
            savedRecipeRepository = savedRepo,
            shoppingListRepository = shoppingRepo,
        ),
        privacyPolicyUrlProvider = { privacyPolicyUrl },
        featureFlags = featureFlags,
        quotaRepository = quotaRepository,
        signInAvailability = { isSignInAvailable },
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state reflects stored preference`() = runTest(testDispatcher) {
        val viewModel = createViewModel(FakeUserPreferencesRepository(RecipeLanguage.ENGLISH))
        assertTrue(viewModel.state.value.isLoading)

        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(RecipeLanguage.ENGLISH, state.preferredLanguage)
    }

    @Test
    fun `no stored preference maps to device default`() = runTest(testDispatcher) {
        val viewModel = createViewModel(FakeUserPreferencesRepository())
        advanceUntilIdle()

        assertNull(viewModel.state.value.preferredLanguage)
    }

    @Test
    fun `selecting a language persists and updates state`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.SetPreferredLanguage(RecipeLanguage.TURKISH))
        advanceUntilIdle()

        assertEquals(RecipeLanguage.TURKISH, viewModel.state.value.preferredLanguage)
        assertEquals(RecipeLanguage.TURKISH, repository.preferredRecipeLanguage.first())
        assertEquals(listOf<RecipeLanguage?>(RecipeLanguage.TURKISH), localeApplier.applied)
    }

    @Test
    fun `selecting device default clears the stored preference`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository(RecipeLanguage.ENGLISH)
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.SetPreferredLanguage(null))
        advanceUntilIdle()

        assertNull(viewModel.state.value.preferredLanguage)
        assertNull(repository.preferredRecipeLanguage.first())
        assertEquals(listOf<RecipeLanguage?>(null), localeApplier.applied)
    }

    @Test
    fun `diet tag toggles on and off and persists`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.ToggleDietTag(DietTags.VEGETARIAN))
        advanceUntilIdle()
        assertEquals(setOf(DietTags.VEGETARIAN), viewModel.state.value.dietTags)
        assertEquals(setOf(DietTags.VEGETARIAN), repository.dietTags.first())

        viewModel.onAction(SettingsAction.ToggleDietTag(DietTags.VEGETARIAN))
        advanceUntilIdle()
        assertTrue(viewModel.state.value.dietTags.isEmpty())
        assertTrue(repository.dietTags.first().isEmpty())
    }

    @Test
    fun `allergen is added trimmed and duplicates are ignored case-insensitively`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.UpdateAllergenDraft("  Fındık  "))
        viewModel.onAction(SettingsAction.AddAllergen)
        advanceUntilIdle()
        assertEquals(listOf("Fındık"), repository.allergens.first())
        assertEquals("", viewModel.state.value.allergenDraft)

        viewModel.onAction(SettingsAction.UpdateAllergenDraft("fındık"))
        viewModel.onAction(SettingsAction.AddAllergen)
        advanceUntilIdle()
        assertEquals(listOf("Fındık"), repository.allergens.first())
    }

    @Test
    fun `blank allergen draft is ignored`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.UpdateAllergenDraft("   "))
        viewModel.onAction(SettingsAction.AddAllergen)
        advanceUntilIdle()

        assertTrue(repository.allergens.first().isEmpty())
    }

    @Test
    fun `allergen list is capped at the contract limit`() = runTest(testDispatcher) {
        val initial = (1..RecipeRequestLimits.MAX_ALLERGENS).map { "alerjen$it" }
        val repository = FakeUserPreferencesRepository(initialAllergens = initial)
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.UpdateAllergenDraft("fazla"))
        viewModel.onAction(SettingsAction.AddAllergen)
        advanceUntilIdle()

        assertEquals(initial, repository.allergens.first())
        assertTrue(viewModel.state.value.isAllergenLimitReached)
    }

    @Test
    fun `allergen can be removed`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository(initialAllergens = listOf("fındık", "süt"))
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.RemoveAllergen("fındık"))
        advanceUntilIdle()

        assertEquals(listOf("süt"), repository.allergens.first())
    }

    // ---- Mutfak tercihi (issue #23) ----

    @Test
    fun `initial state reflects stored cuisine preference`() = runTest(testDispatcher) {
        val viewModel = createViewModel(FakeUserPreferencesRepository(initialCuisine = "italian"))
        advanceUntilIdle()

        assertEquals("italian", viewModel.state.value.preferredCuisine)
    }

    @Test
    fun `selecting a cuisine persists and updates state`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.SetPreferredCuisine("mediterranean"))
        advanceUntilIdle()

        assertEquals("mediterranean", viewModel.state.value.preferredCuisine)
        assertEquals("mediterranean", repository.preferredCuisine.first())
    }

    @Test
    fun `re-selecting the cuisine clears the preference`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository(initialCuisine = "turkish")
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.SetPreferredCuisine(null))
        advanceUntilIdle()

        assertNull(viewModel.state.value.preferredCuisine)
        assertNull(repository.preferredCuisine.first())
    }

    // ---- "Tüm verilerimi sil" akışı (issue #18) ----

    @Test
    fun `request and dismiss toggle the clear-data confirmation dialog`() = runTest(testDispatcher) {
        val viewModel = createViewModel(FakeUserPreferencesRepository())
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.RequestClearAllData)
        assertTrue(viewModel.state.value.isClearDataDialogVisible)

        viewModel.onAction(SettingsAction.DismissClearDataDialog)
        assertFalse(viewModel.state.value.isClearDataDialogVisible)
    }

    @Test
    fun `confirming clears data, resets preferences, closes dialog and emits effect`() =
        runTest(testDispatcher) {
            val repository = FakeUserPreferencesRepository(
                initialLanguage = RecipeLanguage.ENGLISH,
                initialDietTags = setOf(DietTags.VEGETARIAN),
                initialAllergens = listOf("fındık"),
            )
            savedRepo.save(sampleRecipe())
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            val effects = mutableListOf<SettingsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onAction(SettingsAction.RequestClearAllData)
            viewModel.onAction(SettingsAction.ConfirmClearAllData)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertFalse(state.isClearDataDialogVisible)
            assertFalse(state.isClearingData)
            assertNull(state.preferredLanguage)
            assertTrue(state.dietTags.isEmpty())
            assertTrue(state.allergens.isEmpty())
            assertTrue(savedRepo.saved.isEmpty())
            assertEquals(listOf<SettingsEffect>(SettingsEffect.UserDataCleared), effects)

            job.cancel()
        }

    @Test
    fun `confirming emits failure effect when a repository fails`() = runTest(testDispatcher) {
        savedRepo.failOnWrite = true
        val viewModel = createViewModel(FakeUserPreferencesRepository())
        advanceUntilIdle()

        val effects = mutableListOf<SettingsEffect>()
        val job = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(SettingsAction.ConfirmClearAllData)
        advanceUntilIdle()

        assertEquals(listOf<SettingsEffect>(SettingsEffect.ClearDataFailed), effects)
        assertFalse(viewModel.state.value.isClearingData)

        job.cancel()
    }

    // ── Tema tercihi ────────────────────────────────────────────────────────

    @Test
    fun `theme mode defaults to system and is read from preferences`() = runTest(testDispatcher) {
        val preferences = FakeUserPreferencesRepository(initialThemeMode = ThemeMode.DARK)
        val viewModel = createViewModel(preferences)

        advanceUntilIdle()

        assertEquals(ThemeMode.DARK, viewModel.state.value.themeMode)
    }

    /**
     * Durum tercihten **akışla** döner, aksiyonda elle yazılmaz: tek doğruluk
     * kaynağı DataStore kalsın. Yazma düşerse ekran da değişmez.
     */
    @Test
    fun `setting theme mode writes the preference and state follows`() = runTest(testDispatcher) {
        val preferences = FakeUserPreferencesRepository()
        val viewModel = createViewModel(preferences)
        advanceUntilIdle()
        assertEquals(ThemeMode.SYSTEM, viewModel.state.value.themeMode)

        viewModel.onAction(SettingsAction.SetThemeMode(ThemeMode.LIGHT))
        advanceUntilIdle()

        assertEquals(ThemeMode.LIGHT, preferences.themeMode.first())
        assertEquals(ThemeMode.LIGHT, viewModel.state.value.themeMode)
    }

    // ── Mutfak varsayılanları (issue #199) ─────────────────────────────────

    /**
     * Tanıtımda kaydedilen değerler Ayarlar'da **okunmuş** görünmeli; yoksa
     * kullanıcı tanıtımda verdiği kararı burada göremez ve söz tutulmamış olur.
     */
    @Test
    fun `kayitli mutfak varsayilanlari duruma yansir`() = runTest(testDispatcher) {
        val preferences = FakeUserPreferencesRepository(
            initialDefaultServings = 6,
            initialDefaultMaxTimeMinutes = null,
        )
        val viewModel = createViewModel(preferences)
        advanceUntilIdle()

        assertEquals(6, viewModel.state.value.defaultServings)
        assertNull(viewModel.state.value.defaultMaxTimeMinutes)
    }

    @Test
    fun `porsiyon secimi kaydedilir ve duruma yansir`() = runTest(testDispatcher) {
        val preferences = FakeUserPreferencesRepository()
        val viewModel = createViewModel(preferences)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.SetDefaultServings(4))
        advanceUntilIdle()

        assertEquals(4, preferences.defaultServings.first())
        assertEquals(4, viewModel.state.value.defaultServings)
    }

    @Test
    fun `sure secimi kaydedilir ve duruma yansir`() = runTest(testDispatcher) {
        val preferences = FakeUserPreferencesRepository()
        val viewModel = createViewModel(preferences)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.SetDefaultMaxTime(45))
        advanceUntilIdle()

        assertEquals(45, preferences.defaultMaxTimeMinutes.first())
        assertEquals(45, viewModel.state.value.defaultMaxTimeMinutes)
    }

    /**
     * "60 dk+" seçimi `null` olarak saklanır; 30 ile karışmamalı — aksi hâlde
     * sınırsız seçen kullanıcıya sessizce bir sınır konmuş olurdu.
     */
    @Test
    fun `sinirsiz sure null olarak kaydedilir`() = runTest(testDispatcher) {
        val preferences = FakeUserPreferencesRepository(initialDefaultMaxTimeMinutes = 30)
        val viewModel = createViewModel(preferences)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.SetDefaultMaxTime(null))
        advanceUntilIdle()

        assertNull(preferences.defaultMaxTimeMinutes.first())
        assertNull(viewModel.state.value.defaultMaxTimeMinutes)
    }

    // ── Gizlilik politikası adresi (issue #9) ───────────────────────────────

    @Test
    fun `yapilandirilmis adres duruma yansir`() = runTest(testDispatcher) {
        privacyPolicyUrl = "https://ornek.test/gizlilik"

        val viewModel = createViewModel(FakeUserPreferencesRepository())
        advanceUntilIdle()

        assertEquals("https://ornek.test/gizlilik", viewModel.state.value.privacyPolicyUrl)
    }

    /**
     * Adres yoksa durum `null` kalmalı: ekran satırı o bayrağa göre çiziyor ve
     * boş dize gibi ikinci bir "yok" temsili doğarsa iki kural ayrışır.
     */
    @Test
    fun `adres yapilandirilmamissa durum null kalir`() = runTest(testDispatcher) {
        privacyPolicyUrl = null

        val viewModel = createViewModel(FakeUserPreferencesRepository())
        advanceUntilIdle()

        assertNull(viewModel.state.value.privacyPolicyUrl)
    }

    // ── Hazırlık kartını geri getir (issue #200) ───────────────────────────

    @Test
    fun `kart gizli ve hazirlik yuzde 100 degilken geri getirme butonu gorunur`() =
        runTest(testDispatcher) {
            val preferences = FakeUserPreferencesRepository(
                initialKitchenReadinessLatchedSteps = setOf(KitchenReadinessStep.ONBOARDING.name),
                initialKitchenReadinessCardDismissed = true,
            )

            val viewModel = createViewModel(preferences)
            advanceUntilIdle()

            assertTrue(viewModel.state.value.isRestoreKitchenReadinessVisible)
        }

    @Test
    fun `kart gizli degilken geri getirme butonu gizlidir`() = runTest(testDispatcher) {
        val preferences = FakeUserPreferencesRepository(
            initialKitchenReadinessCardDismissed = false,
        )

        val viewModel = createViewModel(preferences)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isRestoreKitchenReadinessVisible)
    }

    @Test
    fun `hazirlik yuzde 100 iken kart gizli olsa bile geri getirme butonu gizlidir`() =
        runTest(testDispatcher) {
            val preferences = FakeUserPreferencesRepository(
                initialKitchenReadinessLatchedSteps =
                    KitchenReadinessStep.entries.map { it.name }.toSet(),
                initialKitchenReadinessCardDismissed = true,
            )

            val viewModel = createViewModel(preferences)
            advanceUntilIdle()

            assertFalse(viewModel.state.value.isRestoreKitchenReadinessVisible)
        }

    @Test
    fun `geri getirme eylemi tercihi false yazar ve butonu gizler`() = runTest(testDispatcher) {
        val preferences = FakeUserPreferencesRepository(
            initialKitchenReadinessLatchedSteps = setOf(KitchenReadinessStep.ONBOARDING.name),
            initialKitchenReadinessCardDismissed = true,
        )
        val viewModel = createViewModel(preferences)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isRestoreKitchenReadinessVisible)

        viewModel.onAction(SettingsAction.RestoreKitchenReadinessCard)
        advanceUntilIdle()

        assertFalse(preferences.isKitchenReadinessCardDismissed.first())
        assertFalse(viewModel.state.value.isRestoreKitchenReadinessVisible)
    }

    // ── Kota göstergesi (issue #204) ────────────────────────────────────────

    private fun sampleQuota(used: Int = 29, limit: Int = 30) = RecipeQuota(
        used = used,
        limit = limit,
        resetsAtEpochMillis = 0L,
    )

    /**
     * Bayrak kapalıyken kota deposuna hiç abone olunmamalı: abone olmak
     * gereksiz veri erişimi demek ve gizli yüzeyin arkasında trafik doğurur.
     */
    @Test
    fun `kota bayragi kapaliyken kota gosterilmez ve akisa abone olunmaz`() =
        runTest(testDispatcher) {
            quotaRepository.setQuota(sampleQuota())

            val viewModel = createViewModel(FakeUserPreferencesRepository())
            advanceUntilIdle()

            assertNull(viewModel.state.value.quota)
            assertEquals(0, quotaRepository.subscriptionCount)
        }

    @Test
    fun `bayrak acikken kota akistan gelir ve guncellenir`() = runTest(testDispatcher) {
        val initial = sampleQuota()
        quotaRepository.setQuota(initial)
        featureFlags.setQuotaUpgradeEnabled(true)

        val viewModel = createViewModel(FakeUserPreferencesRepository())
        advanceUntilIdle()
        assertEquals(initial, viewModel.state.value.quota)

        val updated = initial.copy(used = 30)
        quotaRepository.setQuota(updated)
        advanceUntilIdle()
        assertEquals(updated, viewModel.state.value.quota)
    }

    @Test
    fun `bayrak acikken kapatilirsa kota gizlenir`() = runTest(testDispatcher) {
        quotaRepository.setQuota(sampleQuota())
        featureFlags.setQuotaUpgradeEnabled(true)

        val viewModel = createViewModel(FakeUserPreferencesRepository())
        advanceUntilIdle()
        assertEquals(sampleQuota(), viewModel.state.value.quota)

        featureFlags.setQuotaUpgradeEnabled(false)
        advanceUntilIdle()

        assertNull(viewModel.state.value.quota)
    }

    // ── Hesap girişi uygunluğu (issue #230) ────────────────────────────────

    @Test
    fun `giris kullanilabilirligi acikken duruma yansir`() = runTest(testDispatcher) {
        isSignInAvailable = true

        val viewModel = createViewModel(FakeUserPreferencesRepository())
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isSignInAvailable)
    }

    @Test
    fun `giris kapaliyken durum bunu baslangictan itibaren yansitir`() = runTest(testDispatcher) {
        isSignInAvailable = false

        val viewModel = createViewModel(FakeUserPreferencesRepository())

        assertFalse(viewModel.state.value.isSignInAvailable)
    }
}
