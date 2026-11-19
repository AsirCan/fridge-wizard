package com.fridgewizard.app.presentation.onboarding

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.EpochClock
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.domain.repository.OnboardingRepository
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.testing.FakeOnboardingRepository
import com.fridgewizard.app.testing.FakePantryRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.afterProcessDeath
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private val testDispatcher = StandardTestDispatcher()
    private val fixedClockMillis = 1_750_000_000_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        onboardingRepository: OnboardingRepository = FakeOnboardingRepository(),
        userPreferencesRepository: UserPreferencesRepository = FakeUserPreferencesRepository(),
        pantryRepository: PantryRepository = FakePantryRepository(),
        savedState: SavedStateHandle = SavedStateHandle(),
        clock: EpochClock = EpochClock { fixedClockMillis },
    ) = OnboardingViewModel(
        onboardingRepository = onboardingRepository,
        userPreferencesRepository = userPreferencesRepository,
        pantryRepository = pantryRepository,
        dispatchers = TestDispatcherProvider(testDispatcher),
        clock = clock,
        savedState = savedState,
    )

    @Test
    fun `varsayilan durum 2 porsiyon, ilk 6 kiler adayi ve 30 dakikadir`() {
        val state = createViewModel().state.value

        assertEquals(2, state.servings)
        assertEquals(30, state.maxTimeMinutes)
        assertEquals(12, PantryStaple.entries.size)
        assertEquals(
            setOf(
                PantryStaple.SALT,
                PantryStaple.OIL,
                PantryStaple.FLOUR,
                PantryStaple.EGGS,
                PantryStaple.ONION,
                PantryStaple.TOMATO_PASTE,
            ),
            state.selectedStaples,
        )
        assertFalse(state.isCompleting)
    }

    @Test
    fun `secimler degistirilebilir ve iki kez dokununca geri alinir`() {
        val viewModel = createViewModel()

        viewModel.onAction(OnboardingAction.SelectServings(4))
        assertEquals(4, viewModel.state.value.servings)

        viewModel.onAction(OnboardingAction.SelectMaxTime(null))
        assertNull(viewModel.state.value.maxTimeMinutes)

        viewModel.onAction(OnboardingAction.SelectMaxTime(15))
        assertEquals(15, viewModel.state.value.maxTimeMinutes)

        // Varsayılan dışı adayı ekle ve tekrar dokunarak kaldır.
        viewModel.onAction(OnboardingAction.ToggleStaple(PantryStaple.GARLIC))
        assertTrue(PantryStaple.GARLIC in viewModel.state.value.selectedStaples)
        viewModel.onAction(OnboardingAction.ToggleStaple(PantryStaple.GARLIC))
        assertEquals(PantryStaple.DEFAULT_SELECTED, viewModel.state.value.selectedStaples)

        // Varsayılan adayı kaldır ve tekrar dokunarak geri ekle.
        viewModel.onAction(OnboardingAction.ToggleStaple(PantryStaple.SALT))
        assertFalse(PantryStaple.SALT in viewModel.state.value.selectedStaples)
        viewModel.onAction(OnboardingAction.ToggleStaple(PantryStaple.SALT))
        assertEquals(PantryStaple.DEFAULT_SELECTED, viewModel.state.value.selectedStaples)
    }

    @Test
    fun `finish varsayilanlari, 6 kiler kaydini ve bilgi bayragini yazar`() = runTest {
        val onboardingRepository = FakeOnboardingRepository()
        val preferences = FakeUserPreferencesRepository()
        val pantry = FakePantryRepository()
        val viewModel = createViewModel(
            onboardingRepository = onboardingRepository,
            userPreferencesRepository = preferences,
            pantryRepository = pantry,
        )
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(OnboardingAction.Finish(DEFAULT_STAPLE_NAMES_TR))
        advanceUntilIdle()

        assertEquals(2, preferences.defaultServings.first())
        assertEquals(30, preferences.defaultMaxTimeMinutes.first())
        assertEquals(DEFAULT_STAPLE_NAMES_TR, pantry.items.value.map { it.name })
        assertEquals(6, pantry.items.value.map { it.id }.distinct().size)
        pantry.items.value.forEach { item ->
            // Geçerli UUID üretildiğini ve saatten zaman damgası aldığını doğrular.
            UUID.fromString(item.id)
            assertEquals(fixedClockMillis, item.addedAtEpochMillis)
        }
        assertTrue(preferences.isPantrySeedNoticePending.first())
        assertTrue(onboardingRepository.isCompleted)
        assertEquals(listOf(OnboardingEffect.Completed), effects)
        collector.cancel()
    }

    /** Atlama da boşluk üretmez: mevcut seçimleri ve kiler tohumunu yazar. */
    @Test
    fun `skip mevcut secimleri ve kileri yazar`() = runTest {
        val onboardingRepository = FakeOnboardingRepository()
        val preferences = FakeUserPreferencesRepository()
        val pantry = FakePantryRepository()
        val viewModel = createViewModel(
            onboardingRepository = onboardingRepository,
            userPreferencesRepository = preferences,
            pantryRepository = pantry,
        )
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(OnboardingAction.SelectServings(6))
        viewModel.onAction(OnboardingAction.SelectMaxTime(null))
        viewModel.onAction(OnboardingAction.Skip(DEFAULT_STAPLE_NAMES_TR))
        advanceUntilIdle()

        assertEquals(6, preferences.defaultServings.first())
        assertNull(preferences.defaultMaxTimeMinutes.first())
        assertEquals(DEFAULT_STAPLE_NAMES_TR, pantry.items.value.map { it.name })
        assertTrue(preferences.isPantrySeedNoticePending.first())
        assertTrue(onboardingRepository.isCompleted)
        assertEquals(listOf(OnboardingEffect.Completed), effects)
        collector.cancel()
    }

    /**
     * Ayarlar'dan yeniden açma: "Atla" kayıtlı tercihleri ezmez ve kullanıcının
     * sildiği kiler ürünlerini geri getirmez (issue #199).
     */
    @Test
    fun `yeniden acilista skip kayitli tercihleri degistirmez ve kileri tohumlamaz`() = runTest {
        val onboardingRepository = FakeOnboardingRepository(initialCompleted = true)
        val preferences = FakeUserPreferencesRepository(
            initialDefaultServings = 6,
            initialDefaultMaxTimeMinutes = 45,
        )
        val pantry = FakePantryRepository()
        val viewModel = createViewModel(
            onboardingRepository = onboardingRepository,
            userPreferencesRepository = preferences,
            pantryRepository = pantry,
        )
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        // Başlangıç yüklemesi bitmeden basılsa bile tercihler korunmalı.
        viewModel.onAction(OnboardingAction.Skip(DEFAULT_STAPLE_NAMES_TR))
        advanceUntilIdle()

        assertEquals(6, preferences.defaultServings.first())
        assertEquals(45, preferences.defaultMaxTimeMinutes.first())
        assertTrue(pantry.items.value.isEmpty())
        assertFalse(preferences.isPantrySeedNoticePending.first())
        assertTrue(onboardingRepository.isCompleted)
        assertEquals(listOf(OnboardingEffect.Completed), effects)
        collector.cancel()
    }

    /**
     * Yeniden açmada son sayfa: kullanıcının bu turda seçtikleri yazılır ama
     * kiler yeniden tohumlanmaz (issue #199).
     */
    @Test
    fun `yeniden acilista finish secilen degerleri yazar ama kileri tohumlamaz`() = runTest {
        val preferences = FakeUserPreferencesRepository(
            initialDefaultServings = 6,
            initialDefaultMaxTimeMinutes = 45,
        )
        val pantry = FakePantryRepository()
        val viewModel = createViewModel(
            onboardingRepository = FakeOnboardingRepository(initialCompleted = true),
            userPreferencesRepository = preferences,
            pantryRepository = pantry,
        )
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        advanceUntilIdle()
        viewModel.onAction(OnboardingAction.SelectServings(4))
        viewModel.onAction(OnboardingAction.SelectMaxTime(null))
        viewModel.onAction(OnboardingAction.Finish(DEFAULT_STAPLE_NAMES_TR))
        advanceUntilIdle()

        assertEquals(4, preferences.defaultServings.first())
        assertNull(preferences.defaultMaxTimeMinutes.first())
        assertTrue(pantry.items.value.isEmpty())
        assertFalse(preferences.isPantrySeedNoticePending.first())
        assertEquals(listOf(OnboardingEffect.Completed), effects)
        collector.cancel()
    }

    /** Yeniden açmada 4. sayfa sabit varsayılanlarla değil, kayıtlı tercihlerle başlar. */
    @Test
    fun `yeniden acilista dorduncu sayfa kayitli tercihlerle baslar`() = runTest {
        val preferences = FakeUserPreferencesRepository(
            initialDefaultServings = 4,
            initialDefaultMaxTimeMinutes = null,
        )
        val viewModel = createViewModel(
            onboardingRepository = FakeOnboardingRepository(initialCompleted = true),
            userPreferencesRepository = preferences,
        )

        advanceUntilIdle()

        assertEquals(4, viewModel.state.value.servings)
        assertNull(viewModel.state.value.maxTimeMinutes)
    }

    /**
     * Yükleme tamamlanmadan önce kullanıcı 4. sayfada seçim değiştirirse,
     * geç gelen başlangıç tercih okuması kullanıcının seçimini ezmez ve
     * sonraki depo yayınları durumu tekrar değiştirmez.
     */
    @Test
    fun `yeniden acilista gec gelen kayitli tercih kullanicinin secimini ezmez`() = runTest {
        val preferences = FakeUserPreferencesRepository(
            initialDefaultServings = 4,
            initialDefaultMaxTimeMinutes = 45,
        )
        val viewModel = createViewModel(
            onboardingRepository = FakeOnboardingRepository(initialCompleted = true),
            userPreferencesRepository = preferences,
        )

        // Başlangıç coroutine'i çalışmadan önce kullanıcı porsiyonu değiştirir.
        viewModel.onAction(OnboardingAction.SelectServings(6))
        advanceUntilIdle()

        // Kullanıcının dokunduğu porsiyon korunur, dokunmadığı süre depodan yüklenir.
        assertEquals(6, viewModel.state.value.servings)
        assertEquals(45, viewModel.state.value.maxTimeMinutes)

        // Depodaki sonraki yayınlar tek seferlik okumayı yeniden tetiklemez.
        preferences.setDefaultServings(1)
        preferences.setDefaultMaxTimeMinutes(15)
        advanceUntilIdle()

        assertEquals(6, viewModel.state.value.servings)
        assertEquals(45, viewModel.state.value.maxTimeMinutes)
    }

    /**
     * Süreç ölümünden geri yüklenen seçim, yeniden açılışta depodaki eski
     * kayıtlı tercihle ezilmez.
     */
    @Test
    fun `yeniden acilista surec olumunden geri yuklenen secim kayitli tercihle ezilmez`() = runTest {
        val preferences = FakeUserPreferencesRepository(
            initialDefaultServings = 4,
            initialDefaultMaxTimeMinutes = 45,
        )
        val initialHandle = SavedStateHandle()
        val firstViewModel = createViewModel(
            onboardingRepository = FakeOnboardingRepository(initialCompleted = true),
            userPreferencesRepository = preferences,
            savedState = initialHandle,
        )
        advanceUntilIdle()
        firstViewModel.onAction(OnboardingAction.SelectServings(6))
        firstViewModel.onAction(OnboardingAction.SelectMaxTime(15))

        val restoredViewModel = createViewModel(
            onboardingRepository = FakeOnboardingRepository(initialCompleted = true),
            userPreferencesRepository = preferences,
            savedState = initialHandle.afterProcessDeath(),
        )
        advanceUntilIdle()

        assertEquals(6, restoredViewModel.state.value.servings)
        assertEquals(15, restoredViewModel.state.value.maxTimeMinutes)
    }

    /**
     * Bayrak okuması hata verdiğinde güvenli taraf yeniden açılış (`true`)
     * varsayımıdır: "Atla" mevcut tercihleri ezmez ve kileri tohumlamaz.
     */
    @Test
    fun `bayrak okuma hatasinda skip mevcut tercihleri ezmez ve kileri tohumlamaz`() = runTest {
        val onboardingRepository = FakeOnboardingRepository(
            initialCompleted = true,
            failOnRead = true,
        )
        val preferences = FakeUserPreferencesRepository(
            initialDefaultServings = 6,
            initialDefaultMaxTimeMinutes = 45,
        )
        val pantry = FakePantryRepository()
        val viewModel = createViewModel(
            onboardingRepository = onboardingRepository,
            userPreferencesRepository = preferences,
            pantryRepository = pantry,
        )
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(OnboardingAction.Skip(DEFAULT_STAPLE_NAMES_TR))
        advanceUntilIdle()

        assertEquals(6, preferences.defaultServings.first())
        assertEquals(45, preferences.defaultMaxTimeMinutes.first())
        assertTrue(pantry.items.value.isEmpty())
        assertFalse(preferences.isPantrySeedNoticePending.first())
        assertTrue(onboardingRepository.isCompleted)
        assertEquals(listOf(OnboardingEffect.Completed), effects)
        collector.cancel()
    }

    @Test
    fun `kendim secerim kiler tohumu yazmaz ama porsiyon ve sureyi yazar`() = runTest {
        val onboardingRepository = FakeOnboardingRepository()
        val preferences = FakeUserPreferencesRepository()
        val pantry = FakePantryRepository()
        val viewModel = createViewModel(
            onboardingRepository = onboardingRepository,
            userPreferencesRepository = preferences,
            pantryRepository = pantry,
        )
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(OnboardingAction.SelectServings(4))
        viewModel.onAction(OnboardingAction.SelectMaxTime(45))
        viewModel.onAction(OnboardingAction.ChooseMyself)
        advanceUntilIdle()

        assertEquals(4, preferences.defaultServings.first())
        assertEquals(45, preferences.defaultMaxTimeMinutes.first())
        assertTrue(pantry.items.value.isEmpty())
        assertFalse(preferences.isPantrySeedNoticePending.first())
        assertTrue(onboardingRepository.isCompleted)
        assertEquals(listOf(OnboardingEffect.Completed), effects)
        collector.cancel()
    }

    @Test
    fun `kiler tohumu idempotenttir ve mevcut tuzu tekrar eklemez`() = runTest {
        val existingSalt = PantryItem(
            id = "mevcut-tuz",
            name = "  tuz ",
            addedAtEpochMillis = 123L,
        )
        val pantry = FakePantryRepository().apply {
            items.value = listOf(existingSalt)
        }
        val preferences = FakeUserPreferencesRepository()
        val viewModel = createViewModel(
            userPreferencesRepository = preferences,
            pantryRepository = pantry,
        )

        viewModel.onAction(OnboardingAction.Finish(DEFAULT_STAPLE_NAMES_TR))
        advanceUntilIdle()

        assertEquals(6, pantry.items.value.size)
        assertEquals(existingSalt, pantry.items.value.first())
        assertEquals(
            listOf("  tuz ", "Yağ", "Un", "Yumurta", "Soğan", "Salça"),
            pantry.items.value.map { it.name },
        )
        assertTrue(preferences.isPantrySeedNoticePending.first())
    }

    @Test
    fun `tum adaylar zaten kilerdeyse tekrar eklenmez ve notice bayragi acilmaz`() = runTest {
        val pantry = FakePantryRepository().apply {
            items.value = DEFAULT_STAPLE_NAMES_TR.mapIndexed { index, name ->
                PantryItem(id = "existing-$index", name = name, addedAtEpochMillis = 100L)
            }
        }
        val preferences = FakeUserPreferencesRepository()
        val viewModel = createViewModel(
            userPreferencesRepository = preferences,
            pantryRepository = pantry,
        )

        viewModel.onAction(OnboardingAction.Finish(DEFAULT_STAPLE_NAMES_TR))
        advanceUntilIdle()

        assertEquals(6, pantry.items.value.size)
        assertFalse(preferences.isPantrySeedNoticePending.first())
    }

    @Test
    fun `turkce yerelde buyuk kucuk harf eslesmesi I ve i yi dogru esler`() = runTest {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val pantry = FakePantryRepository().apply {
                items.value = listOf(
                    PantryItem(id = "existing-rice", name = "PİRİNÇ", addedAtEpochMillis = 50L),
                )
            }
            val preferences = FakeUserPreferencesRepository()
            val viewModel = createViewModel(
                userPreferencesRepository = preferences,
                pantryRepository = pantry,
            )

            viewModel.onAction(OnboardingAction.Finish(listOf("Pirinç", "Süt")))
            advanceUntilIdle()

            assertEquals(listOf("PİRİNÇ", "Süt"), pantry.items.value.map { it.name })
            assertTrue(preferences.isPantrySeedNoticePending.first())
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `tamamlama islemleri beklenen sirayla calisir`() = runTest {
        val events = mutableListOf<String>()
        val preferences = object : UserPreferencesRepository by FakeUserPreferencesRepository() {
            override suspend fun setDefaultServings(servings: Int) {
                events += "servings:$servings"
            }

            override suspend fun setDefaultMaxTimeMinutes(minutes: Int?) {
                events += "maxTime:$minutes"
            }

            override suspend fun setPantrySeedNoticePending(pending: Boolean) {
                events += "notice:$pending"
            }
        }
        val pantry = object : PantryRepository by FakePantryRepository() {
            override suspend fun upsert(item: PantryItem) {
                events += "upsert:${item.name}"
            }
        }
        val onboarding = object : OnboardingRepository by FakeOnboardingRepository() {
            override suspend fun setCompleted(completed: Boolean) {
                events += "completed:$completed"
            }
        }
        val viewModel = createViewModel(
            onboardingRepository = onboarding,
            userPreferencesRepository = preferences,
            pantryRepository = pantry,
        )
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(OnboardingAction.Finish(listOf("Tuz")))
        advanceUntilIdle()

        assertEquals(
            listOf("servings:2", "maxTime:30", "upsert:Tuz", "notice:true", "completed:true"),
            events,
        )
        assertEquals(listOf(OnboardingEffect.Completed), effects)
        collector.cancel()
    }

    @Test
    fun `surec olumunden sonra porsiyon, kiler ve null sure geri yuklenir`() {
        val initialHandle = SavedStateHandle()
        val firstViewModel = createViewModel(savedState = initialHandle)

        firstViewModel.onAction(OnboardingAction.SelectServings(6))
        firstViewModel.onAction(OnboardingAction.SelectMaxTime(null))
        firstViewModel.onAction(OnboardingAction.ToggleStaple(PantryStaple.SALT))
        firstViewModel.onAction(OnboardingAction.ToggleStaple(PantryStaple.GARLIC))

        val recreatedHandle = initialHandle.afterProcessDeath()
        val restoredViewModel = createViewModel(savedState = recreatedHandle)

        assertEquals(6, restoredViewModel.state.value.servings)
        assertNull(restoredViewModel.state.value.maxTimeMinutes)
        assertEquals(
            PantryStaple.DEFAULT_SELECTED - PantryStaple.SALT + PantryStaple.GARLIC,
            restoredViewModel.state.value.selectedStaples,
        )
    }

    @Test
    fun `tum kiler adaylari kaldirildiginda surec olumunde bos kume korunur`() {
        val initialHandle = SavedStateHandle()
        val firstViewModel = createViewModel(savedState = initialHandle)

        PantryStaple.DEFAULT_SELECTED.forEach { staple ->
            firstViewModel.onAction(OnboardingAction.ToggleStaple(staple))
        }
        firstViewModel.onAction(OnboardingAction.SelectMaxTime(15))

        val restoredViewModel = createViewModel(savedState = initialHandle.afterProcessDeath())

        assertTrue(restoredViewModel.state.value.selectedStaples.isEmpty())
        assertEquals(15, restoredViewModel.state.value.maxTimeMinutes)
    }

    /**
     * Bayrak veya tercihler yazılamazsa kullanıcı tanıtım ekranında
     * kilitlenmemeli: ekran yine kapanır.
     */
    @Test
    fun `screen closes even when the flag cannot be written`() = runTest {
        val repository = FakeOnboardingRepository(failOnWrite = true)
        val viewModel = createViewModel(onboardingRepository = repository)
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(OnboardingAction.Finish(DEFAULT_STAPLE_NAMES_TR))
        advanceUntilIdle()

        assertFalse(repository.isCompleted)
        assertEquals(listOf(OnboardingEffect.Completed), effects)
        collector.cancel()
    }

    @Test
    fun `tercih veya kiler yazma hatasinda da ekran kapanir`() = runTest {
        val failingPrefs = FakeUserPreferencesRepository().apply { failOnWrite = true }
        val viewModel1 = createViewModel(userPreferencesRepository = failingPrefs)
        val effects1 = mutableListOf<OnboardingEffect>()
        val collector1 = launch { viewModel1.effects.toList(effects1) }

        viewModel1.onAction(OnboardingAction.Finish(DEFAULT_STAPLE_NAMES_TR))
        advanceUntilIdle()

        assertEquals(listOf(OnboardingEffect.Completed), effects1)
        collector1.cancel()

        val failingPantry = FakePantryRepository().apply { failOnWrite = true }
        val viewModel2 = createViewModel(pantryRepository = failingPantry)
        val effects2 = mutableListOf<OnboardingEffect>()
        val collector2 = launch { viewModel2.effects.toList(effects2) }

        viewModel2.onAction(OnboardingAction.Finish(DEFAULT_STAPLE_NAMES_TR))
        advanceUntilIdle()

        assertEquals(listOf(OnboardingEffect.Completed), effects2)
        collector2.cancel()
    }

    /** Çift dokunma ikinci bir yazma ve ikinci bir kapanma etkisi üretmez. */
    @Test
    fun `repeated taps produce a single completion`() = runTest {
        val repository = FakeOnboardingRepository()
        val pantry = FakePantryRepository()
        val viewModel = createViewModel(onboardingRepository = repository, pantryRepository = pantry)
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(OnboardingAction.Finish(DEFAULT_STAPLE_NAMES_TR))
        viewModel.onAction(OnboardingAction.Finish(DEFAULT_STAPLE_NAMES_TR))
        advanceUntilIdle()

        assertEquals(6, pantry.items.value.size)
        assertEquals(listOf(OnboardingEffect.Completed), effects)
        collector.cancel()
    }

    private companion object {
        val DEFAULT_STAPLE_NAMES_TR = listOf("Tuz", "Yağ", "Un", "Yumurta", "Soğan", "Salça")
    }
}
