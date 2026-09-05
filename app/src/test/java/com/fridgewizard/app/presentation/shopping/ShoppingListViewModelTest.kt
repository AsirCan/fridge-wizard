package com.fridgewizard.app.presentation.shopping

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.core.model.ShoppingListItem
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

    private fun createViewModel(savedState: SavedStateHandle = SavedStateHandle()) = ShoppingListViewModel(
        shoppingListRepository = repository,
        userPreferencesRepository = preferences,
        dispatchers = TestDispatcherProvider(testDispatcher),
        savedState = savedState,
    )

    private fun item(
        id: String,
        name: String,
        checked: Boolean = false,
        aisleOverride: GroceryAisle? = null,
    ) = ShoppingListItem(
        id = id,
        name = name,
        quantity = 1.0,
        unit = MeasurementUnit.PIECE,
        isChecked = checked,
        sourceRecipeTitle = null,
        addedAtEpochMillis = 1_000L,
        aisleOverride = aisleOverride,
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
            listOf(GroceryAisle.PRODUCE, GroceryAisle.BAKERY, GroceryAisle.DAIRY_DELI),
            groups.map { it.aisle },
        )
        assertEquals(listOf("a"), groups.first { it.aisle == GroceryAisle.PRODUCE }.items.map { it.id })
    }

    /** Grup sırası mağazada yürünen sıradır; ekleme sırası değil. */
    @Test
    fun `grup sirasi reyon sirasini izler`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "tuz"), item("b", "domates")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(
            listOf(GroceryAisle.PRODUCE, GroceryAisle.SPICES_SAUCES),
            viewModel.state.value.groups.map { it.aisle },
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

        viewModel.onAction(ShoppingListAction.ToggleAisleCollapsed(GroceryAisle.PRODUCE))
        assertTrue(viewModel.state.value.groups.single().isCollapsed)

        viewModel.onAction(ShoppingListAction.ToggleAisleCollapsed(GroceryAisle.PRODUCE))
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

        viewModel.onAction(ShoppingListAction.ToggleAisleCollapsed(GroceryAisle.PRODUCE))

        val restored = createViewModel(savedState.afterProcessDeath())
        advanceUntilIdle()

        assertEquals(setOf(GroceryAisle.PRODUCE), restored.state.value.collapsedAisles)
        assertTrue(restored.state.value.groups.single { it.aisle == GroceryAisle.PRODUCE }.isCollapsed)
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

        viewModel.onAction(ShoppingListAction.SetAisle("a", GroceryAisle.DRY_GOODS))
        advanceUntilIdle()

        assertEquals(GroceryAisle.DRY_GOODS, viewModel.state.value.items.single().aisle)
        assertEquals(listOf(GroceryAisle.DRY_GOODS), viewModel.state.value.groups.map { it.aisle })
    }
}
