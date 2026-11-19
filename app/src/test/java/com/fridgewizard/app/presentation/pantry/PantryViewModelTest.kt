package com.fridgewizard.app.presentation.pantry

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.testing.FakePantryRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.afterProcessDeath
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.model.PantryExpiryStatus
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.shared.measurement.MeasurementUnit
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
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
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class PantryViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    /** Sabit an: 15 Haziran 2026, 12:00 UTC. */
    private val fixedMillis = Instant.parse("2026-06-15T12:00:00Z").toEpochMilli()

    /**
     * Beklenen "bugün". Bilerek `java.time` ile hesaplanır: ViewModel API 24
     * uyumluluğu için elle aritmetik yapıyor (`minSdk = 24`, `Instant.atZone`
     * API 26 ister), bu değer de o aritmetiği **bağımsız bir referans
     * uygulamasına** karşı doğrular. Testte java.time serbest — JVM'de koşar.
     *
     * Sabit yazılmaz: koşulduğu saat dilimine göre değişir, aksi halde test
     * CI'da (UTC) geçip yerelde düşerdi.
     */
    private val today = Instant.ofEpochMilli(fixedMillis)
        .atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()


    private lateinit var repository: FakePantryRepository
    private lateinit var userPreferences: FakeUserPreferencesRepository

    private fun viewModel(
        savedState: SavedStateHandle = SavedStateHandle(),
        preferences: UserPreferencesRepository = userPreferences,
    ) = PantryViewModel(
        pantryRepository = repository,
        userPreferences = preferences,
        dispatchers = object : DispatcherProvider {
            override val io: CoroutineDispatcher = dispatcher
            override val default: CoroutineDispatcher = dispatcher
            override val main: CoroutineDispatcher = dispatcher
        },
        clock = { fixedMillis },
        savedState = savedState,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = FakePantryRepository()
        userPreferences = FakeUserPreferencesRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `kalem eklenir ve taslak temizlenir`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onAction(PantryAction.NameChanged("tuz"))
        viewModel.onAction(PantryAction.Submit)
        advanceUntilIdle()

        assertEquals(listOf("tuz"), repository.items.value.map { it.name })
        assertEquals("", viewModel.state.value.nameDraft)
        assertFalse(viewModel.state.value.isEditing)
    }

    @Test
    fun `bos ad reddedilir`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onAction(PantryAction.NameChanged("   "))
        viewModel.onAction(PantryAction.Submit)
        advanceUntilIdle()

        assertEquals(PantryInputError.NAME_BLANK, viewModel.state.value.inputError)
        assertTrue(repository.items.value.isEmpty())
    }

    @Test
    fun `bilinmeyen birim reddedilir - tahmin edilmez`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onAction(PantryAction.NameChanged("un"))
        viewModel.onAction(PantryAction.UnitChanged("avuc"))
        advanceUntilIdle()

        assertEquals(PantryInputError.UNIT_UNKNOWN, viewModel.state.value.inputError)
    }

    @Test
    fun `turkce birim kanonik hale gelir`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onAction(PantryAction.NameChanged("un"))
        viewModel.onAction(PantryAction.QuantityChanged("2"))
        viewModel.onAction(PantryAction.UnitChanged("su bardağı"))
        viewModel.onAction(PantryAction.Submit)
        advanceUntilIdle()

        assertEquals(MeasurementUnit.CUP, repository.items.value.single().unit)
    }

    @Test
    fun `negatif miktar reddedilir`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onAction(PantryAction.NameChanged("un"))
        viewModel.onAction(PantryAction.QuantityChanged("-3"))
        advanceUntilIdle()

        assertEquals(PantryInputError.QUANTITY_INVALID, viewModel.state.value.inputError)
    }

    @Test
    fun `ayni ad ikinci kez eklenemez`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onAction(PantryAction.NameChanged("tuz"))
        viewModel.onAction(PantryAction.Submit)
        advanceUntilIdle()

        viewModel.onAction(PantryAction.NameChanged("TUZ"))
        viewModel.onAction(PantryAction.Submit)
        advanceUntilIdle()

        assertEquals(PantryInputError.DUPLICATE_NAME, viewModel.state.value.inputError)
        assertEquals(1, repository.items.value.size)
    }

    @Test
    fun `duzenlemede kimlik ve eklenme zamani korunur`() = runTest(dispatcher) {
        repository.items.value = listOf(
            PantryItem(id = "p1", name = "un", quantity = 1.0, addedAtEpochMillis = 111L),
        )
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onAction(PantryAction.StartEditing("p1"))
        assertEquals("un", viewModel.state.value.nameDraft)
        // Tam sayi miktar "1" olarak gosterilir, "1.0" olarak degil.
        assertEquals("1", viewModel.state.value.quantityDraft)

        viewModel.onAction(PantryAction.NameChanged("tam bugday unu"))
        viewModel.onAction(PantryAction.Submit)
        advanceUntilIdle()

        val saved = repository.items.value.single()
        assertEquals("p1", saved.id)
        assertEquals("tam bugday unu", saved.name)
        assertEquals(111L, saved.addedAtEpochMillis)
    }

    @Test
    fun `duzenlenen kalem kendi adiyla cakismaz`() = runTest(dispatcher) {
        repository.items.value = listOf(PantryItem(id = "p1", name = "un", addedAtEpochMillis = 0))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onAction(PantryAction.StartEditing("p1"))
        viewModel.onAction(PantryAction.Submit)
        advanceUntilIdle()

        assertNull(viewModel.state.value.inputError)
    }

    @Test
    fun `SKT durumu sabit bugune gore hesaplanir`() = runTest(dispatcher) {
        repository.items.value = listOf(
            PantryItem(id = "gecmis", name = "sut", expiryEpochDay = today - 1, addedAtEpochMillis = 0),
            PantryItem(id = "yakin", name = "yogurt", expiryEpochDay = today + 2, addedAtEpochMillis = 0),
            PantryItem(id = "uzak", name = "un", expiryEpochDay = today + 30, addedAtEpochMillis = 0),
            PantryItem(id = "yok", name = "tuz", addedAtEpochMillis = 0),
        )
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(today, state.todayEpochDay)
        fun statusOf(id: String) = state.expiryStatusOf(state.items.first { it.id == id })
        assertEquals(PantryExpiryStatus.EXPIRED, statusOf("gecmis"))
        assertEquals(PantryExpiryStatus.SOON, statusOf("yakin"))
        assertEquals(PantryExpiryStatus.OK, statusOf("uzak"))
        assertEquals(PantryExpiryStatus.NONE, statusOf("yok"))
    }

    @Test
    fun `yazma hatasinda liste bozulmaz ve etki gonderilir`() = runTest(dispatcher) {
        val viewModel = viewModel()
        repository.failOnWrite = true
        viewModel.onAction(PantryAction.NameChanged("tuz"))
        viewModel.onAction(PantryAction.Submit)
        advanceUntilIdle()

        assertTrue(repository.items.value.isEmpty())
        // Taslak korunur ki kullanici yeniden yazmak zorunda kalmasin.
        assertEquals("tuz", viewModel.state.value.nameDraft)
    }

    @Test
    fun `silme kalemi kaldirir`() = runTest(dispatcher) {
        repository.items.value = listOf(PantryItem(id = "p1", name = "tuz", addedAtEpochMillis = 0))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onAction(PantryAction.Delete("p1"))
        advanceUntilIdle()

        assertTrue(repository.items.value.isEmpty())
    }
    /**
     * Yarım kalan form süreç ölümünden sağ çıkmalı (issue #16, ADR-0014).
     *
     * Kiler ekranı #16'dan **sonra** eklendi (issue #21) ve o işin düzelttiği
     * kusuru aynen tekrarlıyordu: kullanıcı yazarken süreç ölürse ad, miktar,
     * birim ve son kullanma tarihi sessizce kayboluyordu.
     */
    @Test
    fun `yarim kalan form surec olumunden sag cikar`() = runTest(dispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = viewModel(savedState)
        advanceUntilIdle()

        viewModel.onAction(PantryAction.NameChanged("Zeytinyağı"))
        viewModel.onAction(PantryAction.QuantityChanged("2"))
        viewModel.onAction(PantryAction.UnitChanged("l"))
        viewModel.onAction(PantryAction.ExpiryChanged(today + 30))
        advanceUntilIdle()

        val restored = viewModel(savedState.afterProcessDeath())
        advanceUntilIdle()

        val state = restored.state.value
        assertEquals("Zeytinyağı", state.nameDraft)
        assertEquals("2", state.quantityDraft)
        assertEquals("l", state.unitDraft)
        assertEquals(today + 30, state.expiryDraft)
    }

    /**
     * Düzenlenen kalemin kimliği de korunur; yoksa kullanıcı geri döndüğünde
     * form dolu görünür ama kaydettiğinde **yeni bir kalem** oluşurdu — sessiz
     * bir çift kayıt.
     */
    @Test
    fun `duzenlenen kalem kimligi surec olumunden sag cikar`() = runTest(dispatcher) {
        repository.items.value = listOf(
            PantryItem(
                id = "zeytinyagi",
                name = "Zeytinyağı",
                quantity = 1.0,
                unit = MeasurementUnit.LITER,
                expiryEpochDay = null,
                addedAtEpochMillis = fixedMillis,
            ),
        )
        val savedState = SavedStateHandle()
        val viewModel = viewModel(savedState)
        advanceUntilIdle()

        viewModel.onAction(PantryAction.StartEditing("zeytinyagi"))
        advanceUntilIdle()

        val restored = viewModel(savedState.afterProcessDeath())
        advanceUntilIdle()

        assertEquals("zeytinyagi", restored.state.value.editingItemId)
    }

    /**
     * Liste ve yükleme durumu bilinçli olarak korunmaz: liste Room'dan yeniden
     * akar, `isLoading = true` geri yüklenseydi ekran hiç bitmeyecek bir
     * iskeletle açılırdı (ADR-0014 Karar 2).
     */
    @Test
    fun `liste ve yukleme durumu korunmaz`() = runTest(dispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = viewModel(savedState)
        advanceUntilIdle()
        viewModel.onAction(PantryAction.NameChanged("Tuz"))
        advanceUntilIdle()

        val keys = savedState.keys()
        assertTrue(
            "Liste, yükleme ya da tohum bilgi durumu handle'a yazılmış: $keys",
            keys.none { it.contains("items") || it.contains("loading") || it.contains("notice") },
        )
    }

    // --- Kiler tohumu bilgi kartı (issue #199) ---

    @Test
    fun `bilgi bayragi true ve kiler doluyken kart gorunur`() = runTest(dispatcher) {
        repository.items.value = listOf(PantryItem(id = "p1", name = "Tuz", addedAtEpochMillis = 0))
        val prefs = FakeUserPreferencesRepository(initialPantrySeedNoticePending = true)
        val viewModel = viewModel(preferences = prefs)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isSeedNoticePending)
        assertTrue(viewModel.state.value.isSeedNoticeVisible)
    }

    @Test
    fun `bilgi karti kapatilinca bayrak false olur ve kart gizlenir`() = runTest(dispatcher) {
        repository.items.value = listOf(PantryItem(id = "p1", name = "Tuz", addedAtEpochMillis = 0))
        val prefs = FakeUserPreferencesRepository(initialPantrySeedNoticePending = true)
        val viewModel = viewModel(preferences = prefs)
        advanceUntilIdle()

        viewModel.onAction(PantryAction.DismissSeedNotice)
        advanceUntilIdle()

        assertFalse(prefs.isPantrySeedNoticePending.first())
        assertFalse(viewModel.state.value.isSeedNoticePending)
        assertFalse(viewModel.state.value.isSeedNoticeVisible)
    }

    @Test
    fun `kilerden oge silinince geride oge kalsa bile bilgi bayragi false olur`() = runTest(dispatcher) {
        repository.items.value = listOf(
            PantryItem(id = "p1", name = "Tuz", addedAtEpochMillis = 0),
            PantryItem(id = "p2", name = "Yağ", addedAtEpochMillis = 0),
        )
        val prefs = FakeUserPreferencesRepository(initialPantrySeedNoticePending = true)
        val viewModel = viewModel(preferences = prefs)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isSeedNoticeVisible)

        viewModel.onAction(PantryAction.Delete("p1"))
        advanceUntilIdle()

        assertFalse(prefs.isPantrySeedNoticePending.first())
        assertFalse(viewModel.state.value.isSeedNoticeVisible)
    }

    @Test
    fun `kiler bosken bayrak true olsa dahi bilgi karti gosterilmez`() = runTest(dispatcher) {
        val prefs = FakeUserPreferencesRepository(initialPantrySeedNoticePending = true)
        val viewModel = viewModel(preferences = prefs)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isSeedNoticePending)
        assertFalse(viewModel.state.value.isSeedNoticeVisible)
    }

    @Test
    fun `tohum bildirim akisi hata verse de cokme olmaz ve bildirim gosterilmez`() =
        runTest(dispatcher) {
            val failingPrefs = object : UserPreferencesRepository by userPreferences {
                override val isPantrySeedNoticePending: Flow<Boolean> =
                    flow { throw IOException("simulated read failure") }
            }
            val viewModel = viewModel(preferences = failingPrefs)
            advanceUntilIdle()

            assertFalse(viewModel.state.value.isSeedNoticePending)
            assertFalse(viewModel.state.value.isSeedNoticeVisible)
        }
}
