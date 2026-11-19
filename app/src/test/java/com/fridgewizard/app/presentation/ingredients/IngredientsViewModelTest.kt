package com.fridgewizard.app.presentation.ingredients

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.app.data.session.InMemoryRecipeSessionRepository
import com.fridgewizard.app.data.session.InMemoryRecognitionSessionRepository
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.core.model.IngredientSource
import com.fridgewizard.app.core.model.KitchenReadinessStep
import com.fridgewizard.shared.contract.RecipeRequestLimits
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.core.model.RecipeRequest
import com.fridgewizard.app.domain.model.RecipeQuota
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.domain.usecase.ObserveKitchenReadinessUseCase
import com.fridgewizard.app.testing.FakeFeatureFlagRepository
import com.fridgewizard.app.testing.FakeOnboardingRepository
import com.fridgewizard.app.testing.FakeRecipeHistoryRepository
import com.fridgewizard.app.testing.FakeRecipeQuotaRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
import com.fridgewizard.app.testing.FakeShoppingListRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.afterProcessDeath
import com.fridgewizard.app.testing.sampleRecipe
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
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

@OptIn(ExperimentalCoroutinesApi::class)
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
    private val onboardingRepository = FakeOnboardingRepository()
    private val recipeHistoryRepository = FakeRecipeHistoryRepository()
    private val savedRecipeRepository = FakeSavedRecipeRepository()
    private val shoppingListRepository = FakeShoppingListRepository()
    private val featureFlags = FakeFeatureFlagRepository()
    private val quotaRepository = FakeRecipeQuotaRepository()
    private var userPreferences: UserPreferencesRepository = FakeUserPreferencesRepository()

    private fun createViewModel(
        savedState: SavedStateHandle = SavedStateHandle(),
        preferences: UserPreferencesRepository = userPreferences,
        observeKitchenReadiness: ObserveKitchenReadinessUseCase = ObserveKitchenReadinessUseCase(
            onboardingRepository = onboardingRepository,
            pantryRepository = pantryRepository,
            userPreferencesRepository = preferences,
            recipeHistoryRepository = recipeHistoryRepository,
            savedRecipeRepository = savedRecipeRepository,
            shoppingListRepository = shoppingListRepository,
        ),
    ) = IngredientsViewModel(
        session = session,
        recognitionSession = recognitionSession,
        idGenerator = SequentialIdGenerator(),
        pantryRepository = pantryRepository,
        userPreferences = preferences,
        observeKitchenReadiness = observeKitchenReadiness,
        featureFlags = featureFlags,
        quotaRepository = quotaRepository,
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
        assertEquals(UserPreferencesRepository.DEFAULT_SERVINGS, state.servings)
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
        assertEquals(UserPreferencesRepository.DEFAULT_SERVINGS + 1, pending.servings)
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
        assertEquals(UserPreferencesRepository.DEFAULT_SERVINGS + 1, state.servings)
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

    // --- Akıllı varsayılanlar ve kiler önerileri (issue #199) ---

    @Test
    fun `ilk acilista porsiyon ve sure tercihten okunur`() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesRepository(
            initialDefaultServings = 4,
            initialDefaultMaxTimeMinutes = 45,
        )
        val viewModel = createViewModel(preferences = prefs)
        advanceUntilIdle()

        assertEquals(4, viewModel.state.value.servings)
        assertEquals("45", viewModel.state.value.maxTimeText)
    }

    @Test
    fun `sinirsiz sure tercihi null geldiginde sure alani bos kalir`() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesRepository(
            initialDefaultServings = 6,
            initialDefaultMaxTimeMinutes = null,
        )
        val viewModel = createViewModel(preferences = prefs)
        advanceUntilIdle()

        assertEquals(6, viewModel.state.value.servings)
        assertEquals("", viewModel.state.value.maxTimeText)
    }

    @Test
    fun `tercih okuma hatasinda mevcut varsayilanlarla devam edilir`() = runTest(testDispatcher) {
        val failingPrefs = object : UserPreferencesRepository by FakeUserPreferencesRepository() {
            override val defaultServings: Flow<Int> = flow { throw IOException("disk hatasi") }
            override val defaultMaxTimeMinutes: Flow<Int?> = flow { throw IOException("disk hatasi") }
        }
        val viewModel = createViewModel(preferences = failingPrefs)
        advanceUntilIdle()

        assertEquals(UserPreferencesRepository.DEFAULT_SERVINGS, viewModel.state.value.servings)
        assertEquals("", viewModel.state.value.maxTimeText)
    }

    @Test
    fun `SavedStateHandle degeri tercihe ustun gelir ve tercih okunmaz`() = runTest(testDispatcher) {
        val initialPrefs = FakeUserPreferencesRepository(
            initialDefaultServings = 4,
            initialDefaultMaxTimeMinutes = 45,
        )
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState = savedState, preferences = initialPrefs)
        advanceUntilIdle()

        viewModel.onAction(IngredientsAction.IncreaseServings)
        viewModel.onAction(IngredientsAction.UpdateMaxTime("20"))
        advanceUntilIdle()

        var preferenceFlowCollected = false
        val trackingPrefs = object : UserPreferencesRepository by FakeUserPreferencesRepository(
            initialDefaultServings = 1,
            initialDefaultMaxTimeMinutes = 15,
        ) {
            override val defaultServings: Flow<Int> = flow {
                preferenceFlowCollected = true
                emit(1)
            }
            override val defaultMaxTimeMinutes: Flow<Int?> = flow {
                preferenceFlowCollected = true
                emit(15)
            }
        }

        val restored = createViewModel(
            savedState = savedState.afterProcessDeath(),
            preferences = trackingPrefs,
        )
        advanceUntilIdle()

        assertFalse("süreç ölümünden dönüşte tercih akışı okunmamalı", preferenceFlowCollected)
        assertEquals(5, restored.state.value.servings)
        assertEquals("20", restored.state.value.maxTimeText)
    }

    /**
     * Kullanıcı süre sınırını bilerek boşalttığında ("") süreç ölümünden sonra
     * tekrar tercihteki 30'a dönmemelidir.
     */
    @Test
    fun `kullanicinin bosalttigi sure siniri surec olumunden sonra korunur`() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesRepository(
            initialDefaultServings = 2,
            initialDefaultMaxTimeMinutes = 30,
        )
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState = savedState, preferences = prefs)
        advanceUntilIdle()
        assertEquals("30", viewModel.state.value.maxTimeText)

        viewModel.onAction(IngredientsAction.UpdateMaxTime(""))
        advanceUntilIdle()

        val restored = createViewModel(
            savedState = savedState.afterProcessDeath(),
            preferences = prefs,
        )
        advanceUntilIdle()

        assertEquals("", restored.state.value.maxTimeText)
    }

    // --- Tercihlerin canlı izlenmesi (issue #199) ---

    @Test
    fun `tercih akisi degisince duzenlenmemis porsiyon canli guncellenir`() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesRepository(initialDefaultServings = 2)
        val viewModel = createViewModel(preferences = prefs)
        advanceUntilIdle()
        assertEquals(2, viewModel.state.value.servings)

        prefs.setDefaultServings(6)
        advanceUntilIdle()

        assertEquals(
            "Ayarlar'daki porsiyon değişikliği forma yansımalı",
            6,
            viewModel.state.value.servings,
        )
    }

    @Test
    fun `kullanicinin duzenledigi porsiyon tercih degisiminden sonra korunur`() =
        runTest(testDispatcher) {
            val prefs = FakeUserPreferencesRepository(initialDefaultServings = 2)
            val viewModel = createViewModel(preferences = prefs)
            advanceUntilIdle()

            viewModel.onAction(IngredientsAction.IncreaseServings)
            advanceUntilIdle()
            assertEquals(3, viewModel.state.value.servings)

            prefs.setDefaultServings(8)
            advanceUntilIdle()

            assertEquals(
                "Elle düzenlenen porsiyon tercih değişimiyle ezilmemeli",
                3,
                viewModel.state.value.servings,
            )
        }

    @Test
    fun `tercih akisi degisince duzenlenmemis sure canli guncellenir`() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesRepository(initialDefaultMaxTimeMinutes = 30)
        val viewModel = createViewModel(preferences = prefs)
        advanceUntilIdle()
        assertEquals("30", viewModel.state.value.maxTimeText)

        prefs.setDefaultMaxTimeMinutes(45)
        advanceUntilIdle()

        assertEquals(
            "Ayarlar'daki süre değişikliği forma yansımalı",
            "45",
            viewModel.state.value.maxTimeText,
        )
    }

    @Test
    fun `kullanicinin duzenledigi sure tercih degisiminden sonra korunur`() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesRepository(initialDefaultMaxTimeMinutes = 30)
        val viewModel = createViewModel(preferences = prefs)
        advanceUntilIdle()
        assertEquals("30", viewModel.state.value.maxTimeText)

        viewModel.onAction(IngredientsAction.UpdateMaxTime("90"))
        advanceUntilIdle()

        prefs.setDefaultMaxTimeMinutes(15)
        advanceUntilIdle()

        assertEquals(
            "Elle düzenlenen süre tercih değişimiyle ezilmemeli",
            "90",
            viewModel.state.value.maxTimeText,
        )
    }

    @Test
    fun `kiler doluyken oneriler state te yer alir ve listedekiler dislanir`() = runTest(testDispatcher) {
        pantryRepository.pantryItems.value = listOf(
            PantryItem(id = "p1", name = "Tuz", addedAtEpochMillis = 0),
            PantryItem(id = "p2", name = "Yağ", addedAtEpochMillis = 0),
            PantryItem(id = "p3", name = "un", addedAtEpochMillis = 0),
            PantryItem(id = "p4", name = "UN", addedAtEpochMillis = 0),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(listOf("Tuz", "Yağ", "un"), viewModel.state.value.pantrySuggestions)

        viewModel.submit(name = " tuz ")
        assertEquals(listOf("Yağ", "un"), viewModel.state.value.pantrySuggestions)
    }

    @Test
    fun `AddFromPantry malzemeyi listeye ekler ve oneri listeden duser`() = runTest(testDispatcher) {
        pantryRepository.pantryItems.value = listOf(
            PantryItem(id = "p1", name = "Tuz", addedAtEpochMillis = 0),
            PantryItem(id = "p2", name = "Yağ", addedAtEpochMillis = 0),
        )
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState = savedState)
        advanceUntilIdle()

        viewModel.onAction(IngredientsAction.AddFromPantry("Tuz"))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("Tuz"), state.ingredients.map { it.name })
        assertEquals(IngredientSource.USER, state.ingredients.single().source)
        assertTrue(state.ingredients.single().userVerified)
        assertEquals(listOf("Yağ"), state.pantrySuggestions)
        assertTrue(
            "Kiler adları SavedStateHandle'a yazılmamalı",
            savedState.keys().none { it.contains("pantry", ignoreCase = true) },
        )
    }

    // --- Mutfağın hazırlığı kartı (issue #200) ---

    @Test
    fun `hazirlik verisi yuklenmeden kart gorunmez`() {
        val viewModel = createViewModel()

        assertNull(viewModel.state.value.kitchenReadiness)
        assertFalse(viewModel.state.value.isKitchenReadinessCardVisible)
    }

    @Test
    fun `3 adim tamamlandiginda kart gorunur ve yuzde 37 olur`() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesRepository()
        onboardingRepository.setValue(true)
        pantryRepository.pantryItems.value = listOf(
            PantryItem(id = "p1", name = "Tuz", addedAtEpochMillis = 0L),
        )
        prefs.setDefaultServings(2)

        val viewModel = createViewModel(preferences = prefs)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isKitchenReadinessCardVisible)
        assertEquals(3, state.kitchenReadiness?.completedCount)
        assertEquals(37, state.kitchenReadiness?.percent)
        assertEquals(KitchenReadinessStep.FIRST_RECIPE, state.kitchenReadiness?.nextStep)
    }

    @Test
    fun `kiler doluyken ilk tarif adimi malzeme listesi bos olsa da tarife gecer`() =
        runTest(testDispatcher) {
            pantryRepository.pantryItems.value = listOf(
                PantryItem(id = "p1", name = "Tuz", addedAtEpochMillis = 0L),
            )
            val prefs = FakeUserPreferencesRepository(
                initialKitchenReadinessLatchedSteps = setOf(
                    KitchenReadinessStep.ONBOARDING.name,
                    KitchenReadinessStep.PANTRY.name,
                    KitchenReadinessStep.SERVINGS.name,
                ),
                initialDefaultServings = 2,
            )
            val viewModel = createViewModel(preferences = prefs)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(KitchenReadinessStep.FIRST_RECIPE, state.kitchenReadiness?.nextStep)
            assertTrue("malzeme listesi boş olmalı", state.ingredients.isEmpty())
            assertTrue("kiler doluyken devam edilebilmeli", state.canContinue)

            val effects = mutableListOf<IngredientsEffect>()
            val job = launch { viewModel.effects.toList(effects) }
            viewModel.onAction(IngredientsAction.KitchenReadinessPrimaryClick)
            advanceUntilIdle()

            assertEquals(listOf<IngredientsEffect>(IngredientsEffect.NavigateToRecipes), effects)
            assertNotNull("kilerden kurulan istek oturuma yazılmalı", session.pendingInput.value)
            assertEquals(listOf("Tuz"), session.pendingInput.value!!.ingredients.map { it.name })
            job.cancel()
        }

    @Test
    fun `kart kapatilmissa gorunmez`() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesRepository(
            initialKitchenReadinessLatchedSteps = setOf(
                KitchenReadinessStep.ONBOARDING.name,
                KitchenReadinessStep.PANTRY.name,
                KitchenReadinessStep.SERVINGS.name,
            ),
            initialKitchenReadinessCardDismissed = true,
        )

        val viewModel = createViewModel(preferences = prefs)
        advanceUntilIdle()

        assertNotNull(viewModel.state.value.kitchenReadiness)
        assertFalse(viewModel.state.value.isKitchenReadinessCardVisible)
    }

    @Test
    fun `tum adimlar 8de 8 tamamlaninca kart kalici gizlenir`() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesRepository(
            initialKitchenReadinessLatchedSteps = setOf(KitchenReadinessStep.COOKING_MODE.name),
            initialAllergens = listOf("fındık"),
        )
        onboardingRepository.setValue(true)
        pantryRepository.pantryItems.value = listOf(
            PantryItem(id = "p1", name = "Tuz", addedAtEpochMillis = 0L),
        )
        prefs.setDefaultServings(2)
        recipeHistoryRepository.record(sampleRecipe(id = "rcp-h"))
        savedRecipeRepository.save(sampleRecipe(id = "rcp-s"))
        shoppingListRepository.addItemsMerging(
            listOf(
                com.fridgewizard.app.core.model.ShoppingListItem(
                    id = "s1",
                    name = "Domates",
                    quantity = 2.0,
                    unit = MeasurementUnit.PIECE,
                    addedAtEpochMillis = 0L,
                ),
            ),
        )

        val viewModel = createViewModel(preferences = prefs)
        advanceUntilIdle()

        val readiness = viewModel.state.value.kitchenReadiness
        assertEquals(8, readiness?.completedCount)
        assertEquals(100, readiness?.percent)
        assertTrue(readiness?.isComplete == true)
        assertFalse(viewModel.state.value.isKitchenReadinessCardVisible)
    }

    @Test
    fun `dismiss eylemi tercihi kalici yazar ve snackbar effect uretir`() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesRepository(
            initialKitchenReadinessLatchedSteps = setOf(
                KitchenReadinessStep.ONBOARDING.name,
                KitchenReadinessStep.PANTRY.name,
                KitchenReadinessStep.SERVINGS.name,
            ),
        )
        val viewModel = createViewModel(preferences = prefs)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isKitchenReadinessCardVisible)

        val effects = mutableListOf<IngredientsEffect>()
        val job = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(IngredientsAction.DismissKitchenReadinessCard)
        advanceUntilIdle()

        assertTrue(prefs.isKitchenReadinessCardDismissed.first())
        assertFalse(viewModel.state.value.isKitchenReadinessCardVisible)
        assertEquals(
            listOf<IngredientsEffect>(IngredientsEffect.ShowKitchenReadinessDismissed),
            effects,
        )
        job.cancel()
    }

    @Test
    fun `her nextStep icin dogru navigasyon effecti yayinlanir`() = runTest(testDispatcher) {
        suspend fun emitFor(
            completed: Set<KitchenReadinessStep>,
            withIngredient: Boolean = false,
        ): IngredientsEffect {
            val prefs = FakeUserPreferencesRepository(
                initialKitchenReadinessLatchedSteps = completed.map { it.name }.toSet(),
            )
            val viewModel = createViewModel(preferences = prefs)
            advanceUntilIdle()
            if (withIngredient) {
                viewModel.submit(name = "Domates")
                advanceUntilIdle()
            }
            val effects = mutableListOf<IngredientsEffect>()
            val job = launch { viewModel.effects.toList(effects) }
            viewModel.onAction(IngredientsAction.KitchenReadinessPrimaryClick)
            advanceUntilIdle()
            job.cancel()
            return effects.single()
        }

        assertEquals(IngredientsEffect.NavigateToSettings, emitFor(emptySet()))
        assertEquals(
            IngredientsEffect.NavigateToPantry,
            emitFor(setOf(KitchenReadinessStep.ONBOARDING)),
        )
        assertEquals(
            IngredientsEffect.NavigateToSettings,
            emitFor(setOf(KitchenReadinessStep.ONBOARDING, KitchenReadinessStep.PANTRY)),
        )
        assertEquals(
            IngredientsEffect.FocusIngredientInput,
            emitFor(
                completed = setOf(
                    KitchenReadinessStep.ONBOARDING,
                    KitchenReadinessStep.PANTRY,
                    KitchenReadinessStep.SERVINGS,
                ),
                withIngredient = false,
            ),
        )
        assertEquals(
            IngredientsEffect.NavigateToRecipes,
            emitFor(
                completed = setOf(
                    KitchenReadinessStep.ONBOARDING,
                    KitchenReadinessStep.PANTRY,
                    KitchenReadinessStep.SERVINGS,
                ),
                withIngredient = true,
            ),
        )
        assertNotNull(session.pendingInput.value)

        assertEquals(
            IngredientsEffect.NavigateToSavedRecipes,
            emitFor(
                setOf(
                    KitchenReadinessStep.ONBOARDING,
                    KitchenReadinessStep.PANTRY,
                    KitchenReadinessStep.SERVINGS,
                    KitchenReadinessStep.FIRST_RECIPE,
                ),
            ),
        )
        assertEquals(
            IngredientsEffect.NavigateToSettings,
            emitFor(
                setOf(
                    KitchenReadinessStep.ONBOARDING,
                    KitchenReadinessStep.PANTRY,
                    KitchenReadinessStep.SERVINGS,
                    KitchenReadinessStep.FIRST_RECIPE,
                    KitchenReadinessStep.FIRST_SAVE,
                ),
            ),
        )
        assertEquals(
            IngredientsEffect.NavigateToShoppingList,
            emitFor(
                setOf(
                    KitchenReadinessStep.ONBOARDING,
                    KitchenReadinessStep.PANTRY,
                    KitchenReadinessStep.SERVINGS,
                    KitchenReadinessStep.FIRST_RECIPE,
                    KitchenReadinessStep.FIRST_SAVE,
                    KitchenReadinessStep.DIET_PREFERENCES,
                ),
            ),
        )
        assertEquals(
            IngredientsEffect.NavigateToSavedRecipes,
            emitFor(
                setOf(
                    KitchenReadinessStep.ONBOARDING,
                    KitchenReadinessStep.PANTRY,
                    KitchenReadinessStep.SERVINGS,
                    KitchenReadinessStep.FIRST_RECIPE,
                    KitchenReadinessStep.FIRST_SAVE,
                    KitchenReadinessStep.DIET_PREFERENCES,
                    KitchenReadinessStep.SHOPPING_LIST,
                ),
            ),
        )
    }

    @Test
    fun `kullanim durumu akisi hata verince kart gizli kalir ve ekran calismaya devam eder`() =
        runTest(testDispatcher) {
            val failingSavedRepo = object : SavedRecipeRepository by FakeSavedRecipeRepository() {
                override fun observeSavedCount(): Flow<Int> = flow {
                    throw IOException("veritabani hatasi")
                }
            }
            val failingUseCase = ObserveKitchenReadinessUseCase(
                onboardingRepository = onboardingRepository,
                pantryRepository = pantryRepository,
                userPreferencesRepository = userPreferences,
                recipeHistoryRepository = recipeHistoryRepository,
                savedRecipeRepository = failingSavedRepo,
                shoppingListRepository = shoppingListRepository,
            )

            val viewModel = createViewModel(observeKitchenReadiness = failingUseCase)
            advanceUntilIdle()

            assertNull(viewModel.state.value.kitchenReadiness)
            assertFalse(viewModel.state.value.isKitchenReadinessCardVisible)

            // Hata sonrası kullanıcı normal akışına devam edebilmeli.
            viewModel.submit(name = "Domates")
            advanceUntilIdle()
            assertEquals(listOf("Domates"), viewModel.state.value.ingredients.map { it.name })
        }

    // --- Kota göstergesi (issue #204) ---

    private fun sampleQuota(used: Int = 29, limit: Int = 30) = RecipeQuota(
        used = used,
        limit = limit,
        resetsAtEpochMillis = 0L,
    )

    /**
     * Bayrak kapalıyken kota deposuna hiç abone olunmamalı: abone olmak
     * gereksiz veri erişimi demek ve gizli yüzeyin arkasında trafik doğurur.
     */
    @Test
    fun `kota bayragi kapaliyken kota gosterilmez ve akisa abone olunmaz`() =
        runTest(testDispatcher) {
            quotaRepository.setQuota(sampleQuota())

            val viewModel = createViewModel()
            advanceUntilIdle()

            assertNull(viewModel.state.value.quota)
            assertEquals(0, quotaRepository.subscriptionCount)
        }

    @Test
    fun `bayrak acikken kota akistan gelir ve guncellenir`() = runTest(testDispatcher) {
        val initial = sampleQuota()
        quotaRepository.setQuota(initial)
        featureFlags.setQuotaUpgradeEnabled(true)

        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(initial, viewModel.state.value.quota)

        val updated = initial.copy(used = 30)
        quotaRepository.setQuota(updated)
        advanceUntilIdle()
        assertEquals(updated, viewModel.state.value.quota)
    }

    @Test
    fun `bayrak acikken kapatilirsa kota gizlenir`() = runTest(testDispatcher) {
        quotaRepository.setQuota(sampleQuota())
        featureFlags.setQuotaUpgradeEnabled(true)

        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(sampleQuota(), viewModel.state.value.quota)

        featureFlags.setQuotaUpgradeEnabled(false)
        advanceUntilIdle()

        assertNull(viewModel.state.value.quota)
    }
}
