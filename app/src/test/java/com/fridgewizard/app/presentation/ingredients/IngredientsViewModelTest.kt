package com.fridgewizard.app.presentation.ingredients

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.app.data.session.InMemoryRecipeSessionRepository
import com.fridgewizard.app.data.session.InMemoryRecognitionSessionRepository
import com.fridgewizard.app.domain.model.Ingredient
import com.fridgewizard.app.domain.model.IngredientSource
import com.fridgewizard.shared.contract.RecipeRequestLimits
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.domain.model.PantryItem
import com.fridgewizard.app.domain.model.RecipeRequest
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.testing.afterProcessDeath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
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

class IngredientsViewModelTest {

    private class SequentialIdGenerator : IdGenerator {
        private var counter = 0
        override fun newId(): String = "id-${++counter}"
    }

    /** Kiler varsayılan olarak boştur; testler gerektiğinde [pantryItems]'i doldurur. */
    private class FakePantryRepository : PantryRepository {
        val pantryItems = MutableStateFlow<List<PantryItem>>(emptyList())
        override fun observeItems(): Flow<List<PantryItem>> = pantryItems
        override suspend fun getItems(): List<PantryItem> = pantryItems.value
        override suspend fun upsert(item: PantryItem) = Unit
        override suspend fun delete(itemId: String) = Unit
        override suspend fun clearAll() = Unit
    }

    private val testDispatcher = StandardTestDispatcher()
    private val session = InMemoryRecipeSessionRepository()
    private val recognitionSession = InMemoryRecognitionSessionRepository()
    private val pantryRepository = FakePantryRepository()

    private fun createViewModel(savedState: SavedStateHandle = SavedStateHandle()) = IngredientsViewModel(
        session = session,
        recognitionSession = recognitionSession,
        idGenerator = SequentialIdGenerator(),
        pantryRepository = pantryRepository,
        savedState = savedState,
    )

    private fun IngredientsViewModel.submit(name: String, quantity: String = "", unit: String = "") {
        onAction(IngredientsAction.UpdateDraftName(name))
        onAction(IngredientsAction.UpdateDraftQuantity(quantity))
        onAction(IngredientsAction.UpdateDraftUnit(unit))
        onAction(IngredientsAction.SubmitDraft)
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
    fun `initial state has no ingredients and default servings`() {
        val state = createViewModel().state.value
        assertTrue(state.ingredients.isEmpty())
        assertEquals("", state.draftName)
        assertEquals("", state.draftQuantity)
        assertEquals("", state.draftUnit)
        assertEquals(IngredientsUiState.DEFAULT_SERVINGS, state.servings)
        assertEquals("", state.maxTimeText)
        assertNull(state.inputError)
        assertFalse(state.canContinue)
    }

    @Test
    fun `submitting a valid draft adds a user-verified ingredient and clears the draft`() {
        val viewModel = createViewModel()

        viewModel.submit(name = " Domates ", quantity = "1,5", unit = "bardak")

        val state = viewModel.state.value
        assertEquals(1, state.ingredients.size)
        val ingredient = state.ingredients.first()
        assertEquals("id-1", ingredient.id)
        assertEquals("Domates", ingredient.name)
        assertEquals(1.5, ingredient.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.CUP, ingredient.unit)
        assertEquals(IngredientSource.USER, ingredient.source)
        assertTrue(ingredient.userVerified)
        assertEquals("", state.draftName)
        assertEquals("", state.draftQuantity)
        assertEquals("", state.draftUnit)
        assertNull(state.inputError)
        assertTrue(state.canContinue)
    }

    @Test
    fun `draft without quantity and unit is accepted`() {
        val viewModel = createViewModel()

        viewModel.submit(name = "tuz")

        val ingredient = viewModel.state.value.ingredients.single()
        assertNull(ingredient.quantity)
        assertNull(ingredient.unit)
    }

    @Test
    fun `blank name is rejected with name required error`() {
        val viewModel = createViewModel()

        viewModel.submit(name = "   ")

        val state = viewModel.state.value
        assertTrue(state.ingredients.isEmpty())
        assertEquals(IngredientInputError.NAME_REQUIRED, state.inputError)
    }

    @Test
    fun `name longer than contract limit is rejected`() {
        val viewModel = createViewModel()

        viewModel.submit(name = "a".repeat(RecipeRequestLimits.MAX_INGREDIENT_NAME_LENGTH + 1))

        val state = viewModel.state.value
        assertTrue(state.ingredients.isEmpty())
        assertEquals(IngredientInputError.NAME_TOO_LONG, state.inputError)
    }

    @Test
    fun `non numeric quantity is rejected`() {
        val viewModel = createViewModel()

        viewModel.submit(name = "un", quantity = "abc")

        assertEquals(IngredientInputError.QUANTITY_INVALID, viewModel.state.value.inputError)
        assertTrue(viewModel.state.value.ingredients.isEmpty())
    }

    @Test
    fun `zero or negative quantity is rejected`() {
        val viewModel = createViewModel()

        viewModel.submit(name = "un", quantity = "0")
        assertEquals(IngredientInputError.QUANTITY_INVALID, viewModel.state.value.inputError)

        viewModel.submit(name = "un", quantity = "-2")
        assertEquals(IngredientInputError.QUANTITY_INVALID, viewModel.state.value.inputError)
        assertTrue(viewModel.state.value.ingredients.isEmpty())
    }

    @Test
    fun `non finite quantity is rejected`() {
        val viewModel = createViewModel()

        viewModel.submit(name = "un", quantity = "Infinity")

        assertEquals(IngredientInputError.QUANTITY_INVALID, viewModel.state.value.inputError)
        assertTrue(viewModel.state.value.ingredients.isEmpty())
    }

    @Test
    fun `unknown unit is rejected without guessing`() {
        val viewModel = createViewModel()

        viewModel.submit(name = "un", quantity = "2", unit = "kutu")

        assertEquals(IngredientInputError.UNIT_UNKNOWN, viewModel.state.value.inputError)
        assertTrue(viewModel.state.value.ingredients.isEmpty())
    }

    @Test
    fun `duplicate ingredient name is rejected case insensitively`() {
        val viewModel = createViewModel()

        viewModel.submit(name = "domates")
        viewModel.submit(name = " DOMATES ")

        val state = viewModel.state.value
        assertEquals(1, state.ingredients.size)
        assertEquals(IngredientInputError.DUPLICATE_INGREDIENT, state.inputError)
    }

    @Test
    fun `ingredient limit of contract maximum is enforced`() {
        val viewModel = createViewModel()

        repeat(RecipeRequestLimits.MAX_INGREDIENTS) { index ->
            viewModel.submit(name = "malzeme-$index")
        }
        assertEquals(RecipeRequestLimits.MAX_INGREDIENTS, viewModel.state.value.ingredients.size)

        viewModel.submit(name = "fazla-malzeme")

        val state = viewModel.state.value
        assertEquals(RecipeRequestLimits.MAX_INGREDIENTS, state.ingredients.size)
        assertEquals(IngredientInputError.TOO_MANY_INGREDIENTS, state.inputError)
    }

    @Test
    fun `editing the draft clears the previous input error`() {
        val viewModel = createViewModel()
        viewModel.submit(name = "   ")
        assertNotNull(viewModel.state.value.inputError)

        viewModel.onAction(IngredientsAction.UpdateDraftName("yumurta"))

        assertNull(viewModel.state.value.inputError)
    }

    @Test
    fun `remove ingredient deletes only the matching id`() {
        val viewModel = createViewModel()
        viewModel.submit(name = "yumurta")
        viewModel.submit(name = "domates")

        viewModel.onAction(IngredientsAction.RemoveIngredient("id-1"))

        val state = viewModel.state.value
        assertEquals(1, state.ingredients.size)
        assertEquals("domates", state.ingredients.single().name)
    }

    @Test
    fun `servings stay within contract bounds`() {
        val viewModel = createViewModel()

        repeat(20) { viewModel.onAction(IngredientsAction.IncreaseServings) }
        assertEquals(RecipeRequestLimits.SERVINGS_RANGE.last, viewModel.state.value.servings)

        repeat(20) { viewModel.onAction(IngredientsAction.DecreaseServings) }
        assertEquals(RecipeRequestLimits.SERVINGS_RANGE.first, viewModel.state.value.servings)
    }

    @Test
    fun `continue with no ingredients is rejected`() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        viewModel.onAction(IngredientsAction.ContinueToRecipes)
        advanceUntilIdle()

        assertEquals(IngredientInputError.EMPTY_INGREDIENTS, viewModel.state.value.inputError)
        assertNull(session.pendingInput.value)
    }

    @Test
    fun `continue with invalid max time is rejected`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        viewModel.submit(name = "yumurta")

        viewModel.onAction(IngredientsAction.UpdateMaxTime("3"))
        viewModel.onAction(IngredientsAction.ContinueToRecipes)
        advanceUntilIdle()
        assertEquals(IngredientInputError.MAX_TIME_INVALID, viewModel.state.value.inputError)

        viewModel.onAction(IngredientsAction.UpdateMaxTime("abc"))
        viewModel.onAction(IngredientsAction.ContinueToRecipes)
        advanceUntilIdle()
        assertEquals(IngredientInputError.MAX_TIME_INVALID, viewModel.state.value.inputError)

        assertNull(session.pendingInput.value)
    }

    @Test
    fun `continue stores pending input and emits navigation effect`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        viewModel.submit(name = "yumurta", quantity = "3", unit = "adet")
        viewModel.onAction(IngredientsAction.IncreaseServings)
        viewModel.onAction(IngredientsAction.UpdateMaxTime(" 30 "))

        viewModel.onAction(IngredientsAction.ContinueToRecipes)
        advanceUntilIdle()

        val pending = session.pendingInput.value
        assertNotNull(pending)
        assertEquals(1, pending!!.ingredients.size)
        assertEquals("yumurta", pending.ingredients.single().name)
        assertEquals(IngredientsUiState.DEFAULT_SERVINGS + 1, pending.servings)
        assertEquals(30, pending.maxTimeMinutes)

        assertEquals(IngredientsEffect.NavigateToRecipes, viewModel.effects.first())
    }

    @Test
    fun `pantry items join the recipe request`() = runTest(testDispatcher) {
        pantryRepository.pantryItems.value = listOf(
            PantryItem(id = "p1", name = "tuz", addedAtEpochMillis = 0),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.submit(name = "yumurta")

        viewModel.onAction(IngredientsAction.ContinueToRecipes)
        advanceUntilIdle()

        val pending = session.pendingInput.value
        assertNotNull(pending)
        assertEquals(listOf("yumurta", "tuz"), pending!!.ingredients.map { it.name })
        assertEquals(
            IngredientSource.PANTRY,
            pending.ingredients.first { it.name == "tuz" }.source,
        )
    }

    @Test
    fun `pantry alone is enough to continue`() = runTest(testDispatcher) {
        pantryRepository.pantryItems.value = listOf(
            PantryItem(id = "p1", name = "tuz", addedAtEpochMillis = 0),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertTrue("kiler doluyken devam edilebilmeli", viewModel.state.value.canContinue)
        viewModel.onAction(IngredientsAction.ContinueToRecipes)
        advanceUntilIdle()

        assertNull("acik dugme hata uretmemeli", viewModel.state.value.inputError)
        assertNotNull(session.pendingInput.value)
    }

    @Test
    fun `user ingredient wins over pantry duplicate`() = runTest(testDispatcher) {
        pantryRepository.pantryItems.value = listOf(
            PantryItem(id = "p1", name = "Yumurta", quantity = 99.0, addedAtEpochMillis = 0),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.submit(name = "yumurta", quantity = "2")

        viewModel.onAction(IngredientsAction.ContinueToRecipes)
        advanceUntilIdle()

        val pending = session.pendingInput.value!!
        assertEquals(1, pending.ingredients.size)
        assertEquals(2.0, pending.ingredients.single().quantity!!, 0.001)
    }

    @Test
    fun `continue without max time stores null max time`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        viewModel.submit(name = "yumurta")

        viewModel.onAction(IngredientsAction.ContinueToRecipes)
        advanceUntilIdle()

        val pending = session.pendingInput.value
        assertNotNull(pending)
        assertNull(pending!!.maxTimeMinutes)
    }

    private fun recognized(id: String, name: String) = Ingredient(
        id = id,
        name = name,
        source = IngredientSource.IMAGE,
        confidence = 0.9,
        userVerified = true,
    )

    @Test
    fun `recognized ingredients are merged into the list and session is consumed`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        recognitionSession.publish(listOf(recognized("r-1", "domates"), recognized("r-2", "maydanoz")))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("domates", "maydanoz"), state.ingredients.map { it.name })
        assertTrue(recognitionSession.recognizedIngredients.value.isEmpty())
    }

    @Test
    fun `recognized duplicates by name are skipped`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        viewModel.submit(name = "Domates")
        advanceUntilIdle()

        recognitionSession.publish(listOf(recognized("r-1", " domates "), recognized("r-2", "biber")))
        advanceUntilIdle()

        assertEquals(listOf("Domates", "biber"), viewModel.state.value.ingredients.map { it.name })
    }

    @Test
    fun `recognized additions respect the contract maximum`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        repeat(RecipeRequestLimits.MAX_INGREDIENTS - 1) { index -> viewModel.submit(name = "malzeme-$index") }
        advanceUntilIdle()

        recognitionSession.publish(listOf(recognized("r-1", "domates"), recognized("r-2", "biber")))
        advanceUntilIdle()

        assertEquals(RecipeRequestLimits.MAX_INGREDIENTS, viewModel.state.value.ingredients.size)
    }

    // --- Süreç ölümü (issue #16, ADR-0014) ---

    /**
     * Bu ekranın en pahalı içeriği kullanıcının tek tek yazdığı listedir.
     * Malzemenin miktarı ve birimi de korunmalı: yalnız adların dönmesi,
     * kullanıcıya "listen duruyor" der ama isteği sessizce değiştirirdi.
     */
    @Test
    fun `sürec olumunden sonra malzeme listesi ve form korunur`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState)
        viewModel.submit(name = "Yumurta", quantity = "3", unit = "adet")
        viewModel.submit(name = "Un", quantity = "250", unit = "gram")
        viewModel.onAction(IngredientsAction.IncreaseServings)
        viewModel.onAction(IngredientsAction.UpdateMaxTime("45"))
        // Yarım kalmış taslak da kullanıcının emeğidir.
        viewModel.onAction(IngredientsAction.UpdateDraftName("Süt"))
        advanceUntilIdle()

        val restored = createViewModel(savedState.afterProcessDeath())
        advanceUntilIdle()

        val state = restored.state.value
        assertEquals(listOf("Yumurta", "Un"), state.ingredients.map { it.name })
        assertEquals(3.0, state.ingredients[0].quantity!!, 0.0001)
        assertEquals(MeasurementUnit.PIECE, state.ingredients[0].unit)
        assertEquals(MeasurementUnit.GRAM, state.ingredients[1].unit)
        assertEquals(IngredientsUiState.DEFAULT_SERVINGS + 1, state.servings)
        assertEquals("45", state.maxTimeText)
        assertEquals("Süt", state.draftName)
    }

    /** Geri yüklenen liste, ölümden önceki gibi tarif isteğine dönüşebilmeli. */
    @Test
    fun `geri yuklenen liste tarif istegine donusebilir`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState)
        viewModel.submit(name = "Yumurta", quantity = "3", unit = "adet")
        advanceUntilIdle()

        val restored = createViewModel(savedState.afterProcessDeath())
        advanceUntilIdle()
        restored.onAction(IngredientsAction.ContinueToRecipes)
        advanceUntilIdle()

        val pending = session.pendingInput.value
        assertNotNull(pending)
        assertEquals(listOf("Yumurta"), pending!!.ingredients.map { it.name })
    }

    /**
     * Hata mesajı anlık geri bildirimdir. Dönüşte yeniden görünmesi,
     * kullanıcının o an yapmadığı bir hatayı ona göstermek olurdu.
     */
    @Test
    fun `sürec olumu gecmis girdi hatasini tasimaz`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState)
        viewModel.submit(name = "")
        advanceUntilIdle()
        assertEquals(IngredientInputError.NAME_REQUIRED, viewModel.state.value.inputError)

        val restored = createViewModel(savedState.afterProcessDeath())
        advanceUntilIdle()

        assertNull(restored.state.value.inputError)
    }
}
