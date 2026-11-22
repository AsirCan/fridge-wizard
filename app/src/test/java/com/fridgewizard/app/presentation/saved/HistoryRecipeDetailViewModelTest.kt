package com.fridgewizard.app.presentation.saved

import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.model.RecipeHistoryEntry
import com.fridgewizard.app.core.model.RecipePersonalization
import com.fridgewizard.app.testing.FakeRecipeHistoryRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.sampleRecipe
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

class HistoryRecipeDetailViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private val testDispatcher = StandardTestDispatcher()
    private val history = FakeRecipeHistoryRepository()
    private val savedRecipes = FakeSavedRecipeRepository()
    private val userPreferences = FakeUserPreferencesRepository()

    private fun createViewModel() = HistoryRecipeDetailViewModel(
        historyRepository = history,
        savedRecipeRepository = savedRecipes,
        userPreferences = userPreferences,
        dispatchers = TestDispatcherProvider(testDispatcher),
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
    fun `history entries flow into state`() = runTest(testDispatcher) {
        history.seed(listOf(RecipeHistoryEntry(sampleRecipe("rcp-1"), 1L)))
        val viewModel = createViewModel()
        assertTrue(viewModel.state.value.isLoading)

        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf("rcp-1"), viewModel.state.value.history.map { it.recipe.id })
    }

    @Test
    fun `saving from history persists into saved recipes and emits effect`() = runTest(testDispatcher) {
        val recipe = sampleRecipe("rcp-1")
        history.seed(listOf(RecipeHistoryEntry(recipe, 1L)))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(HistoryRecipeDetailAction.SaveRecipe("rcp-1"))
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isSaved)
        assertFalse(viewModel.state.value.isSaving)
        assertEquals(listOf("rcp-1"), savedRecipes.recipes.map { it.id })
        assertEquals(HistoryRecipeDetailEffect.RecipeSaved, viewModel.effects.first())
    }

    @Test
    fun `save failure emits failed effect and stays unsaved`() = runTest(testDispatcher) {
        history.seed(listOf(RecipeHistoryEntry(sampleRecipe("rcp-1"), 1L)))
        savedRecipes.failOnWrite = true
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(HistoryRecipeDetailAction.SaveRecipe("rcp-1"))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isSaved)
        assertFalse(viewModel.state.value.isSaving)
        assertTrue(savedRecipes.recipes.isEmpty())
        assertEquals(HistoryRecipeDetailEffect.SaveFailed, viewModel.effects.first())
    }

    @Test
    fun `saving an unknown id is ignored`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(HistoryRecipeDetailAction.SaveRecipe("rcp-missing"))
        advanceUntilIdle()

        assertTrue(savedRecipes.recipes.isEmpty())
        assertFalse(viewModel.state.value.isSaved)
    }

    @Test
    fun `saving twice does not duplicate`() = runTest(testDispatcher) {
        history.seed(listOf(RecipeHistoryEntry(sampleRecipe("rcp-1"), 1L)))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(HistoryRecipeDetailAction.SaveRecipe("rcp-1"))
        advanceUntilIdle()
        viewModel.onAction(HistoryRecipeDetailAction.SaveRecipe("rcp-1"))
        advanceUntilIdle()

        assertEquals(1, savedRecipes.recipes.size)
        assertTrue(viewModel.state.value.isSaved)
    }

    @Test
    fun `OpenSaveSheet alt sayfayi acar DismissSaveSheet kapatir`() = runTest(testDispatcher) {
        history.seed(listOf(RecipeHistoryEntry(sampleRecipe("rcp-1"), 1L)))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(HistoryRecipeDetailAction.OpenSaveSheet)
        assertTrue(viewModel.state.value.showSaveSheet)

        viewModel.onAction(HistoryRecipeDetailAction.DismissSaveSheet)
        assertFalse(viewModel.state.value.showSaveSheet)
    }

    @Test
    fun `gecmisten kisisellestirmeyle kaydetme ad ve notu repoya iletir`() = runTest(testDispatcher) {
        history.seed(listOf(RecipeHistoryEntry(sampleRecipe("rcp-1"), 1L)))
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onAction(HistoryRecipeDetailAction.OpenSaveSheet)

        val personalization = RecipePersonalization(
            userTitle = "Kışlık güveç",
            userNote = "Sarımsağı bol koy",
        )
        viewModel.onAction(HistoryRecipeDetailAction.SaveRecipe("rcp-1", personalization))
        advanceUntilIdle()

        val saved = savedRecipes.saved.single()
        assertFalse(viewModel.state.value.showSaveSheet)
        assertTrue(viewModel.state.value.isSaved)
        assertEquals("Kışlık güveç", saved.userTitle)
        assertEquals("Sarımsağı bol koy", saved.userNote)
        assertEquals("Kışlık güveç", saved.displayTitle)
    }

    @Test
    fun `gecmisten adi degistirmeden kaydetme personalization null iletir`() = runTest(testDispatcher) {
        history.seed(listOf(RecipeHistoryEntry(sampleRecipe("rcp-1"), 1L)))
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onAction(HistoryRecipeDetailAction.OpenSaveSheet)

        viewModel.onAction(HistoryRecipeDetailAction.SaveRecipe("rcp-1", personalization = null))
        advanceUntilIdle()

        val saved = savedRecipes.saved.single()
        assertFalse(viewModel.state.value.showSaveSheet)
        assertTrue(viewModel.state.value.isSaved)
        assertNull(saved.userTitle)
        assertNull(saved.userNote)
        assertFalse(saved.isPersonalized)
    }

    @Test
    fun `kullanici alerjenleri gecmis detay durumuna akar`() = runTest(testDispatcher) {
        userPreferences.setAllergens(listOf("yer fıstığı", "süt"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(listOf("yer fıstığı", "süt"), viewModel.state.value.userAllergens)
    }

    @Test
    fun `gecmisten tarif silme hedef kaydi kaldirir ve RecipeDeleted yayar`() = runTest(testDispatcher) {
        history.seed(
            listOf(
                RecipeHistoryEntry(sampleRecipe("rcp-1"), 1L),
                RecipeHistoryEntry(sampleRecipe("rcp-2"), 2L),
            ),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(HistoryRecipeDetailAction.DeleteRecipe("rcp-1"))
        advanceUntilIdle()

        assertEquals(listOf("rcp-2"), history.entries.map { it.recipe.id })
        assertEquals(HistoryRecipeDetailEffect.RecipeDeleted, viewModel.effects.first())
    }
}
