package com.fridgewizard.app.presentation.recipes

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.app.data.preferences.DataStoreUserPreferencesRepository
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.app.data.repository.FakeRecipeRepository
import com.fridgewizard.app.data.session.InMemoryRecipeSessionRepository
import com.fridgewizard.app.core.model.AccountSession
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.PendingRecipeInput
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipePersonalization
import com.fridgewizard.app.domain.repository.AccountRepository
import com.fridgewizard.app.domain.repository.RecipeRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.domain.usecase.GenerateRecipeUseCase
import com.fridgewizard.app.testing.FakeAccountRepository
import com.fridgewizard.app.testing.FakeRecipeHistoryRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
import com.fridgewizard.app.testing.FakeShoppingListRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.InMemoryPreferencesDataStore
import com.fridgewizard.app.testing.afterProcessDeath
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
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
    private val accountRepository = FakeAccountRepository()

    private fun createViewModel(
        deviceLanguage: RecipeLanguage = RecipeLanguage.TURKISH,
        savedState: SavedStateHandle = SavedStateHandle(),
        userPreferences: UserPreferencesRepository = this.userPreferences,
        accountRepository: AccountRepository = this.accountRepository,
        signInAvailable: Boolean = true,
        recipeRepository: RecipeRepository = this.repository,
    ) = RecipesViewModel(
        generateRecipe = GenerateRecipeUseCase(recipeRepository),
        session = session,
        savedRecipeRepository = savedRecipes,
        shoppingListRepository = shoppingList,
        userPreferences = userPreferences,
        historyRepository = history,
        accountRepository = accountRepository,
        signInAvailability = { signInAvailable },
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
        assertEquals(listOf("fındık"), viewModel.state.value.userAllergens)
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

        viewModel.onAction(RecipesAction.SaveRecipe())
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

        viewModel.onAction(RecipesAction.SaveRecipe())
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

        viewModel.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()
        viewModel.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()

        assertEquals(1, savedRecipes.recipes.size)
    }

    @Test
    fun `save without a recipe is ignored`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe())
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
        viewModel.onAction(RecipesAction.SaveRecipe())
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

    // ── Aşamalı bekleme, uzama notu ve iptal (issue #201) ─────────────────────

    /** Yanıtı çok geç gelen (askıdaki) repository ile ViewModel kurar. */
    private fun createSlowViewModel(): RecipesViewModel {
        val slow = FakeRecipeRepository(simulatedDelayMillis = 120_000L)
        return RecipesViewModel(
            generateRecipe = GenerateRecipeUseCase(slow),
            session = session,
            savedRecipeRepository = savedRecipes,
            shoppingListRepository = shoppingList,
            userPreferences = userPreferences,
            historyRepository = history,
            accountRepository = accountRepository,
            signInAvailability = { false },
            dispatchers = TestDispatcherProvider(testDispatcher),
            languageProvider = { RecipeLanguage.TURKISH },
            idGenerator = SequentialIdGenerator(),
            clock = { 42_000L },
            savedState = SavedStateHandle(),
        )
    }

    @Test
    fun `uzama notu 19_9 snde yok 20 snde var`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createSlowViewModel()

        testScheduler.advanceTimeBy(19_900L)
        testScheduler.runCurrent()
        assertTrue(viewModel.state.value.isLoading)
        assertFalse(viewModel.state.value.isTakingLong)

        testScheduler.advanceTimeBy(100L)
        testScheduler.runCurrent()
        assertTrue(viewModel.state.value.isTakingLong)
    }

    @Test
    fun `yanit gelince uzama notu kapanir`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel() // 100 ms'de yanıt verir
        advanceUntilIdle()

        val state = viewModel.state.value
        assertNotNull(state.recipe)
        assertFalse(state.isTakingLong)
    }

    @Test
    fun `iptalde is iptal olur durum temiz kalir Cancelled gelir gecmise yazilmaz`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createSlowViewModel()
        testScheduler.advanceTimeBy(20_500L)
        testScheduler.runCurrent()
        assertTrue(viewModel.state.value.isTakingLong)

        viewModel.onAction(RecipesAction.CancelGeneration)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertNull(state.recipe)
        assertNull(state.error)
        assertFalse(state.isTakingLong)
        assertEquals(RecipesEffect.Cancelled, viewModel.effects.first())
        assertEquals(0, history.recordCallCount)
        assertTrue(history.entries.isEmpty())
    }

    @Test
    fun `iptal edilen istegin yaniti sonradan durumu bozmaz`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createSlowViewModel()
        testScheduler.advanceTimeBy(1_000L)
        testScheduler.runCurrent()

        viewModel.onAction(RecipesAction.CancelGeneration)
        // Sanal olarak yanıt süresinin çok ötesine geç: iş gerçekten iptal olduysa
        // hiçbir şey değişmez.
        testScheduler.advanceTimeBy(300_000L)
        testScheduler.runCurrent()

        val state = viewModel.state.value
        assertNull(state.recipe)
        assertNull(state.error)
        assertEquals(0, history.recordCallCount)
    }

    @Test
    fun `istek gonderilince girdiden turemis asamalar gercek girdiyi yansitir`() = runTest(testDispatcher) {
        userPreferences.setAllergens(listOf("fındık", "süt"))
        userPreferences.setPreferredCuisine("italian")
        seedSession(
            ingredients = listOf(
                Ingredient(id = "a", name = "yumurta", quantity = 3.0, unit = MeasurementUnit.PIECE),
                Ingredient(id = "b", name = "un", quantity = 1.0, unit = MeasurementUnit.PIECE),
            ),
        )
        val viewModel = createSlowViewModel()
        testScheduler.advanceTimeBy(1_000L)
        testScheduler.runCurrent()

        val state = viewModel.state.value
        assertEquals(LoadingPhase.RequestSent, state.loadingPhase)
        assertEquals(2, state.loadingInput.ingredientCount)
        assertEquals(listOf("fındık", "süt"), state.loadingInput.allergens)
        assertEquals("italian", state.loadingInput.cuisine)
    }

    // ── buildLoadingStages: dürüstlük kuralı ───────────────────────────────

    private fun statusOf(stages: List<LoadingStage>, kind: Class<*>) =
        stages.single { kind.isInstance(it.kind) }.status

    @Test
    fun `girdi yoksa ilgili satirlar hic uretilmez`() {
        val stages = buildLoadingStages(
            LoadingInputSummary(ingredientCount = 0, allergens = emptyList(), cuisine = null),
            LoadingPhase.RequestSent,
        )

        assertEquals(
            listOf(LoadingStageKind.WritingRecipe, LoadingStageKind.FinalCheck),
            stages.map { it.kind },
        )
    }

    @Test
    fun `girdi varsa satirlar girdiden beslenir`() {
        val stages = buildLoadingStages(
            LoadingInputSummary(ingredientCount = 7, allergens = listOf("fındık"), cuisine = "italian"),
            LoadingPhase.RequestSent,
        )

        assertEquals(
            listOf(
                LoadingStageKind.IngredientsRead(7),
                LoadingStageKind.AllergenFilter(listOf("fındık")),
                LoadingStageKind.Cuisine("italian"),
                LoadingStageKind.WritingRecipe,
                LoadingStageKind.FinalCheck,
            ),
            stages.map { it.kind },
        )
    }

    @Test
    fun `son kontrol yanit gelmeden hicbir fazda Done olmaz`() {
        val input = LoadingInputSummary(3, listOf("süt"), "greek")
        LoadingPhase.entries.forEach { phase ->
            val stages = buildLoadingStages(input, phase)
            assertEquals(LoadingStageStatus.Pending, statusOf(stages, LoadingStageKind.FinalCheck::class.java))
        }
    }

    @Test
    fun `istek gonderilmeden hicbir asama Done degil ve yazma asamasi aktif degil`() {
        val stages = buildLoadingStages(
            LoadingInputSummary(3, listOf("süt"), "greek"),
            LoadingPhase.Preparing,
        )

        assertTrue(stages.none { it.status == LoadingStageStatus.Done })
        assertEquals(
            LoadingStageStatus.Pending,
            statusOf(stages, LoadingStageKind.WritingRecipe::class.java),
        )
    }

    @Test
    fun `istek gonderilince girdi satirlari Done yazma aktif son kontrol bekleyen`() {
        val stages = buildLoadingStages(
            LoadingInputSummary(3, listOf("süt"), "greek"),
            LoadingPhase.RequestSent,
        )

        assertEquals(
            listOf(
                LoadingStageStatus.Done,
                LoadingStageStatus.Done,
                LoadingStageStatus.Done,
                LoadingStageStatus.Active,
                LoadingStageStatus.Pending,
            ),
            stages.map { it.status },
        )
    }

    // ── İlk kayıt sonrası Google ile giriş teklifi (issue #201) ─────────────

    @Test
    fun `ilk basarili kayitta giris teklifi gosterilir ve bayrak kalici isaretlenir`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel(signInAvailable = true)
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isSaved)
        assertTrue(viewModel.state.value.showSignInOffer)
        assertTrue(userPreferences.signInOfferShown.first())
    }

    @Test
    fun `teklif bayragi zaten true ise kayitta tekrar gosterilmez`() = runTest(testDispatcher) {
        userPreferences.markSignInOfferShown()
        seedSession()
        val viewModel = createViewModel(signInAvailable = true)
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isSaved)
        assertFalse(viewModel.state.value.showSignInOffer)
    }

    @Test
    fun `giris kullanilamiyorsa teklif gosterilmez ve bayrak isaretlenmez`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel(signInAvailable = false)
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isSaved)
        assertFalse(viewModel.state.value.showSignInOffer)
        assertFalse(userPreferences.signInOfferShown.first())
    }

    @Test
    fun `kullanici zaten giris yapmissa teklif gosterilmez ve bayrak isaretlenmez`() = runTest(testDispatcher) {
        seedSession()
        val signedInAccount = FakeAccountRepository(initialSession = AccountSession("ornek@gmail.com"))
        val viewModel = createViewModel(accountRepository = signedInAccount, signInAvailable = true)
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isSaved)
        assertFalse(viewModel.state.value.showSignInOffer)
        assertFalse(userPreferences.signInOfferShown.first())
    }

    @Test
    fun `kayit basarisizsa giris teklifi gosterilmez ve bayrak isaretlenmez`() = runTest(testDispatcher) {
        seedSession()
        savedRecipes.failOnWrite = true
        val viewModel = createViewModel(signInAvailable = true)
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isSaved)
        assertFalse(viewModel.state.value.showSignInOffer)
        assertFalse(userPreferences.signInOfferShown.first())
        assertEquals(RecipesEffect.SaveFailed, viewModel.effects.first())
    }

    @Test
    fun `teklif kabul edilince kapanir ve OpenAccount effect gonderir`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel(signInAvailable = true)
        val effects = mutableListOf<RecipesEffect>()
        val collector = launch { viewModel.effects.toList(effects) }
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()
        assertTrue(viewModel.state.value.showSignInOffer)

        viewModel.onAction(RecipesAction.SignInOfferAccepted)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.showSignInOffer)
        assertEquals(listOf(RecipesEffect.RecipeSaved, RecipesEffect.OpenAccount), effects)
        collector.cancel()
    }

    @Test
    fun `teklif reddedilince kapanir ve sonraki kayitta tekrar gosterilmez`() = runTest(testDispatcher) {
        seedSession()
        val firstViewModel = createViewModel(signInAvailable = true)
        advanceUntilIdle()

        firstViewModel.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()
        assertTrue(firstViewModel.state.value.showSignInOffer)

        firstViewModel.onAction(RecipesAction.SignInOfferDismissed)
        advanceUntilIdle()
        assertFalse(firstViewModel.state.value.showSignInOffer)

        // Yeni bir tarif üretilip kaydedilse bile bayrak kalıcıdır.
        val secondViewModel = createViewModel(signInAvailable = true)
        advanceUntilIdle()
        secondViewModel.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()

        assertTrue(secondViewModel.state.value.isSaved)
        assertFalse(secondViewModel.state.value.showSignInOffer)
    }

    @Test
    fun `datastore hatasinda teklif gosterilmez ama kayit akisi bozulmaz`() = runTest(testDispatcher) {
        seedSession()
        val writeFailPrefs = FakeUserPreferencesRepository()
        val viewModel1 = createViewModel(userPreferences = writeFailPrefs, signInAvailable = true)
        advanceUntilIdle()

        writeFailPrefs.failOnWrite = true
        viewModel1.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()

        assertTrue(viewModel1.state.value.isSaved)
        assertFalse(viewModel1.state.value.showSignInOffer)
        assertEquals(RecipesEffect.RecipeSaved, viewModel1.effects.first())

        val readFailPrefs = object : UserPreferencesRepository by FakeUserPreferencesRepository() {
            override val signInOfferShown: Flow<Boolean> = flow { throw IOException("simulated read failure") }
        }
        val viewModel2 = createViewModel(userPreferences = readFailPrefs, signInAvailable = true)
        advanceUntilIdle()

        viewModel2.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()

        assertTrue(viewModel2.state.value.isSaved)
        assertFalse(viewModel2.state.value.showSignInOffer)
        assertEquals(RecipesEffect.RecipeSaved, viewModel2.effects.first())
    }

    @Test
    fun `teklif kontrolunde CancellationException yutulmaz`() = runTest(testDispatcher) {
        seedSession()
        val cancellingPrefs = object : UserPreferencesRepository by FakeUserPreferencesRepository() {
            override suspend fun markSignInOfferShown() {
                throw CancellationException("cancelled during persistence")
            }
        }
        val viewModel = createViewModel(userPreferences = cancellingPrefs, signInAvailable = true)
        val effects = mutableListOf<RecipesEffect>()
        val collector = launch { viewModel.effects.toList(effects) }
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()

        assertFalse(viewModel.state.value.showSignInOffer)
        assertTrue("CancellationException yutulup effect üretilmemeli", effects.isEmpty())
        collector.cancel()
    }

    @Test
    fun `giris teklifi durumu surec olumunde korunur`() = runTest(testDispatcher) {
        seedSession()
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState = savedState, signInAvailable = true)
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.SaveRecipe())
        advanceUntilIdle()
        assertTrue(viewModel.state.value.showSignInOffer)

        session.clear()
        val restoredHandle = savedState.afterProcessDeath()
        val restored = createViewModel(savedState = restoredHandle, signInAvailable = true)
        advanceUntilIdle()
        assertTrue(restored.state.value.showSignInOffer)

        restored.onAction(RecipesAction.SignInOfferDismissed)
        val restoredAfterDismiss = createViewModel(
            savedState = restoredHandle.afterProcessDeath(),
            signInAvailable = true,
        )
        advanceUntilIdle()
        assertFalse(restoredAfterDismiss.state.value.showSignInOffer)
    }

    // ── Tarif sahiplenme alt sayfası ve kişiselleştirme (issue #202) ────────

    @Test
    fun `OpenSaveSheet alt sayfayi acar DismissSaveSheet kapatir`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(RecipesAction.OpenSaveSheet)
        assertTrue(viewModel.state.value.showSaveSheet)

        viewModel.onAction(RecipesAction.DismissSaveSheet)
        assertFalse(viewModel.state.value.showSaveSheet)
    }

    @Test
    fun `kisisellestirmeyle kaydetme ad ve notu depoya iletir ve sayfayi kapatir`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onAction(RecipesAction.OpenSaveSheet)

        val personalization = RecipePersonalization(
            userTitle = "Annemin usulü menemen",
            userNote = "Tuzu az, biberi unutma",
        )
        viewModel.onAction(RecipesAction.SaveRecipe(personalization))
        advanceUntilIdle()

        val saved = savedRecipes.saved.single()
        assertFalse(viewModel.state.value.showSaveSheet)
        assertTrue(viewModel.state.value.isSaved)
        assertEquals("Annemin usulü menemen", saved.userTitle)
        assertEquals("Tuzu az, biberi unutma", saved.userNote)
        assertEquals("Annemin usulü menemen", saved.displayTitle)
        assertTrue(saved.isPersonalized)
    }

    @Test
    fun `adi degistirmeden kaydetme personalization null iletir`() = runTest(testDispatcher) {
        seedSession()
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onAction(RecipesAction.OpenSaveSheet)

        viewModel.onAction(RecipesAction.SaveRecipe(personalization = null))
        advanceUntilIdle()

        val saved = savedRecipes.saved.single()
        assertFalse(viewModel.state.value.showSaveSheet)
        assertTrue(viewModel.state.value.isSaved)
        assertNull(saved.userTitle)
        assertNull(saved.userNote)
        assertFalse(saved.isPersonalized)
    }

    // ── Kayıtsız tarif bilgi şeridi ve "Gerek yok" kalıcılığı (issue #203) ──

    @Test
    fun `yeni uretilen kaydedilmemis tarifte bilgi seridi gosterilir ve kaydedilince kaybolur`() =
        runTest(testDispatcher) {
            seedSession()
            val viewModel = createViewModel()
            advanceUntilIdle()

            assertTrue(viewModel.state.value.showUnsavedNotice)
            assertFalse(viewModel.state.value.isUnsavedNoticeDismissed)

            viewModel.onAction(RecipesAction.SaveRecipe())
            advanceUntilIdle()

            assertTrue(viewModel.state.value.isSaved)
            assertFalse(viewModel.state.value.showUnsavedNotice)
        }

    @Test
    fun `gerek yok secimi o tarif icin kalicidir ve yeniden olusturulan ornekte korunur`() =
        runTest(testDispatcher) {
            val sharedDataStore = InMemoryPreferencesDataStore()
            val fixedIdRepo = FakeRecipeRepository(
                simulatedDelayMillis = 10L,
                idGenerator = object : IdGenerator {
                    override fun newId(): String = "sabit-1"
                },
            )
            seedSession()

            val firstViewModel = createViewModel(
                userPreferences = DataStoreUserPreferencesRepository(sharedDataStore),
                recipeRepository = fixedIdRepo,
            )
            advanceUntilIdle()
            assertTrue(firstViewModel.state.value.showUnsavedNotice)

            firstViewModel.onAction(RecipesAction.DismissUnsavedNotice)
            advanceUntilIdle()
            assertFalse(firstViewModel.state.value.showUnsavedNotice)

            // Uygulama yeniden açılsa bile (yeni DataStore depo + yeni ViewModel örneği)
            // aynı tarif kimliğinde şerit bir daha gösterilmez.
            val recreatedSameIdViewModel = createViewModel(
                savedState = SavedStateHandle(),
                userPreferences = DataStoreUserPreferencesRepository(sharedDataStore),
                recipeRepository = fixedIdRepo,
            )
            advanceUntilIdle()
            assertTrue(recreatedSameIdViewModel.state.value.isUnsavedNoticeDismissed)
            assertFalse(recreatedSameIdViewModel.state.value.showUnsavedNotice)

            // Farklı kimlikli yeni bir tarifte şerit yeniden görünür.
            val differentRecipeRepo = FakeRecipeRepository(
                simulatedDelayMillis = 10L,
                idGenerator = object : IdGenerator {
                    override fun newId(): String = "yeni-2"
                },
            )
            val differentRecipeViewModel = createViewModel(
                savedState = SavedStateHandle(),
                userPreferences = DataStoreUserPreferencesRepository(sharedDataStore),
                recipeRepository = differentRecipeRepo,
            )
            advanceUntilIdle()
            assertFalse(differentRecipeViewModel.state.value.isUnsavedNoticeDismissed)
            assertTrue(differentRecipeViewModel.state.value.showUnsavedNotice)
        }

    @Test
    fun `gerek yok kaliciligi surec olumu restorasyonunda da korunur`() = runTest(testDispatcher) {
        seedSession()
        val savedState = SavedStateHandle()
        val firstViewModel = createViewModel(savedState = savedState)
        advanceUntilIdle()

        firstViewModel.onAction(RecipesAction.DismissUnsavedNotice)
        advanceUntilIdle()

        session.clear()
        val restoredViewModel = createViewModel(savedState = savedState.afterProcessDeath())
        advanceUntilIdle()

        assertTrue(restoredViewModel.state.value.isUnsavedNoticeDismissed)
        assertFalse(restoredViewModel.state.value.showUnsavedNotice)
    }

    @Test
    fun `kayitsiz serit tercihi okuma veya yazma hatasinda tarif akisini bozmaz`() =
        runTest(testDispatcher) {
            seedSession()
            val writeFailPrefs = FakeUserPreferencesRepository().apply { failOnWrite = true }
            val viewModel1 = createViewModel(userPreferences = writeFailPrefs)
            advanceUntilIdle()

            viewModel1.onAction(RecipesAction.DismissUnsavedNotice)
            advanceUntilIdle()
            assertFalse(viewModel1.state.value.showUnsavedNotice)
            assertNotNull(viewModel1.state.value.recipe)

            val readFailPrefs = object : UserPreferencesRepository by FakeUserPreferencesRepository() {
                override val dismissedUnsavedRecipeIds: Flow<Set<String>> = flow {
                    throw IOException("simulated read failure")
                }
            }
            val viewModel2 = createViewModel(userPreferences = readFailPrefs)
            advanceUntilIdle()
            assertNotNull(viewModel2.state.value.recipe)
            assertNull(viewModel2.state.value.error)
            assertTrue(viewModel2.state.value.showUnsavedNotice)
        }

    // ── Bildirilen tarifi gizleme (issue #235) ──────────────────────────────

    @Test
    fun `bildirilen tarifi gizleme gecmis kaydini siler kayitli tarife dokunmaz ve ReportedRecipeHidden yayar`() =
        runTest(testDispatcher) {
            seedSession()
            val viewModel = createViewModel()
            advanceUntilIdle()

            val recipe = viewModel.state.value.recipe
            assertNotNull(recipe)
            assertEquals(1, history.entries.size)

            // Aynı tarif ayrıca kalıcı kayıtlarda bulunsa bile gizleme yalnız geçmişi silmeli.
            savedRecipes.save(recipe!!)
            assertEquals(1, savedRecipes.recipes.size)

            viewModel.onAction(RecipesAction.HideReportedRecipe)
            advanceUntilIdle()

            assertTrue("bildirilen tarif geçmişten silinmeli", history.entries.isEmpty())
            assertEquals("kayıtlı tariflere dokunulmamalı", 1, savedRecipes.recipes.size)
            assertEquals(RecipesEffect.ReportedRecipeHidden, viewModel.effects.first())
        }

    @Test
    fun `bildirilen tarifi gizlemede gecmis silme hatasi HideReportedRecipeFailed yayar`() =
        runTest(testDispatcher) {
            seedSession()
            val viewModel = createViewModel()
            advanceUntilIdle()
            assertEquals(1, history.entries.size)

            history.failOnWrite = true
            viewModel.onAction(RecipesAction.HideReportedRecipe)
            advanceUntilIdle()

            assertEquals(1, history.entries.size)
            assertEquals(RecipesEffect.HideReportedRecipeFailed, viewModel.effects.first())
        }
}
