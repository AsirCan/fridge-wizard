package com.fridgewizard.app.presentation.recipes

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.app.data.repository.FakeRecipeRepository
import com.fridgewizard.app.data.session.InMemoryRecipeSessionRepository
import com.fridgewizard.app.domain.model.Ingredient
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.domain.model.PendingRecipeInput
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.usecase.GenerateRecipeUseCase
import com.fridgewizard.app.testing.FakeRecipeHistoryRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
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

    private class SequentialIdGenerator : IdGenerator {
        private var counter = 0
        override fun newId(): String = "sli-${++counter}"
    }

    private val testDispatcher = StandardTestDispatcher()
    private val repository = FakeRecipeRepository(simulatedDelayMillis = 100L)
    private val session = InMemoryRecipeSessionRepository()
    private val savedRecipes = FakeSavedRecipeRepository()
    private val shoppingList = FakeShoppingListRepository()
    private val userPreferences = FakeUserPreferencesRepository()
    private val history = FakeRecipeHistoryRepository(clock = { 42_000L })

    private fun createViewModel(
        deviceLanguage: RecipeLanguage = RecipeLanguage.TURKISH,
        savedState: SavedStateHandle = SavedStateHandle(),
    ) = RecipesViewModel(
        generateRecipe = GenerateRecipeUseCase(repository),
        session = session,
        savedRecipeRepository = savedRecipes,
        shoppingListRepository = shoppingList,
        userPreferences = userPreferences,
        historyRepository = history,
        dispatchers = TestDispatcherProvider(testDispatcher),
        languageProvider = { deviceLanguage },
        idGenerator = SequentialIdGenerator(),
        clock = { 42_000L },
        savedState = savedState,
    )

    private fun seedSession(
        ingredients: List<Ingredient> = listOf(
            Ingredient(id = "ing-1", name = "yumurta", quantity = 3.0, unit = MeasurementUnit.PIECE),
        ),
        servings: Int = 2,
        maxTimeMinutes: Int? = null,
    ) {
        session.setPendingInput(
            PendingRecipeInput(ingredients = ingredients, servings = servings, maxTimeMinutes = maxTimeMinutes),
        )
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `stored diet and allergen preferences are applied to the request`() = runTest(testDispatcher) {
        userPreferences.setDietTags(setOf("vegetarian"))
        userPreferences.setAllergens(listOf("fındık"))
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        val recipe = viewModel.state.value.recipe
        assertNotNull(recipe)
        // Fake repository istekteki tercihleri yanıt alanlarına aynen yansıtır.
        assertTrue(recipe!!.dietTags.contains("vegetarian"))
        assertTrue(recipe.allergenWarnings.isNotEmpty())
    }

    @Test
    fun `stored cuisine preference is applied to the request`() = runTest(testDispatcher) {
        userPreferences.setPreferredCuisine("italian")
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        val recipe = viewModel.state.value.recipe
        assertNotNull(recipe)
        // Fake repository, istekteki mutfak tercihini yanıta yansıtır (issue #23).
        assertEquals("italian", recipe!!.cuisine)
    }

    @Test
    fun `generation starts automatically from session input`() = runTest(testDispatcher) {
        seedSession(servings = 4)
        val viewModel = createViewModel()

        assertTrue("loading state expected right after creation", viewModel.state.value.isLoading)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertNotNull(state.recipe)
        assertNull(state.error)
        assertEquals(4, state.recipe?.servings)
        assertEquals("yumurta", state.recipe?.usedIngredients?.first()?.name)
    }

    @Test
    fun `missing session input surfaces empty ingredients error`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertNull(state.recipe)
        assertEquals(AppError.Validation(ValidationCode.EMPTY_INGREDIENTS), state.error)
    }

    @Test
    fun `device language is used when no preference is stored`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel(deviceLanguage = RecipeLanguage.TURKISH)
        advanceUntilIdle()

        assertEquals(RecipeLanguage.TURKISH, viewModel.state.value.recipe?.language)
    }

    @Test
    fun `stored language preference overrides device language`() = runTest(testDispatcher) {
        userPreferences.setPreferredRecipeLanguage(RecipeLanguage.ENGLISH)
        seedSession()
        val viewModel = createViewModel(deviceLanguage = RecipeLanguage.TURKISH)
        advanceUntilIdle()

        assertEquals(RecipeLanguage.ENGLISH, viewModel.state.value.recipe?.language)
    }

    @Test
    fun `repository failure moves through loading to error`() = runTest(testDispatcher) {
        repository.failureMode = AppError.Network
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertNull(state.recipe)
        assertEquals(AppError.Network, state.error)
    }

    @Test
    fun `retry clears the error and succeeds`() = runTest(testDispatcher) {
        repository.failureMode = AppError.Timeout
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(AppError.Timeout, viewModel.state.value.error)

        repository.failureMode = null
        viewModel.onAction(RecipesAction.Retry)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertNull(state.error)
        assertNotNull(state.recipe)
    }

    @Test
    fun `duplicate retry while loading is ignored`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel()

        viewModel.onAction(RecipesAction.Retry)
        viewModel.onAction(RecipesAction.Retry)
        advanceUntilIdle()

        assertNotNull(viewModel.state.value.recipe)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun `successful generation is recorded into recipe history`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        val recipe = viewModel.state.value.recipe
        assertNotNull(recipe)
        assertEquals(1, history.entries.size)
        assertEquals(recipe!!.id, history.entries.single().recipe.id)
    }

    @Test
    fun `history persistence failure does not break the recipe flow`() = runTest(testDispatcher) {
        history.failOnWrite = true
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertNotNull("recipe should still be shown", state.recipe)
        assertNull(state.error)
        assertTrue(history.entries.isEmpty())
    }

    @Test
    fun `failed generation is not recorded into history`() = runTest(testDispatcher) {
        repository.failureMode = AppError.Network
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(0, history.recordCallCount)
    }

    @Test
    fun `saving the recipe persists it and emits saved effect`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isSaved)
        assertFalse(state.isSaving)
        assertEquals(1, savedRecipes.recipes.size)
        assertEquals(state.recipe?.id, savedRecipes.recipes.single().id)
        assertEquals(RecipesEffect.RecipeSaved, viewModel.effects.first())
    }

    @Test
    fun `save failure emits save failed effect and stays unsaved`() = runTest(testDispatcher) {
        seedSession()
        savedRecipes.failOnWrite = true
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isSaved)
        assertFalse(state.isSaving)
        assertTrue(savedRecipes.recipes.isEmpty())
        assertEquals(RecipesEffect.SaveFailed, viewModel.effects.first())
    }

    @Test
    fun `saving twice does not duplicate the record`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe)
        advanceUntilIdle()
        viewModel.onAction(RecipesAction.SaveRecipe)
        advanceUntilIdle()

        assertEquals(1, savedRecipes.recipes.size)
    }

    @Test
    fun `save without a recipe is ignored`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe)
        advanceUntilIdle()

        assertTrue(savedRecipes.recipes.isEmpty())
        assertFalse(viewModel.state.value.isSaved)
    }

    @Test
    fun `missing ingredients are added to shopping list with recipe source`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()
        val recipe = viewModel.state.value.recipe!!

        viewModel.onAction(RecipesAction.AddMissingToShoppingList)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isAddedToShoppingList)
        assertFalse(state.isAddingToShoppingList)
        assertEquals(recipe.missingIngredients.size, shoppingList.items.size)
        val item = shoppingList.items.single()
        assertEquals("zeytinyağı", item.name)
        assertEquals(recipe.title, item.sourceRecipeTitle)
        assertEquals(42_000L, item.addedAtEpochMillis)
        assertEquals(RecipesEffect.AddedToShoppingList, viewModel.effects.first())
    }

    @Test
    fun `shopping list failure emits failure effect and allows retry`() = runTest(testDispatcher) {
        seedSession()
        shoppingList.failOnWrite = true
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.AddMissingToShoppingList)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isAddedToShoppingList)
        assertTrue(shoppingList.items.isEmpty())
        assertEquals(RecipesEffect.AddToShoppingListFailed, viewModel.effects.first())

        shoppingList.failOnWrite = false
        viewModel.onAction(RecipesAction.AddMissingToShoppingList)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isAddedToShoppingList)
        assertEquals(1, shoppingList.items.size)
    }

    @Test
    fun `adding to shopping list twice is ignored`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.AddMissingToShoppingList)
        advanceUntilIdle()
        viewModel.onAction(RecipesAction.AddMissingToShoppingList)
        advanceUntilIdle()

        assertEquals(1, shoppingList.addCallCount)
    }

    @Test
    fun `add to shopping list without a recipe is ignored`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.AddMissingToShoppingList)
        advanceUntilIdle()

        assertEquals(0, shoppingList.addCallCount)
    }

    // --- Süreç ölümü (issue #16, ADR-0014) ---

    /**
     * Ekranın en pahalı içeriği üretilmiş tariftir: yeniden istemek hem para
     * hem saniyeler harcar, üstelik AI aynı girdiye **başka** bir tarif
     * dönebildiği için kullanıcı okuduğu tarifi kaybederdi. Geçmişe zaten
     * yazılmış olan tarif kimliğiyle geri okunur; yeni bir üretim yapılmadığı
     * [FakeRecipeHistoryRepository.recordCallCount] ile sabitlenir.
     */
    @Test
    fun `sürec olumunden sonra tarif gecmisten geri gelir`() = runTest(testDispatcher) {
        seedSession()
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState = savedState)
        advanceUntilIdle()
        val original = viewModel.state.value.recipe
        assertNotNull(original)
        assertEquals(1, history.recordCallCount)

        // Oturum deposu bellek içidir (ADR-0003): süreçle birlikte o da öldü.
        session.clear()
        val restored = createViewModel(savedState = savedState.afterProcessDeath())
        advanceUntilIdle()

        assertEquals(original, restored.state.value.recipe)
        assertNull(restored.state.value.error)
        assertFalse(restored.state.value.isLoading)
        assertEquals("tarif ikinci kez üretilmiş", 1, history.recordCallCount)
    }

    /** Kaydedildi/listeye eklendi rozetleri de dönmeli; aksi halde kullanıcı ikinci kez kaydeder. */
    @Test
    fun `kaydedildi isareti sürec olumunde korunur`() = runTest(testDispatcher) {
        seedSession()
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState = savedState)
        advanceUntilIdle()
        viewModel.onAction(RecipesAction.SaveRecipe)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isSaved)

        session.clear()
        val restored = createViewModel(savedState = savedState.afterProcessDeath())
        advanceUntilIdle()

        assertTrue(restored.state.value.isSaved)
    }

    /**
     * Geçmiş en iyi çabadır: kayıt hiç düşmemiş ya da kullanıcı geçmişi
     * temizlemiş olabilir. O zaman tek dürüst davranış yeniden üretmektir —
     * ve bunun için girdi de kayıtlı durumdan gelmeli, çünkü oturum deposu öldü.
     */
    @Test
    fun `gecmiste bulunamayan tarif kayitli girdiyle yeniden uretilir`() = runTest(testDispatcher) {
        seedSession()
        val savedState = SavedStateHandle()
        createViewModel(savedState = savedState)
        advanceUntilIdle()

        session.clear()
        history.seed(emptyList())
        val restored = createViewModel(savedState = savedState.afterProcessDeath())
        advanceUntilIdle()

        val state = restored.state.value
        assertNotNull(state.recipe)
        assertNull(state.error)
        assertEquals("tarif yeniden üretilmeliydi", 2, history.recordCallCount)
    }

    /** "Yeniden dene", oturum girdisi ölmüş olsa da çalışmalı. */
    @Test
    fun `yeniden dene sürec olumunden sonra da calisir`() = runTest(testDispatcher) {
        seedSession()
        val savedState = SavedStateHandle()
        createViewModel(savedState = savedState)
        advanceUntilIdle()

        session.clear()
        val restored = createViewModel(savedState = savedState.afterProcessDeath())
        advanceUntilIdle()
        restored.onAction(RecipesAction.Retry)
        advanceUntilIdle()

        val state = restored.state.value
        assertNotNull(state.recipe)
        assertNull(state.error)
    }

    /**
     * Hiç üretim yapılmadan gelinen ekran (kayıtlı girdi de yok) eskisi gibi
     * "malzeme yok" hatası vermeli — süreç ölümü desteği bu yolu değiştirmez.
     */
    @Test
    fun `kayitli girdi de yoksa bos malzeme hatasi korunur`() = runTest(testDispatcher) {
        val viewModel = createViewModel(savedState = SavedStateHandle())
        advanceUntilIdle()

        assertEquals(
            AppError.Validation(ValidationCode.EMPTY_INGREDIENTS),
            viewModel.state.value.error,
        )
    }
}
