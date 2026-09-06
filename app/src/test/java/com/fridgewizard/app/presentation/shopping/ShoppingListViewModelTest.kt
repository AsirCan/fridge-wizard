package com.fridgewizard.app.presentation.shopping

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.domain.repository.AisleOrderLearningRepository
import com.fridgewizard.app.testing.FakeAisleOrderLearningRepository
import com.fridgewizard.app.testing.FakeShoppingAisleRepository
import com.fridgewizard.app.testing.FakeShoppingListRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ShoppingListViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private val testDispatcher = StandardTestDispatcher()
    private val repository = FakeShoppingListRepository()
    private val preferences = FakeUserPreferencesRepository()
    private val aisleRepository = FakeShoppingAisleRepository()
    private val learningRepository = FakeAisleOrderLearningRepository()
    private var now: Long = 1_000_000L

    private fun createViewModel(savedState: SavedStateHandle = SavedStateHandle()) = ShoppingListViewModel(
        shoppingListRepository = repository,
        shoppingAisleRepository = aisleRepository,
        aisleOrderLearningRepository = learningRepository,
        clock = { now },
        userPreferencesRepository = preferences,
        dispatchers = TestDispatcherProvider(testDispatcher),
        savedState = savedState,
    )

    private fun item(
        id: String,
        name: String,
        checked: Boolean = false,
        aisleOverrideId: String? = null,
    ) = ShoppingListItem(
        id = id,
        name = name,
        quantity = 1.0,
        unit = MeasurementUnit.PIECE,
        isChecked = checked,
        sourceRecipeTitle = null,
        addedAtEpochMillis = 1_000L,
        aisleOverrideId = aisleOverrideId,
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
    fun `initial state is loading then reflects repository`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates")))
        val viewModel = createViewModel()
        assertTrue(viewModel.state.value.isLoading)

        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(1, state.items.size)
    }

    @Test
    fun `checking an item updates the repository`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.SetChecked("a", true))
        advanceUntilIdle()

        assertTrue(viewModel.state.value.items.single().isChecked)
    }

    @Test
    fun `deleting an item removes it`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "biber")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.Delete("a"))
        advanceUntilIdle()

        assertEquals(listOf("b"), viewModel.state.value.items.map { it.id })
    }

    @Test
    fun `clear checked removes only checked items`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates", checked = true), item("b", "biber")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.ClearChecked)
        advanceUntilIdle()

        assertEquals(listOf("b"), viewModel.state.value.items.map { it.id })
    }

    @Test
    fun `write failure emits operation failed effect and keeps list`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        repository.failOnWrite = true
        viewModel.onAction(ShoppingListAction.Delete("a"))
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.items.size)
        assertEquals(ShoppingListEffect.OperationFailed, viewModel.effects.first())
    }

    // --- Öğrenilen sıra (issue #155) ---

    /** İşaretleme öğrenmenin girdisi; işaretin kaldırılması değil. */
    @Test
    fun `isaretleme tura kaydedilir isaretin kaldirilmasi kaydedilmez`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "süt")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.SetChecked("a", true))
        advanceUntilIdle()
        viewModel.onAction(ShoppingListAction.SetChecked("b", true))
        advanceUntilIdle()
        viewModel.onAction(ShoppingListAction.SetChecked("a", false))
        advanceUntilIdle()

        assertEquals(
            listOf(listOf(GroceryAisle.PRODUCE.name, GroceryAisle.DAIRY_DELI.name)),
            learningRepository.trips.map { it.aisleIdsInOrder },
        )
    }

    /** Eşiği aşan zaman farkı yeni tur açar. */
    @Test
    fun `zaman farki esigi asinca yeni tur acilir`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "süt")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.SetChecked("a", true))
        advanceUntilIdle()
        now += AisleOrderLearningRepository.TRIP_GAP_MILLIS + 1
        viewModel.onAction(ShoppingListAction.SetChecked("b", true))
        advanceUntilIdle()

        assertEquals(2, learningRepository.trips.size)
    }

    /**
     * Öğrenme **kapalıyken** sıra kullanıcının elle düzeninde kalır — veri
     * birikiyor olsa bile. #154'te verilen elle düzen sessizce ezilmemeli.
     */
    @Test
    fun `ogrenme kapaliyken sira elle duzende kalir`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "süt")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Süt her turda önce işaretlenmiş: öğrenme açık olsaydı öne geçerdi.
        repeat(4) {
            learningRepository.recordCheck(GroceryAisle.DAIRY_DELI.name, now)
            learningRepository.recordCheck(GroceryAisle.PRODUCE.name, now)
            now += AisleOrderLearningRepository.TRIP_GAP_MILLIS + 1
        }
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isAisleOrderLearningEnabled)
        assertEquals(
            listOf(GroceryAisle.PRODUCE.name, GroceryAisle.DAIRY_DELI.name),
            viewModel.state.value.groups.map { it.aisle.id },
        )
    }

    @Test
    fun `ogrenme acikken sira isaretleme davranisini izler`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "süt")))
        preferences.setAisleOrderLearningEnabled(true)
        val viewModel = createViewModel()
        advanceUntilIdle()

        repeat(4) {
            learningRepository.recordCheck(GroceryAisle.DAIRY_DELI.name, now)
            learningRepository.recordCheck(GroceryAisle.PRODUCE.name, now)
            now += AisleOrderLearningRepository.TRIP_GAP_MILLIS + 1
        }
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isAisleOrderLearningEnabled)
        assertEquals(
            listOf(GroceryAisle.DAIRY_DELI.name, GroceryAisle.PRODUCE.name),
            viewModel.state.value.groups.map { it.aisle.id },
        )
    }

    /** Veri azken öğrenme açık olsa bile sıra değişmez. */
    @Test
    fun `veri azken ogrenme aciksa bile sira degismez`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "süt")))
        preferences.setAisleOrderLearningEnabled(true)
        val viewModel = createViewModel()
        advanceUntilIdle()

        learningRepository.recordCheck(GroceryAisle.DAIRY_DELI.name, now)
        learningRepository.recordCheck(GroceryAisle.PRODUCE.name, now)
        advanceUntilIdle()

        assertEquals(
            listOf(GroceryAisle.PRODUCE.name, GroceryAisle.DAIRY_DELI.name),
            viewModel.state.value.groups.map { it.aisle.id },
        )
    }

    // --- Reyon gruplaması (issue #151) ---

    /**
     * Gruplama sözlükten çıkar: hiçbir kalem elle sınıflandırılmamışken bile
     * doğru reyonların altına düşer. Boş reyon hiç görünmez.
     */
    @Test
    fun `kalemler reyonlarina gruplanir ve bos reyon cizilmez`() = runTest(testDispatcher) {
        repository.addItemsMerging(
            listOf(item("a", "domates"), item("b", "süt"), item("c", "ekmek")),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        val groups = viewModel.state.value.groups
        assertEquals(
            listOf(GroceryAisle.PRODUCE.name, GroceryAisle.BAKERY.name, GroceryAisle.DAIRY_DELI.name),
            groups.map { it.aisle.id },
        )
        assertEquals(listOf("a"), groups.first { it.aisle.id == GroceryAisle.PRODUCE.name }.items.map { it.id })
    }

    /** Grup sırası mağazada yürünen sıradır; ekleme sırası değil. */
    @Test
    fun `grup sirasi reyon sirasini izler`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "tuz"), item("b", "domates")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(
            listOf(GroceryAisle.PRODUCE.name, GroceryAisle.SPICES_SAUCES.name),
            viewModel.state.value.groups.map { it.aisle.id },
        )
    }

    /** Başlıktaki sayaç grup daraltıldığında da ilerlemeyi gösterir. */
    @Test
    fun `grup sayaci isaretli kalemleri sayar`() = runTest(testDispatcher) {
        repository.addItemsMerging(
            listOf(item("a", "domates", checked = true), item("b", "biber")),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        val produce = viewModel.state.value.groups.single()
        assertEquals(2, produce.totalCount)
        assertEquals(1, produce.checkedCount)
    }

    @Test
    fun `reyon basligina dokunmak grubu daraltir ve geri acar`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.ToggleAisleCollapsed(GroceryAisle.PRODUCE.name))
        assertTrue(viewModel.state.value.groups.single().isCollapsed)

        viewModel.onAction(ShoppingListAction.ToggleAisleCollapsed(GroceryAisle.PRODUCE.name))
        assertFalse(viewModel.state.value.groups.single().isCollapsed)
    }

    /**
     * Daraltılmış reyonlar süreç ölümünden sağ çıkar (issue #16, ADR-0014):
     * markette listesine dönen kullanıcı yedi reyonu tekrar kapatmak zorunda
     * kalmamalı.
     */
    @Test
    fun `daraltilmis reyonlar surec olumunden sag cikar`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "süt")))
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState)
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.ToggleAisleCollapsed(GroceryAisle.PRODUCE.name))

        val restored = createViewModel(savedState.afterProcessDeath())
        advanceUntilIdle()

        assertEquals(setOf(GroceryAisle.PRODUCE.name), restored.state.value.collapsedAisleIds)
        assertTrue(restored.state.value.groups.single { it.aisle.id == GroceryAisle.PRODUCE.name }.isCollapsed)
    }

    /** Görünüm tercihi DataStore'dan akar; varsayılan gruplu. */
    @Test
    fun `gruplama tercihi depodan okunur ve yazilir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isGroupedByAisle)

        viewModel.onAction(ShoppingListAction.ToggleGrouping)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isGroupedByAisle)
        assertFalse(preferences.isShoppingGroupedByAisle.first())
    }

    /**
     * Tercih yazılamazsa ekran da değişmez: kullanıcı, kalıcı olmayan bir
     * görünüme bakıp bir dahaki açılışta eski hâli bulmaz.
     */
    @Test
    fun `gruplama yazilamazsa gorunum degismez ve etki gonderilir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        preferences.failOnWrite = true
        viewModel.onAction(ShoppingListAction.ToggleGrouping)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isGroupedByAisle)
        assertEquals(ShoppingListEffect.OperationFailed, viewModel.effects.first())
    }

    /** Elle seçilen reyon kaleme yazılır ve gruplama onu izler. */
    @Test
    fun `elle secilen reyon kalemi tasir`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.SetAisle("a", GroceryAisle.DRY_GOODS.name))
        advanceUntilIdle()

        assertEquals(GroceryAisle.DRY_GOODS.name, viewModel.state.value.items.single().rawAisleId)
        assertEquals(listOf(GroceryAisle.DRY_GOODS.name), viewModel.state.value.groups.map { it.aisle.id })
    }
}
