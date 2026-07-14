package com.fridgewizard.app.presentation.recipes

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.data.repository.FakeRecipeRepository
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.usecase.GenerateRecipeUseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RecipesViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private val testDispatcher = StandardTestDispatcher()
    private val repository = FakeRecipeRepository(simulatedDelayMillis = 100L)

    private fun createViewModel() = RecipesViewModel(
        generateRecipe = GenerateRecipeUseCase(repository),
        dispatchers = TestDispatcherProvider(testDispatcher),
        languageProvider = { RecipeLanguage.TURKISH },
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
    fun `initial state is empty`() {
        val state = createViewModel().state.value
        assertFalse(state.isLoading)
        assertNull(state.recipe)
        assertNull(state.error)
    }

    @Test
    fun `generate action moves through loading to content`() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        viewModel.onAction(RecipesAction.GenerateSampleRecipe)
        assertTrue("loading state expected right after action", viewModel.state.value.isLoading)

        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertNotNull(state.recipe)
        assertNull(state.error)
        assertEquals(RecipeLanguage.TURKISH, state.recipe?.language)
    }

    @Test
    fun `repository failure moves through loading to error`() = runTest(testDispatcher) {
        repository.failureMode = AppError.Network
        val viewModel = createViewModel()

        viewModel.onAction(RecipesAction.GenerateSampleRecipe)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertNull(state.recipe)
        assertEquals(AppError.Network, state.error)
    }

    @Test
    fun `error is cleared when a new attempt succeeds`() = runTest(testDispatcher) {
        repository.failureMode = AppError.Timeout
        val viewModel = createViewModel()

        viewModel.onAction(RecipesAction.GenerateSampleRecipe)
        advanceUntilIdle()
        assertEquals(AppError.Timeout, viewModel.state.value.error)

        repository.failureMode = null
        viewModel.onAction(RecipesAction.GenerateSampleRecipe)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertNull(state.error)
        assertNotNull(state.recipe)
    }

    @Test
    fun `duplicate action while loading is ignored`() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        viewModel.onAction(RecipesAction.GenerateSampleRecipe)
        viewModel.onAction(RecipesAction.GenerateSampleRecipe)
        advanceUntilIdle()

        assertNotNull(viewModel.state.value.recipe)
        assertFalse(viewModel.state.value.isLoading)
    }
}
