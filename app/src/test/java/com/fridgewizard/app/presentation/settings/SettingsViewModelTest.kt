package com.fridgewizard.app.presentation.settings

import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.domain.model.DietTags
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.model.RecipeRequest
import com.fridgewizard.app.presentation.common.AppLocaleApplier
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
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

class SettingsViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    /** Uygulanan arayüz dillerini kaydeder; null = cihaz dili seçimi. */
    private class RecordingLocaleApplier : AppLocaleApplier {
        val applied = mutableListOf<RecipeLanguage?>()
        override fun apply(language: RecipeLanguage?) {
            applied += language
        }
    }

    private val testDispatcher = StandardTestDispatcher()
    private val localeApplier = RecordingLocaleApplier()

    private fun createViewModel(repository: FakeUserPreferencesRepository) = SettingsViewModel(
        userPreferences = repository,
        dispatchers = TestDispatcherProvider(testDispatcher),
        localeApplier = localeApplier,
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
    fun `initial state reflects stored preference`() = runTest(testDispatcher) {
        val viewModel = createViewModel(FakeUserPreferencesRepository(RecipeLanguage.ENGLISH))
        assertTrue(viewModel.state.value.isLoading)

        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(RecipeLanguage.ENGLISH, state.preferredLanguage)
    }

    @Test
    fun `no stored preference maps to device default`() = runTest(testDispatcher) {
        val viewModel = createViewModel(FakeUserPreferencesRepository())
        advanceUntilIdle()

        assertNull(viewModel.state.value.preferredLanguage)
    }

    @Test
    fun `selecting a language persists and updates state`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.SetPreferredLanguage(RecipeLanguage.TURKISH))
        advanceUntilIdle()

        assertEquals(RecipeLanguage.TURKISH, viewModel.state.value.preferredLanguage)
        assertEquals(RecipeLanguage.TURKISH, repository.preferredRecipeLanguage.first())
        assertEquals(listOf<RecipeLanguage?>(RecipeLanguage.TURKISH), localeApplier.applied)
    }

    @Test
    fun `selecting device default clears the stored preference`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository(RecipeLanguage.ENGLISH)
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.SetPreferredLanguage(null))
        advanceUntilIdle()

        assertNull(viewModel.state.value.preferredLanguage)
        assertNull(repository.preferredRecipeLanguage.first())
        assertEquals(listOf<RecipeLanguage?>(null), localeApplier.applied)
    }

    @Test
    fun `diet tag toggles on and off and persists`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.ToggleDietTag(DietTags.VEGETARIAN))
        advanceUntilIdle()
        assertEquals(setOf(DietTags.VEGETARIAN), viewModel.state.value.dietTags)
        assertEquals(setOf(DietTags.VEGETARIAN), repository.dietTags.first())

        viewModel.onAction(SettingsAction.ToggleDietTag(DietTags.VEGETARIAN))
        advanceUntilIdle()
        assertTrue(viewModel.state.value.dietTags.isEmpty())
        assertTrue(repository.dietTags.first().isEmpty())
    }

    @Test
    fun `allergen is added trimmed and duplicates are ignored case-insensitively`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.UpdateAllergenDraft("  Fındık  "))
        viewModel.onAction(SettingsAction.AddAllergen)
        advanceUntilIdle()
        assertEquals(listOf("Fındık"), repository.allergens.first())
        assertEquals("", viewModel.state.value.allergenDraft)

        viewModel.onAction(SettingsAction.UpdateAllergenDraft("fındık"))
        viewModel.onAction(SettingsAction.AddAllergen)
        advanceUntilIdle()
        assertEquals(listOf("Fındık"), repository.allergens.first())
    }

    @Test
    fun `blank allergen draft is ignored`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.UpdateAllergenDraft("   "))
        viewModel.onAction(SettingsAction.AddAllergen)
        advanceUntilIdle()

        assertTrue(repository.allergens.first().isEmpty())
    }

    @Test
    fun `allergen list is capped at the contract limit`() = runTest(testDispatcher) {
        val initial = (1..RecipeRequest.MAX_ALLERGENS).map { "alerjen$it" }
        val repository = FakeUserPreferencesRepository(initialAllergens = initial)
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.UpdateAllergenDraft("fazla"))
        viewModel.onAction(SettingsAction.AddAllergen)
        advanceUntilIdle()

        assertEquals(initial, repository.allergens.first())
        assertTrue(viewModel.state.value.isAllergenLimitReached)
    }

    @Test
    fun `allergen can be removed`() = runTest(testDispatcher) {
        val repository = FakeUserPreferencesRepository(initialAllergens = listOf("fındık", "süt"))
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(SettingsAction.RemoveAllergen("fındık"))
        advanceUntilIdle()

        assertEquals(listOf("süt"), repository.allergens.first())
    }
}
