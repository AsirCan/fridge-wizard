package com.fridgewizard.app.presentation.recognition

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.app.data.session.InMemoryRecipeSessionRepository
import com.fridgewizard.app.data.session.InMemoryRecognitionSessionRepository
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.core.model.IngredientSource
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.domain.repository.ImageEncoder
import com.fridgewizard.app.domain.repository.IngredientRecognitionRepository
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.usecase.ObserveKitchenReadinessUseCase
import com.fridgewizard.app.presentation.ingredients.IngredientsViewModel
import com.fridgewizard.app.testing.FakeFeatureFlagRepository
import com.fridgewizard.app.testing.FakeOnboardingRepository
import com.fridgewizard.app.testing.FakeRecipeHistoryRepository
import com.fridgewizard.app.testing.FakeRecipeQuotaRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
import com.fridgewizard.app.testing.FakeShoppingListRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tanıma ekranından malzeme ekranına **devir** (issue #28).
 *
 * İki uç ayrı ayrı zaten testli: [RecognitionViewModelTest] onayın oturum
 * köprüsüne yayın yaptığını, `IngredientsViewModelTest` elle yayınlanmış bir
 * listenin birleştirildiğini doğruluyor. Test edilmeyen şey **aradaki dikişti**:
 * iki ViewModel gerçek köprüyle bağlandığında kullanıcının işaretlediği —
 * ve yalnız onun işaretlediği — adayların, `userVerified` bilgisini
 * kaybetmeden karşı tarafa geçip geçmediği.
 *
 * `userVerified` taşınmazsa hiçbir test kırmızıya dönmezdi ama ürün ilkesi
 * sessizce çiğnenirdi: AI'ın önerdiği ile kullanıcının onayladığı aynı şey
 * değildir (ROADMAP ilke 2).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RecognitionHandoffTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private class FakeImageEncoder : ImageEncoder {
        override suspend fun encodeForUpload(uriString: String): AppResult<String> =
            AppResult.success("aGVsbG8=")
    }

    private class FakeRecognitionRepository(
        var result: AppResult<List<Ingredient>> = AppResult.success(emptyList()),
    ) : IngredientRecognitionRepository {
        override suspend fun recognize(
            imageBase64: String,
            language: RecipeLanguage,
        ): AppResult<List<Ingredient>> = result
    }

    private class EmptyPantryRepository : PantryRepository {
        override fun observeItems(): Flow<List<PantryItem>> = MutableStateFlow(emptyList())
        override suspend fun getItems(): List<PantryItem> = emptyList()
        override suspend fun upsert(item: PantryItem) = Unit
        override suspend fun delete(itemId: String) = Unit
        override suspend fun clearAll() = Unit
    }

    private class SequentialIdGenerator : IdGenerator {
        private var counter = 0
        override fun newId(): String = "id-${++counter}"
    }

    private val testDispatcher = StandardTestDispatcher()
    private val recognitionSession = InMemoryRecognitionSessionRepository()
    private val recognitionRepository = FakeRecognitionRepository()

    private fun candidate(id: String, name: String, confidence: Double) = Ingredient(
        id = id,
        name = name,
        source = IngredientSource.IMAGE,
        confidence = confidence,
        userVerified = false,
    )

    private fun recognitionViewModel() = RecognitionViewModel(
        imageEncoder = FakeImageEncoder(),
        recognitionRepository = recognitionRepository,
        recognitionSession = recognitionSession,
        userPreferences = FakeUserPreferencesRepository(),
        dispatchers = TestDispatcherProvider(testDispatcher),
        languageProvider = { RecipeLanguage.TURKISH },
        savedState = SavedStateHandle(),
        cameraAvailabilityChecker = { true },
    )

    private fun ingredientsViewModel(): IngredientsViewModel {
        val pantry = EmptyPantryRepository()
        val preferences = FakeUserPreferencesRepository()
        return IngredientsViewModel(
            session = InMemoryRecipeSessionRepository(),
            recognitionSession = recognitionSession,
            idGenerator = SequentialIdGenerator(),
            pantryRepository = pantry,
            userPreferences = preferences,
            observeKitchenReadiness = ObserveKitchenReadinessUseCase(
                onboardingRepository = FakeOnboardingRepository(),
                pantryRepository = pantry,
                userPreferencesRepository = preferences,
                recipeHistoryRepository = FakeRecipeHistoryRepository(),
                savedRecipeRepository = FakeSavedRecipeRepository(),
                shoppingListRepository = FakeShoppingListRepository(),
            ),
            featureFlags = FakeFeatureFlagRepository(),
            quotaRepository = FakeRecipeQuotaRepository(),
            savedState = SavedStateHandle(),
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
    fun `yalniz onaylanan adaylar malzeme listesine dogrulanmis olarak gecer`() =
        runTest(testDispatcher) {
            // Düşük güvenli "patlıcan" seçili gelmez; kullanıcı onu bırakır,
            // buna karşılık yüksek güvenli "biber"in işaretini kaldırır.
            recognitionRepository.result = AppResult.success(
                listOf(
                    candidate("c-1", "domates", confidence = 0.94),
                    candidate("c-2", "biber", confidence = 0.88),
                    candidate("c-3", "patlıcan", confidence = 0.21),
                ),
            )
            val ingredients = ingredientsViewModel()
            val recognition = recognitionViewModel()
            advanceUntilIdle()

            recognition.onAction(RecognitionAction.ImagePicked("content://photo/1"))
            advanceUntilIdle()
            recognition.onAction(RecognitionAction.ToggleCandidate("c-2"))
            recognition.onAction(RecognitionAction.ConfirmSelection)
            advanceUntilIdle()

            val transferred = ingredients.state.value.ingredients
            assertEquals(listOf("domates"), transferred.map { it.name })
            assertTrue(
                "kullanıcı onayı devirde kayboldu",
                transferred.single().userVerified,
            )
            // Köprü boşaltılmalı: dolu kalırsa ekrana her dönüşte aynı
            // malzemeler yeniden eklenmeye çalışılırdı.
            assertTrue(recognitionSession.recognizedIngredients.value.isEmpty())
        }

    @Test
    fun `hicbir aday secili degilken onay hicbir sey devretmez`() = runTest(testDispatcher) {
        recognitionRepository.result = AppResult.success(
            listOf(candidate("c-1", "domates", confidence = 0.94)),
        )
        val ingredients = ingredientsViewModel()
        val recognition = recognitionViewModel()
        advanceUntilIdle()

        recognition.onAction(RecognitionAction.ImagePicked("content://photo/1"))
        advanceUntilIdle()
        recognition.onAction(RecognitionAction.ToggleCandidate("c-1"))
        recognition.onAction(RecognitionAction.ConfirmSelection)
        advanceUntilIdle()

        assertTrue(ingredients.state.value.ingredients.isEmpty())
        assertTrue(recognitionSession.recognizedIngredients.value.isEmpty())
    }
}
