package com.fridgewizard.app.presentation.pantry

import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.domain.model.PantryExpiryStatus
import com.fridgewizard.app.domain.model.PantryItem
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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

    private class FakePantryRepository : PantryRepository {
        val items = MutableStateFlow<List<PantryItem>>(emptyList())
        var failNextWrite = false

        override fun observeItems(): Flow<List<PantryItem>> = items
        override suspend fun getItems(): List<PantryItem> = items.value

        override suspend fun upsert(item: PantryItem) {
            if (failNextWrite) error("yazma hatasi")
            items.value = items.value.filterNot { it.id == item.id } + item
        }

        override suspend fun delete(itemId: String) {
            if (failNextWrite) error("yazma hatasi")
            items.value = items.value.filterNot { it.id == itemId }
        }

        override suspend fun clearAll() {
            items.value = emptyList()
        }
    }

    private lateinit var repository: FakePantryRepository

    private fun viewModel() = PantryViewModel(
        pantryRepository = repository,
        dispatchers = object : DispatcherProvider {
            override val io: CoroutineDispatcher = dispatcher
            override val default: CoroutineDispatcher = dispatcher
            override val main: CoroutineDispatcher = dispatcher
        },
        clock = { fixedMillis },
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = FakePantryRepository()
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
        repository.failNextWrite = true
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
}
