package com.fridgewizard.app.presentation.aisles

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.testing.FakeShoppingAisleRepository
import com.fridgewizard.app.testing.afterProcessDeath
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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

/** Reyon yönetimi ViewModel'i (issue #154). */
class AisleSettingsViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private val testDispatcher = StandardTestDispatcher()
    private val repository = FakeShoppingAisleRepository()

    private fun createViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        AisleSettingsViewModel(
            aisleRepository = repository,
            dispatchers = TestDispatcherProvider(testDispatcher),
            savedState = savedState,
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
    fun `yerlesik reyonlar varsayilan sirayla yuklenir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        assertTrue(viewModel.state.value.isLoading)

        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(GroceryAisle.entries.size, state.aisles.size)
        assertEquals(GroceryAisle.PRODUCE.name, state.aisles.first().id)
        assertEquals(GroceryAisle.OTHER.name, state.aisles.last().id)
    }

    // ── Sıralama ────────────────────────────────────────────────────────────

    @Test
    fun `asagi tasima reyonu bir sira geriye alir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.MoveDown(GroceryAisle.PRODUCE.name))
        advanceUntilIdle()

        assertEquals(
            listOf(GroceryAisle.BAKERY.name, GroceryAisle.PRODUCE.name),
            viewModel.state.value.aisles.take(2).map { it.id },
        )
    }

    @Test
    fun `yukari tasima reyonu bir sira one alir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.MoveUp(GroceryAisle.MEAT_FISH.name))
        advanceUntilIdle()

        assertEquals(
            listOf(GroceryAisle.PRODUCE.name, GroceryAisle.MEAT_FISH.name, GroceryAisle.BAKERY.name),
            viewModel.state.value.aisles.take(3).map { it.id },
        )
    }

    /** Listenin ucundaki reyon dışarı itilemez; eylem sessizce yutulur. */
    @Test
    fun `ilk reyon yukari tasinamaz`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        val before = viewModel.state.value.aisles.map { it.id }

        viewModel.onAction(AisleSettingsAction.MoveUp(GroceryAisle.PRODUCE.name))
        advanceUntilIdle()

        assertEquals(before, viewModel.state.value.aisles.map { it.id })
    }

    /**
     * "Diğer" sona sabitlidir: taşınamaz ve taşınabilirlerin arasına da
     * karışmaz. Sıralama yalnız `ordering`'e bırakılsaydı buradaki bir hata
     * onu listenin ortasına sokabilirdi.
     */
    @Test
    fun `diger reyonu tasinamaz ve sonda kalir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.MoveUp(GroceryAisle.OTHER.name))
        advanceUntilIdle()

        assertEquals(GroceryAisle.OTHER.name, viewModel.state.value.aisles.last().id)
    }

    @Test
    fun `diger reyonu son sirayi baska reyona birakmaz`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Baharat & Sos'u sonuna kadar aşağı it.
        repeat(GroceryAisle.entries.size) {
            viewModel.onAction(AisleSettingsAction.MoveDown(GroceryAisle.SPICES_SAUCES.name))
            advanceUntilIdle()
        }

        val ids = viewModel.state.value.aisles.map { it.id }
        assertEquals(GroceryAisle.OTHER.name, ids.last())
        assertEquals(GroceryAisle.SPICES_SAUCES.name, ids[ids.size - 2])
    }

    // ── Ekleme, adlandırma ──────────────────────────────────────────────────

    @Test
    fun `yeni reyon eklenir ve taslak temizlenir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.NewAisleDraftChanged("Dondurulmuş"))
        viewModel.onAction(AisleSettingsAction.AddAisle)
        advanceUntilIdle()

        assertEquals("", viewModel.state.value.newAisleDraft)
        assertTrue(viewModel.state.value.aisles.any { it.customName == "Dondurulmuş" })
    }

    /** Boş ad kaydedilmez: adsız bir reyon başlığı hiçbir şey söylemez. */
    @Test
    fun `bos ad ile reyon eklenmez`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        val before = viewModel.state.value.aisles.size

        viewModel.onAction(AisleSettingsAction.NewAisleDraftChanged("   "))
        viewModel.onAction(AisleSettingsAction.AddAisle)
        advanceUntilIdle()

        assertEquals(before, viewModel.state.value.aisles.size)
        assertFalse(viewModel.state.value.canAddNewAisle)
    }

    /** Yazma düşerse kullanıcı yazdığını kaybetmez. */
    @Test
    fun `ekleme yazilamazsa taslak geri gelir ve etki gonderilir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        repository.failOnWrite = true
        viewModel.onAction(AisleSettingsAction.NewAisleDraftChanged("Dondurulmuş"))
        viewModel.onAction(AisleSettingsAction.AddAisle)
        advanceUntilIdle()

        assertEquals("Dondurulmuş", viewModel.state.value.newAisleDraft)
        assertEquals(AisleSettingsEffect.OperationFailed, viewModel.effects.first())
    }

    @Test
    fun `yerlesik reyon yeniden adlandirilir ve kimligi korunur`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.StartRename(GroceryAisle.PRODUCE.name))
        viewModel.onAction(AisleSettingsAction.RenameDraftChanged("Sebze-Meyve"))
        viewModel.onAction(AisleSettingsAction.ConfirmRename)
        advanceUntilIdle()

        val produce = viewModel.state.value.aisles.single { it.id == GroceryAisle.PRODUCE.name }
        assertEquals("Sebze-Meyve", produce.customName)
        // Asıl mesele bu: ad değişti, **kimlik** değişmedi — sınıflandırıcının
        // bağı kopmadı.
        assertEquals(GroceryAisle.PRODUCE, produce.builtIn)
        assertTrue(produce.isBuiltIn)
    }

    /**
     * Yeniden adlandırma alanı **kullanıcının verdiği** adla açılır, görünen
     * adla değil: yerleşik reyonda alan boş gelir. Görünen adla dolsaydı,
     * hiçbir şey yazmadan kaydeden kullanıcı çevrilebilir adı çevrilemez bir
     * sabite dönüştürürdü.
     */
    @Test
    fun `yerlesik reyonda adlandirma taslagi bos acilir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.StartRename(GroceryAisle.PRODUCE.name))

        assertEquals("", viewModel.state.value.renameDraft)
    }

    @Test
    fun `varsayilana donduren eylem kullanici adini siler`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onAction(AisleSettingsAction.StartRename(GroceryAisle.PRODUCE.name))
        viewModel.onAction(AisleSettingsAction.RenameDraftChanged("Sebze-Meyve"))
        viewModel.onAction(AisleSettingsAction.ConfirmRename)
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.StartRename(GroceryAisle.PRODUCE.name))
        viewModel.onAction(AisleSettingsAction.ResetNameToDefault)
        advanceUntilIdle()

        assertNull(viewModel.state.value.aisles.single { it.id == GroceryAisle.PRODUCE.name }.customName)
    }

    // ── Silme ve birleştirme ────────────────────────────────────────────────

    @Test
    fun `kullanici reyonu onaydan sonra silinir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        val id = repository.addAisle("Dondurulmuş")
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.RequestDelete(id))
        assertEquals(id, viewModel.state.value.pendingDeleteAisleId)

        viewModel.onAction(AisleSettingsAction.ConfirmDelete)
        advanceUntilIdle()

        assertNull(viewModel.state.value.pendingDeleteAisleId)
        assertFalse(viewModel.state.value.aisles.any { it.id == id })
        assertEquals(listOf(id), repository.releasedAisleIds)
    }

    @Test
    fun `silme vazgecilince hicbir sey silinmez`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        val id = repository.addAisle("Dondurulmuş")
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.RequestDelete(id))
        viewModel.onAction(AisleSettingsAction.CancelDelete)
        advanceUntilIdle()

        assertNull(viewModel.state.value.pendingDeleteAisleId)
        assertTrue(viewModel.state.value.aisles.any { it.id == id })
        assertTrue(repository.releasedAisleIds.isEmpty())
    }

    /**
     * Yerleşik reyon silinemez: sınıflandırıcı o anahtara kalem eşliyor ve
     * reyon kaybolursa o kalemlerin gideceği yer kalmazdı.
     */
    @Test
    fun `yerlesik reyon silinemez`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.RequestDelete(GroceryAisle.PRODUCE.name))
        viewModel.onAction(AisleSettingsAction.ConfirmDelete)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.aisles.any { it.id == GroceryAisle.PRODUCE.name })
    }

    @Test
    fun `birlestirme kalemleri hedefe tasir ve kaynagi siler`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        val id = repository.addAisle("Dondurulmuş")
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.StartMerge(id))
        viewModel.onAction(AisleSettingsAction.ConfirmMerge(GroceryAisle.DAIRY_DELI.name))
        advanceUntilIdle()

        assertNull(viewModel.state.value.mergingAisleId)
        assertFalse(viewModel.state.value.aisles.any { it.id == id })
        assertEquals(listOf(id to GroceryAisle.DAIRY_DELI.name), repository.mergedInto)
    }

    /** Birleştirme hedefleri kaynağın kendisini içermez. */
    @Test
    fun `birlestirme hedefleri kaynagi disarida birakir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        val targets = viewModel.state.value.mergeTargetsFor(GroceryAisle.PRODUCE.name)

        assertFalse(targets.any { it.id == GroceryAisle.PRODUCE.name })
        assertEquals(GroceryAisle.entries.size - 1, targets.size)
    }

    // ── Süreç ölümü ─────────────────────────────────────────────────────────

    @Test
    fun `taslaklar surec olumunden sag cikar`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState)
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.NewAisleDraftChanged("Dondurulmuş"))
        viewModel.onAction(AisleSettingsAction.StartRename(GroceryAisle.PRODUCE.name))
        viewModel.onAction(AisleSettingsAction.RenameDraftChanged("Sebze-Meyve"))

        val restored = createViewModel(savedState.afterProcessDeath())
        advanceUntilIdle()

        assertEquals("Dondurulmuş", restored.state.value.newAisleDraft)
        assertEquals(GroceryAisle.PRODUCE.name, restored.state.value.renamingAisleId)
        assertEquals("Sebze-Meyve", restored.state.value.renameDraft)
    }

    /**
     * Yıkıcı işlemlerin onayı **korunmaz**: süreç ölümünden dönen kullanıcının
     * karşısına, o an istemediği bir silme diyaloğu açılmamalı (ADR-0014
     * Karar 2).
     */
    @Test
    fun `silme ve birlestirme onayi surec olumunde korunmaz`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState)
        advanceUntilIdle()
        val id = repository.addAisle("Dondurulmuş")
        advanceUntilIdle()

        viewModel.onAction(AisleSettingsAction.RequestDelete(id))
        viewModel.onAction(AisleSettingsAction.StartMerge(id))

        val restored = createViewModel(savedState.afterProcessDeath())
        advanceUntilIdle()

        assertNull(restored.state.value.pendingDeleteAisleId)
        assertNull(restored.state.value.mergingAisleId)
    }
}
