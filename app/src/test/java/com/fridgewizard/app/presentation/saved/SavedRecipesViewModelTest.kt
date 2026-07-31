package com.fridgewizard.app.presentation.saved

import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeHistoryEntry
import com.fridgewizard.app.domain.model.RecipeIngredient
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.model.RecipeStep
import com.fridgewizard.app.testing.FakeRecipeHistoryRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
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

class SavedRecipesViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private val testDispatcher = StandardTestDispatcher()
    private val repository = FakeSavedRecipeRepository()
    private val history = FakeRecipeHistoryRepository()

    private fun createViewModel() = SavedRecipesViewModel(
        savedRecipeRepository = repository,
        historyRepository = history,
        dispatchers = TestDispatcherProvider(testDispatcher),
    )

    private fun sampleRecipe(id: String, title: String = "Tarif $id") = Recipe(
        id = id,
        title = title,
        description = "Açıklama",
        language = RecipeLanguage.TURKISH,
        servings = 2,
        prepTimeMinutes = 10,
        cookTimeMinutes = 15,
        usedIngredients = listOf(
            RecipeIngredient(id = "ing-1", name = "yumurta", quantity = 3.0, unit = MeasurementUnit.PIECE),
        ),
        missingIngredients = emptyList(),
        steps = listOf(RecipeStep(order = 1, text = "Pişir.")),
        difficulty = "easy",
        cuisine = "Türk mutfağı",
        dietTags = emptyList(),
        allergenWarnings = emptyList(),
        safetyNotes = emptyList(),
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
    fun `initial state is loading until first emission`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        assertTrue(viewModel.state.value.isLoading)

        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertTrue(viewModel.state.value.recipes.isEmpty())
    }

    @Test
    fun `saved recipes are exposed in state`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1"))
        repository.save(sampleRecipe("rcp-2"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(2, viewModel.state.value.recipes.size)
    }

    @Test
    fun `repository updates flow into state`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.recipes.isEmpty())

        repository.save(sampleRecipe("rcp-1"))
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.recipes.size)
    }

    @Test
    fun `delete removes the recipe`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1"))
        repository.save(sampleRecipe("rcp-2"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(SavedRecipesAction.Delete("rcp-1"))
        advanceUntilIdle()

        assertEquals(listOf("rcp-2"), viewModel.state.value.recipes.map { it.recipe.id })
    }

    @Test
    fun `delete failure emits effect and keeps list intact`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        repository.failOnWrite = true
        viewModel.onAction(SavedRecipesAction.Delete("rcp-1"))
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.recipes.size)
        assertEquals(SavedRecipesEffect.DeleteFailed, viewModel.effects.first())
    }

    @Test
    fun `history entries are exposed newest first`() = runTest(testDispatcher) {
        history.seed(
            listOf(
                RecipeHistoryEntry(sampleRecipe("rcp-old"), generatedAtEpochMillis = 10L),
                RecipeHistoryEntry(sampleRecipe("rcp-new"), generatedAtEpochMillis = 20L),
            ),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(
            listOf("rcp-new", "rcp-old"),
            viewModel.state.value.history.map { it.recipe.id },
        )
    }

    @Test
    fun `section defaults to saved and can be switched`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(SavedSection.SAVED, viewModel.state.value.section)

        viewModel.onAction(SavedRecipesAction.SelectSection(SavedSection.HISTORY))

        assertEquals(SavedSection.HISTORY, viewModel.state.value.section)
    }

    @Test
    fun `clear history empties the history list`() = runTest(testDispatcher) {
        history.seed(listOf(RecipeHistoryEntry(sampleRecipe("rcp-1"), 1L)))
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(1, viewModel.state.value.history.size)

        viewModel.onAction(SavedRecipesAction.ClearHistory)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.history.isEmpty())
    }

    @Test
    fun `clear history failure emits effect and keeps entries`() = runTest(testDispatcher) {
        history.seed(listOf(RecipeHistoryEntry(sampleRecipe("rcp-1"), 1L)))
        val viewModel = createViewModel()
        advanceUntilIdle()

        history.failOnWrite = true
        viewModel.onAction(SavedRecipesAction.ClearHistory)
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.history.size)
        assertEquals(SavedRecipesEffect.ClearHistoryFailed, viewModel.effects.first())
    }

    @Test
    fun `search query narrows visible recipes with turkish folding`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1", title = "Sütlaç"))
        repository.save(sampleRecipe("rcp-2", title = "Izgara Köfte"))
        repository.save(sampleRecipe("rcp-3", title = "İncir Tatlısı"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(SavedRecipesAction.UpdateSearchQuery("sutlac"))
        assertEquals(listOf("rcp-1"), viewModel.state.value.visibleRecipes.map { it.recipe.id })

        viewModel.onAction(SavedRecipesAction.UpdateSearchQuery("incir"))
        assertEquals(listOf("rcp-3"), viewModel.state.value.visibleRecipes.map { it.recipe.id })

        viewModel.onAction(SavedRecipesAction.UpdateSearchQuery(""))
        assertEquals(3, viewModel.state.value.visibleRecipes.size)
    }

    @Test
    fun `favorites only filter shows only favorite recipes`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1"))
        repository.save(sampleRecipe("rcp-2"))
        repository.setFavorite("rcp-2", true)
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(SavedRecipesAction.ToggleFavoritesOnly)

        assertEquals(listOf("rcp-2"), viewModel.state.value.visibleRecipes.map { it.recipe.id })
    }

    @Test
    fun `search and favorites filters combine`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1", title = "Sütlaç"))
        repository.save(sampleRecipe("rcp-2", title = "Süt Kokteyli"))
        repository.setFavorite("rcp-2", true)
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(SavedRecipesAction.UpdateSearchQuery("süt"))
        viewModel.onAction(SavedRecipesAction.ToggleFavoritesOnly)

        assertEquals(listOf("rcp-2"), viewModel.state.value.visibleRecipes.map { it.recipe.id })
    }

    @Test
    fun `toggle favorite persists through the repository`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(SavedRecipesAction.ToggleFavorite("rcp-1"))
        advanceUntilIdle()
        assertTrue(viewModel.state.value.recipes.single().isFavorite)

        viewModel.onAction(SavedRecipesAction.ToggleFavorite("rcp-1"))
        advanceUntilIdle()
        assertFalse(viewModel.state.value.recipes.single().isFavorite)
    }

    @Test
    fun `toggle favorite failure emits effect`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        repository.failOnWrite = true
        viewModel.onAction(SavedRecipesAction.ToggleFavorite("rcp-1"))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.recipes.single().isFavorite)
        assertEquals(SavedRecipesEffect.FavoriteFailed, viewModel.effects.first())
    }
}
