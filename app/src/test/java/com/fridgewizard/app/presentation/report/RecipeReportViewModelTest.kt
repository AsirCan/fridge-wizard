package com.fridgewizard.app.presentation.report

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.data.repository.RemoteRecipeReportRepository
import com.fridgewizard.app.domain.repository.RecipeReportRepository
import com.fridgewizard.app.testing.FakeRecipeReportRepository
import com.fridgewizard.app.testing.afterProcessDeath
import com.fridgewizard.app.testing.sampleRecipe
import com.fridgewizard.shared.contract.ReportReason
import com.fridgewizard.shared.contract.ReportRequestLimits
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * AI içerik bildirimi ViewModel birim testleri (issue #235, ADR-0025):
 * başarı, hata, 429, çift gönderim engeli, yük gizliliği ve yapılandırma/süreç
 * ölümü durumu koruması.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RecipeReportViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private val testDispatcher = StandardTestDispatcher()
    private val fakeRepository = FakeRecipeReportRepository()

    private fun createViewModel(
        repository: RecipeReportRepository = fakeRepository,
        savedState: SavedStateHandle = SavedStateHandle(),
    ) = RecipeReportViewModel(
        reportRepository = repository,
        dispatchers = TestDispatcherProvider(testDispatcher),
        savedState = savedState,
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
    fun `neden secilmeden gonder pasif ve Submit cagrilsa da istek gitmez`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        viewModel.onAction(RecipeReportAction.Open)

        assertTrue(viewModel.state.value.isSheetOpen)
        assertFalse(viewModel.state.value.canSubmit)

        viewModel.onAction(RecipeReportAction.Submit(sampleRecipe()))
        advanceUntilIdle()

        assertTrue(fakeRepository.calls.isEmpty())
        assertFalse(viewModel.state.value.isSubmitted)
    }

    @Test
    fun `basarili bildirim depo cagrisi yapar ve tesekkur durumuna gecer`() = runTest(testDispatcher) {
        val recipe = sampleRecipe(id = "rcp-ai-1")
        val viewModel = createViewModel()
        viewModel.onAction(RecipeReportAction.Open)
        viewModel.onAction(RecipeReportAction.SelectReason(ReportReason.WRONG_ALLERGEN))
        viewModel.onAction(RecipeReportAction.CommentChanged("  Süt ürünü uyarısı eksik.  "))

        assertTrue(viewModel.state.value.canSubmit)

        viewModel.onAction(RecipeReportAction.Submit(recipe))
        advanceUntilIdle()

        assertEquals(1, fakeRepository.calls.size)
        val call = fakeRepository.calls.single()
        assertEquals(recipe, call.recipe)
        assertEquals(ReportReason.WRONG_ALLERGEN, call.reason)
        assertEquals("Süt ürünü uyarısı eksik.", call.comment)
        assertTrue(viewModel.state.value.isSubmitted)
        assertFalse(viewModel.state.value.isSubmitting)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `ag ve sunucu hatasinda hata gosterilir secimler korunur ve yeniden deneme basarili olur`() =
        runTest(testDispatcher) {
            fakeRepository.nextResult = { AppResult.failure(AppError.Network) }
            val recipe = sampleRecipe()
            val viewModel = createViewModel()

            viewModel.onAction(RecipeReportAction.Open)
            viewModel.onAction(RecipeReportAction.SelectReason(ReportReason.INCORRECT))
            viewModel.onAction(RecipeReportAction.CommentChanged("Adımlar tutarsız"))
            viewModel.onAction(RecipeReportAction.Submit(recipe))
            advanceUntilIdle()

            assertEquals(AppError.Network, viewModel.state.value.error)
            assertFalse(viewModel.state.value.isSubmitted)
            assertFalse(viewModel.state.value.isSubmitting)
            assertEquals(ReportReason.INCORRECT, viewModel.state.value.selectedReason)
            assertEquals("Adımlar tutarsız", viewModel.state.value.comment)

            // Yeniden deneme
            fakeRepository.nextResult = { AppResult.success("rpt-retry") }
            viewModel.onAction(RecipeReportAction.Submit(recipe))
            advanceUntilIdle()

            assertEquals(2, fakeRepository.calls.size)
            assertTrue(viewModel.state.value.isSubmitted)
            assertNull(viewModel.state.value.error)
        }

    @Test
    fun `429 hiz siniri hatasi duruma yansir ve yeniden denemeye acik kalir`() = runTest(testDispatcher) {
        fakeRepository.nextResult = { AppResult.failure(AppError.RateLimited(retryAfterSeconds = 120)) }
        val viewModel = createViewModel()

        viewModel.onAction(RecipeReportAction.Open)
        viewModel.onAction(RecipeReportAction.SelectReason(ReportReason.HARMFUL))
        viewModel.onAction(RecipeReportAction.Submit(sampleRecipe()))
        advanceUntilIdle()

        assertEquals(AppError.RateLimited(120), viewModel.state.value.error)
        assertFalse(viewModel.state.value.isSubmitted)
        assertTrue(viewModel.state.value.canSubmit)
    }

    @Test
    fun `cift gonderim engeli surerken ve basari sonrasinda ikinci istegi reddeder`() = runTest(testDispatcher) {
        val gate = CompletableDeferred<AppResult<String>>()
        fakeRepository.nextResult = { gate.await() }
        val recipe = sampleRecipe()
        val viewModel = createViewModel()

        viewModel.onAction(RecipeReportAction.Open)
        viewModel.onAction(RecipeReportAction.SelectReason(ReportReason.INAPPROPRIATE))

        // İki ardışık Submit — ikincisi isSubmitting=true yüzünden engellenmeli.
        viewModel.onAction(RecipeReportAction.Submit(recipe))
        assertTrue(viewModel.state.value.isSubmitting)
        assertFalse(viewModel.state.value.canSubmit)
        viewModel.onAction(RecipeReportAction.Submit(recipe))

        gate.complete(AppResult.success("rpt-once"))
        advanceUntilIdle()

        assertEquals(1, fakeRepository.calls.size)
        assertTrue(viewModel.state.value.isSubmitted)

        // Başarı sonrası ek Submit çağrısı da ikinci istek atmamalı.
        viewModel.onAction(RecipeReportAction.Submit(recipe))
        advanceUntilIdle()

        assertEquals(1, fakeRepository.calls.size)
    }

    @Test
    fun `yorum alani 500 karakterle sinirlanir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        viewModel.onAction(RecipeReportAction.Open)
        viewModel.onAction(RecipeReportAction.CommentChanged("x".repeat(ReportRequestLimits.MAX_COMMENT_LENGTH + 50)))

        assertEquals(ReportRequestLimits.MAX_COMMENT_LENGTH, viewModel.state.value.comment.length)
    }

    @Test
    fun `gonderilen HTTP yuku kimlik veya kullanici malzeme girdisi icermez`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse.Builder()
                    .code(202)
                    .addHeader("Content-Type", "application/json")
                    .body("""{"reportId":"rpt-privacy","status":"accepted"}""")
                    .build(),
            )
            val json = Json { ignoreUnknownKeys = true }
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(
                    OkHttpClient.Builder()
                        .connectTimeout(10, TimeUnit.SECONDS)
                        .readTimeout(10, TimeUnit.SECONDS)
                        .build(),
                )
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(RecipeApiService::class.java)

            val realIoDispatchers = object : DispatcherProvider {
                override val main: CoroutineDispatcher = Dispatchers.Unconfined
                override val io: CoroutineDispatcher = Dispatchers.IO
                override val default: CoroutineDispatcher = Dispatchers.Default
            }
            val viewModel = RecipeReportViewModel(
                reportRepository = RemoteRecipeReportRepository(api, ApiErrorMapper(json)),
                dispatchers = realIoDispatchers,
                savedState = SavedStateHandle(),
            )
            val recipe = sampleRecipe(id = "local-user-recipe-id", title = "Sebzeli Omlet")
            viewModel.onAction(RecipeReportAction.Open)
            viewModel.onAction(RecipeReportAction.SelectReason(ReportReason.HARMFUL))
            viewModel.onAction(RecipeReportAction.CommentChanged("Güvensiz pişirme adımı"))
            viewModel.onAction(RecipeReportAction.Submit(recipe))

            val settled = viewModel.state.first { !it.isSubmitting && (it.isSubmitted || it.error != null) }
            assertTrue("Gönderim başarılı olmalı, hata: ${settled.error}", settled.isSubmitted)
            val raw = server.takeRequest().body!!.utf8()
            val topKeys = json.parseToJsonElement(raw).jsonObject.keys
            assertEquals(
                setOf("reason", "comment", "promptVersion", "schemaVersion", "language", "recipe"),
                topKeys,
            )
            listOf(
                "userIngredients",
                "fridgeIngredients",
                "allergens",
                "dietTags",
                "userId",
                "accountId",
                "deviceId",
                "subject",
                "email",
                "local-user-recipe-id",
            ).forEach { forbidden ->
                assertFalse("Yük yasak alan/değer içeremez: $forbidden", raw.contains(forbidden))
            }
        } finally {
            server.close()
        }
    }

    @Test
    fun `yapilandirma degisikligi ve surec olumunde sheet durumu korunur`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle()
        val original = createViewModel(savedState = savedState)
        original.onAction(RecipeReportAction.BindRecipe("rcp-1"))
        original.onAction(RecipeReportAction.Open)
        original.onAction(RecipeReportAction.SelectReason(ReportReason.OTHER))
        original.onAction(RecipeReportAction.CommentChanged("Örnek kullanıcı yorumu"))

        val restored = createViewModel(savedState = savedState.afterProcessDeath())
        restored.onAction(RecipeReportAction.BindRecipe("rcp-1"))

        assertEquals("rcp-1", restored.state.value.recipeId)
        assertTrue(restored.state.value.isSheetOpen)
        assertEquals(ReportReason.OTHER, restored.state.value.selectedReason)
        assertEquals("Örnek kullanıcı yorumu", restored.state.value.comment)
        assertFalse(restored.state.value.isSubmitting)
        assertFalse(restored.state.value.isSubmitted)
    }

    @Test
    fun `surec olumunden sonra yeni tarif uretilirse eski bildirim durumu sifirlanir`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle()
        val firstRecipe = sampleRecipe(id = "rcp-old")
        val original = createViewModel(savedState = savedState)
        original.onAction(RecipeReportAction.BindRecipe(firstRecipe.id))
        original.onAction(RecipeReportAction.Open)
        original.onAction(RecipeReportAction.SelectReason(ReportReason.HARMFUL))
        original.onAction(RecipeReportAction.CommentChanged("Eski tarif notu"))
        original.onAction(RecipeReportAction.Submit(firstRecipe))
        advanceUntilIdle()
        original.onAction(RecipeReportAction.RequestHideConfirmation)

        assertTrue(original.state.value.isSubmitted)
        assertTrue(original.state.value.isSheetOpen)
        assertTrue(original.state.value.showHideConfirmDialog)

        // Süreç ölümü sonrası geçmişte bulunamayan tarif yerine yeni bir tarif üretilir.
        val restored = createViewModel(savedState = savedState.afterProcessDeath())
        restored.onAction(RecipeReportAction.BindRecipe("rcp-new"))

        assertEquals("rcp-new", restored.state.value.recipeId)
        assertFalse("eski tarifin açık sayfası yeni tarife taşınmamalı", restored.state.value.isSheetOpen)
        assertFalse("eski tarifin isSubmitted bayrağı yeni tarife taşınmamalı", restored.state.value.isSubmitted)
        assertFalse("eski tarifin gizleme onayı yeni tarife taşınmamalı", restored.state.value.showHideConfirmDialog)
        assertNull(restored.state.value.selectedReason)
        assertEquals("", restored.state.value.comment)
    }
}
