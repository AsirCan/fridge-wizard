package com.fridgewizard.app.presentation.saved

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.AccountSession
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeHistoryEntry
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeStep
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.testing.FakeAccountRepository
import com.fridgewizard.app.testing.FakeFeatureFlagRepository
import com.fridgewizard.app.testing.FakePantryRepository
import com.fridgewizard.app.testing.FakeRecipeHistoryRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
import com.fridgewizard.app.testing.FakeShoppingListRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.afterProcessDeath
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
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
    private val pantry = FakePantryRepository()
    private val shoppingList = FakeShoppingListRepository()
    private val featureFlags = FakeFeatureFlagRepository()
    private val userPreferences = FakeUserPreferencesRepository()

    private fun createViewModel(
        savedState: SavedStateHandle = SavedStateHandle(),
        account: FakeAccountRepository = FakeAccountRepository(),
        signInAvailable: Boolean = true,
    ) = SavedRecipesViewModel(
        savedRecipeRepository = repository,
        historyRepository = history,
        pantryRepository = pantry,
        shoppingListRepository = shoppingList,
        featureFlags = featureFlags,
        userPreferences = userPreferences,
        accountRepository = account,
        signInAvailability = { signInAvailable },
        dispatchers = TestDispatcherProvider(testDispatcher),
        savedState = savedState,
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
        assertEquals(0, viewModel.state.value.savedCount)
    }

    @Test
    fun `saved count reflects the repository`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1"))
        repository.save(sampleRecipe("rcp-2"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(2, viewModel.state.value.savedCount)
    }

    @Test
    fun `repository updates flow into the saved count`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(0, viewModel.state.value.savedCount)

        repository.save(sampleRecipe("rcp-1"))
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.savedCount)
    }

    @Test
    fun `delete removes the recipe`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1"))
        repository.save(sampleRecipe("rcp-2"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(SavedRecipesAction.Delete("rcp-1"))
        advanceUntilIdle()

        assertEquals(listOf("rcp-2"), repository.saved.map { it.recipe.id })
        assertEquals(1, viewModel.state.value.savedCount)
    }

    @Test
    fun `delete failure emits effect and keeps list intact`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        repository.failOnWrite = true
        viewModel.onAction(SavedRecipesAction.Delete("rcp-1"))
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.savedCount)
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

    /**
     * `pagedRecipes` soğuk bir akıştır: `cachedIn` toplayıcı olmadan
     * upstream'i başlatmaz, dolayısıyla filtre depoya hiç ulaşmaz. Gerçekte
     * bu toplayıcı ekrandır; testte `backgroundScope` üstlenir ve test
     * bitiminde otomatik iptal edilir.
     */
    private fun TestScope.collectPagedRecipes(viewModel: SavedRecipesViewModel) {
        backgroundScope.launch(testDispatcher) { viewModel.pagedRecipes.collect { } }
    }

    // ── Filtre yönlendirmesi ────────────────────────────────────────────
    //
    // Bu testler ViewModel'in **kendi** işini doğrular: arama metnini
    // debounce etmek, favori bayrağıyla birleştirmek ve depoya doğru filtreyi
    // devretmek. Filtrenin sonucu (katlama paritesi, LIKE kaçışı, sıralama)
    // SQL'de üretilir ve `SavedRecipePagingDaoTest` içinde gerçek Room
    // üzerinde koşar; `PagingData` eşlemesi `RoomSavedRecipeRepositoryTest`
    // içinde `asSnapshot` ile doğrulanır. Burada tekrar edilmez — VM
    // testinde `cachedIn`'li akışı snapshot'lamak, differ işini test
    // gövdesiyle aynı dispatcher'a kilitleyip testi asıyor.

    @Test
    fun `search query is forwarded to the repository`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        collectPagedRecipes(viewModel)
        advanceUntilIdle()

        viewModel.onAction(SavedRecipesAction.UpdateSearchQuery("sutlac"))
        advanceUntilIdle()

        assertEquals(
            FakeSavedRecipeRepository.PagingRequest(query = "sutlac", favoritesOnly = false),
            repository.lastPagingRequest,
        )
    }

    /**
     * Arama metni debounce edilir: her tuş vuruşunda yeni Pager kurulmaz.
     * "s", "su", "sut" ardışık yazıldığında depoya yalnız son metin gider.
     */
    @Test
    fun `rapid typing rebuilds the pager only once`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        collectPagedRecipes(viewModel)
        advanceUntilIdle()
        val requestsBefore = repository.pagingRequests.size

        viewModel.onAction(SavedRecipesAction.UpdateSearchQuery("s"))
        viewModel.onAction(SavedRecipesAction.UpdateSearchQuery("su"))
        viewModel.onAction(SavedRecipesAction.UpdateSearchQuery("sut"))
        // Metin alanı anında güncellenir; sorgu henüz kurulmaz.
        assertEquals("sut", viewModel.state.value.searchQuery)

        advanceUntilIdle()

        assertEquals(
            "debounce penceresi içinde tek Pager kurulmalıydı",
            1,
            repository.pagingRequests.size - requestsBefore,
        )
        assertEquals("sut", repository.lastPagingRequest?.query)
    }

    @Test
    fun `favorites only filter is forwarded to the repository`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        collectPagedRecipes(viewModel)
        advanceUntilIdle()

        viewModel.onAction(SavedRecipesAction.ToggleFavoritesOnly)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.favoritesOnly)
        assertEquals(true, repository.lastPagingRequest?.favoritesOnly)

        viewModel.onAction(SavedRecipesAction.ToggleFavoritesOnly)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.favoritesOnly)
        assertEquals(false, repository.lastPagingRequest?.favoritesOnly)
    }

    @Test
    fun `search and favorites filters are combined into one request`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1", title = "Sütlaç"))
        repository.save(sampleRecipe("rcp-2", title = "Süt Kokteyli"))
        repository.setFavorite("rcp-2", true)
        val viewModel = createViewModel()
        collectPagedRecipes(viewModel)
        advanceUntilIdle()

        viewModel.onAction(SavedRecipesAction.UpdateSearchQuery("süt"))
        viewModel.onAction(SavedRecipesAction.ToggleFavoritesOnly)
        advanceUntilIdle()

        val request = repository.lastPagingRequest
        assertEquals(
            FakeSavedRecipeRepository.PagingRequest(query = "süt", favoritesOnly = true),
            request,
        )
        // Bu filtre gerçekten tek kaydı seçiyor mu — fake aynı katlamayı kullanır.
        assertEquals(
            listOf("rcp-2"),
            repository.filtered("süt", favoritesOnly = true).map { it.recipe.id },
        )
    }

    /**
     * Favori durumu artık state'te tutulmadığı için action mevcut değeri
     * taşır; ViewModel onu tersine çevirip depoya yazar.
     */
    @Test
    fun `toggle favorite persists through the repository`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(SavedRecipesAction.ToggleFavorite("rcp-1", isFavorite = false))
        advanceUntilIdle()
        assertTrue(repository.saved.single().isFavorite)

        viewModel.onAction(SavedRecipesAction.ToggleFavorite("rcp-1", isFavorite = true))
        advanceUntilIdle()
        assertFalse(repository.saved.single().isFavorite)
    }

    @Test
    fun `toggle favorite failure emits effect`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        repository.failOnWrite = true
        viewModel.onAction(SavedRecipesAction.ToggleFavorite("rcp-1", isFavorite = false))
        advanceUntilIdle()

        assertFalse(repository.saved.single().isFavorite)
        assertEquals(SavedRecipesEffect.FavoriteFailed, viewModel.effects.first())
    }

    // --- Süreç ölümü (issue #16, ADR-0014) ---

    @Test
    fun `arama, favori filtresi ve acik bolum sürec olumunde korunur`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState)
        viewModel.onAction(SavedRecipesAction.UpdateSearchQuery("mercimek"))
        viewModel.onAction(SavedRecipesAction.ToggleFavoritesOnly)
        viewModel.onAction(SavedRecipesAction.SelectSection(SavedSection.HISTORY))
        advanceUntilIdle()

        val restored = createViewModel(savedState.afterProcessDeath())
        advanceUntilIdle()

        val state = restored.state.value
        assertEquals("mercimek", state.searchQuery)
        assertTrue(state.favoritesOnly)
        assertEquals(SavedSection.HISTORY, state.section)
    }

    /**
     * Metin alanının dolu görünmesi yetmez: filtre Pager'a da ulaşmalı. Aksi
     * halde kullanıcı "mercimek" yazan bir kutuyla filtrelenmemiş bir liste
     * görürdü — sessiz ve inandırıcı bir yanlış.
     */
    @Test
    fun `geri yuklenen filtre Pager'a da ulasir`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState)
        viewModel.onAction(SavedRecipesAction.UpdateSearchQuery("mercimek"))
        viewModel.onAction(SavedRecipesAction.ToggleFavoritesOnly)
        advanceUntilIdle()

        val restored = createViewModel(savedState.afterProcessDeath())
        collectPagedRecipes(restored)
        advanceUntilIdle()

        assertEquals(
            FakeSavedRecipeRepository.PagingRequest(query = "mercimek", favoritesOnly = true),
            repository.lastPagingRequest,
        )
    }

    // ── #104 yedekleme çerçevesi özellik bayrağı kapısı (issue #203) ────────

    @Test
    fun `yedekleme bayragi varsayilan kapali iken yedekleme yuzeyi acilmaz`() = runTest(testDispatcher) {
        repository.save(sampleRecipe("rcp-1"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isCloudBackupEnabled)
        assertFalse(viewModel.state.value.showBackupFramingSheet)
    }

    @Test
    fun `yedekleme bayragi acikken gercek sayilarla acilir, reddedince kalici kapanir`() =
        runTest(testDispatcher) {
            featureFlags.setCloudBackupEnabled(true)
            repository.save(sampleRecipe("rcp-1"))
            repository.save(sampleRecipe("rcp-2"))
            pantry.upsert(PantryItem(id = "pnt-1", name = "Süt", addedAtEpochMillis = 1L))
            shoppingList.addItemsMerging(
                listOf(
                    ShoppingListItem(
                        id = "shp-1",
                        name = "Un",
                        quantity = 1.0,
                        unit = MeasurementUnit.KILOGRAM,
                        addedAtEpochMillis = 1L,
                    ),
                ),
            )

            val viewModel = createViewModel()
            advanceUntilIdle()

            assertTrue(viewModel.state.value.isCloudBackupEnabled)
            assertTrue(viewModel.state.value.showBackupFramingSheet)
            assertEquals(
                CloudBackupSummary(savedRecipeCount = 2, pantryItemCount = 1, shoppingItemCount = 1),
                viewModel.state.value.backupSummary,
            )

            viewModel.onAction(SavedRecipesAction.DismissBackupFraming)
            advanceUntilIdle()

            assertFalse(viewModel.state.value.showBackupFramingSheet)
            assertTrue(userPreferences.isBackupPromptDismissed.first())

            // Yeni ViewModel örneğinde tekrar açılmaz.
            val recreated = createViewModel()
            advanceUntilIdle()
            assertFalse(recreated.state.value.showBackupFramingSheet)
        }

    @Test
    fun `yedekleme kabul edilince kapatilir ve OpenAccount effect gonderir`() = runTest(testDispatcher) {
        featureFlags.setCloudBackupEnabled(true)
        repository.save(sampleRecipe("rcp-1"))
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.showBackupFramingSheet)

        viewModel.onAction(SavedRecipesAction.AcceptBackupFraming)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.showBackupFramingSheet)
        assertEquals(SavedRecipesEffect.OpenAccount, viewModel.effects.first())
    }

    @Test
    fun `giris yokken ve giris kullanilabiliyorken yedekleme cercevesi acilir`() =
        runTest(testDispatcher) {
            featureFlags.setCloudBackupEnabled(true)
            repository.save(sampleRecipe("rcp-1"))
            val viewModel = createViewModel(
                account = FakeAccountRepository(initialSession = null),
                signInAvailable = true,
            )
            advanceUntilIdle()

            assertTrue(viewModel.state.value.showBackupFramingSheet)
        }

    @Test
    fun `giris yapilmissa yedekleme cercevesi acilmaz`() = runTest(testDispatcher) {
        featureFlags.setCloudBackupEnabled(true)
        repository.save(sampleRecipe("rcp-1"))
        val viewModel = createViewModel(
            account = FakeAccountRepository(initialSession = AccountSession("kullanici@example.com")),
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isCloudBackupEnabled)
        assertFalse(viewModel.state.value.showBackupFramingSheet)
    }

    @Test
    fun `giris bu surumde kullanilamiyorsa yedekleme cercevesi acilmaz`() =
        runTest(testDispatcher) {
            featureFlags.setCloudBackupEnabled(true)
            repository.save(sampleRecipe("rcp-1"))
            val viewModel = createViewModel(signInAvailable = false)
            advanceUntilIdle()

            assertTrue(viewModel.state.value.isCloudBackupEnabled)
            assertFalse(viewModel.state.value.showBackupFramingSheet)
        }

    @Test
    fun `gecmisteki kalici kayit kimlikleri kayitli tariflerden turetilir`() =
        runTest(testDispatcher) {
            history.seed(
                listOf(
                    RecipeHistoryEntry(sampleRecipe("rcp-kayitli"), generatedAtEpochMillis = 20L),
                    RecipeHistoryEntry(sampleRecipe("rcp-kayitsiz"), generatedAtEpochMillis = 10L),
                ),
            )
            repository.save(sampleRecipe("rcp-kayitli"))
            val viewModel = createViewModel()
            advanceUntilIdle()

            assertEquals(setOf("rcp-kayitli"), viewModel.savedRecipeIds.first())
        }
}
