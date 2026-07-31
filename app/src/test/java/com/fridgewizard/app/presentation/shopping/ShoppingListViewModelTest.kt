package com.fridgewizard.app.presentation.shopping

import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.domain.model.ShoppingListItem
import com.fridgewizard.app.testing.FakeShoppingListRepository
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

    private fun createViewModel() = ShoppingListViewModel(
        shoppingListRepository = repository,
        dispatchers = TestDispatcherProvider(testDispatcher),
    )

    private fun item(id: String, name: String, checked: Boolean = false) = ShoppingListItem(
        id = id,
        name = name,
        quantity = 1.0,
        unit = MeasurementUnit.PIECE,
        isChecked = checked,
        sourceRecipeTitle = null,
        addedAtEpochMillis = 1_000L,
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
}
