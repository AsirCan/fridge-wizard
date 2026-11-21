package com.fridgewizard.app.presentation.cooking

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.EpochClock
import com.fridgewizard.app.core.model.KitchenReadinessStep
import com.fridgewizard.app.core.model.RecipeHistoryEntry
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipePersonalization
import com.fridgewizard.app.core.model.RecipeStep
import com.fridgewizard.app.domain.usecase.MarkKitchenReadinessStepUseCase
import com.fridgewizard.app.testing.FakeCookingTimerNotifier
import com.fridgewizard.app.testing.FakeRecipeHistoryRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.afterProcessDeath
import com.fridgewizard.app.testing.sampleRecipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Robolectric ile koşuyor: rota argümanları `SavedStateHandle.toRoute` ile
 * okunuyor (`SavedRecipeDetailViewModel` ile aynı kalıp) ve o, çözümlemeyi
 * gerçek bir `Bundle` üzerinden yapıyor. Düz JVM koşusunda `Bundle` taklit
 * edilmemiş olduğu için ViewModel daha kurucusunda düşüyordu; alternatif,
 * üretim kodunda anahtarları elle okumaktı — rota tipiyle anahtar adları
 * arasındaki bağı derleyicinin denetiminden çıkarırdı.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CookingModeViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private val testDispatcher = StandardTestDispatcher()

    /**
     * Saat sanal zamana bağlı: sayaç `delay` ile tikliyor ve kalan süreyi
     * saatten hesaplıyor. İkisi ayrı kaynaklardan beslenseydi test, sayacın
     * gerçekten geri sayıp saymadığını değil kendi kurgusunu ölçerdi.
     */
    private val clock = EpochClock { testDispatcher.scheduler.currentTime }

    private val savedRecipes = FakeSavedRecipeRepository()
    private val history = FakeRecipeHistoryRepository(clock = { clock.nowMillis() })
    private val notifier = FakeCookingTimerNotifier()
    private val preferences = FakeUserPreferencesRepository()

    private val steps = listOf(
        RecipeStep(order = 1, text = "Sebzeleri doğrayın."),
        RecipeStep(order = 2, text = "Kekiği ekleyin."),
        RecipeStep(order = 3, text = "Fırında 35 dakika pişirin."),
    )

    private fun recipe(servings: Int = 2) = sampleRecipe(
        id = RECIPE_ID,
        servings = servings,
        usedIngredients = listOf(
            RecipeIngredient(id = "ing-1", name = "Kekik", quantity = 2.0, unit = MeasurementUnit.TEASPOON),
        ),
        steps = steps,
    )

    private fun handle(servings: Int = 2) =
        SavedStateHandle(mapOf("recipeId" to RECIPE_ID, "servings" to servings))

    private fun createViewModel(savedState: SavedStateHandle = handle()) = CookingModeViewModel(
        savedRecipeRepository = savedRecipes,
        historyRepository = history,
        userPreferences = preferences,
        dispatchers = TestDispatcherProvider(testDispatcher),
        clock = clock,
        notifier = notifier,
        markKitchenReadinessStep = MarkKitchenReadinessStepUseCase(preferences),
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

    // ── Tarifin çözülmesi ───────────────────────────────────────────────────

    @Test
    fun `kayitli tarif kimlikle cozulur`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertEquals(RECIPE_ID, viewModel.state.value.recipe?.id)
        assertEquals(3, viewModel.state.value.stepCount)
    }

    /**
     * Az önce üretilmiş tarifin kalıcı kaydı yoktur; pişirme modu onu
     * geçmişten okur (`RecipesViewModel` süreç ölümünde aynı yolu kullanıyor).
     */
    @Test
    fun `kaydedilmemis tarif gecmisten cozulur`() = runTest(testDispatcher) {
        history.seed(listOf(RecipeHistoryEntry(recipe = recipe(), generatedAtEpochMillis = 0L)))

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(RECIPE_ID, viewModel.state.value.recipe?.id)
    }

    @Test
    fun `hicbir kaynakta yoksa bulunamadi durumu`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertNull(viewModel.state.value.recipe)
        assertFalse(viewModel.state.value.hasSteps)
    }

    /** Kabul ölçütü: ölçeklenmiş miktarlar adım detayına da yansır. */
    @Test
    fun `miktarlar hedef porsiyona olceklenir`() = runTest(testDispatcher) {
        savedRecipes.save(recipe(servings = 2))

        val viewModel = createViewModel(handle(servings = 6))
        advanceUntilIdle()

        assertEquals(6, viewModel.state.value.recipe?.servings)
        assertEquals(6.0, viewModel.state.value.recipe?.usedIngredients?.single()?.quantity!!, 0.0)
    }

    // ── Adım gezintisi ──────────────────────────────────────────────────────

    @Test
    fun `ileri ve geri adim degistirir`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(CookingModeAction.NextStep)
        assertEquals(1, viewModel.state.value.currentStepIndex)
        assertEquals(steps[1].text, viewModel.state.value.currentStep?.text)

        viewModel.onAction(CookingModeAction.PreviousStep)
        assertEquals(0, viewModel.state.value.currentStepIndex)
        assertTrue(viewModel.state.value.isFirstStep)
    }

    @Test
    fun `ilk adimda geri, son adimda ileri gitmez`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(CookingModeAction.PreviousStep)
        assertEquals(0, viewModel.state.value.currentStepIndex)

        repeat(5) { viewModel.onAction(CookingModeAction.NextStep) }
        assertEquals(2, viewModel.state.value.currentStepIndex)
        assertTrue(viewModel.state.value.isLastStep)
    }

    /**
     * Kayıtlı olmayan (geçmişten açılmış) tarifte artırılacak bir sayaç yok:
     * ekran eskisi gibi doğrudan kapanır, kullanıcı panel beklemez.
     */
    @Test
    fun `kayitsiz tarifte tamamla ekrani kapatan efekt gonderir`() = runTest(testDispatcher) {
        history.seed(listOf(RecipeHistoryEntry(recipe = recipe(), generatedAtEpochMillis = 0L)))
        val viewModel = createViewModel()
        advanceUntilIdle()

        val effects = mutableListOf<CookingModeEffect>()
        val collector = launch { viewModel.effects.collect { effects += it } }

        viewModel.onAction(CookingModeAction.Finish)
        advanceUntilIdle()

        assertEquals(listOf(CookingModeEffect.Finished), effects)
        assertNull(viewModel.state.value.completedCookCount)
        collector.cancel()
    }

    // ── Pişirme sayacı (issue #202) ─────────────────────────────────────────

    @Test
    fun `kayitli tarifte tamamla sayaci artirir ve yeni degeri yazar`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(CookingModeAction.Finish)
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.completedCookCount)
        assertEquals(1, savedRecipes.saved.single().cookCount)
    }

    /**
     * Çift dokunma ya da yazma dönmeden ikinci kez basma aynı tarifi iki kez
     * saymamalı: kullanıcı tek bir pişirme yaptı.
     */
    @Test
    fun `tamamla iki kez sayaci iki kez artirmaz`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(CookingModeAction.Finish)
        viewModel.onAction(CookingModeAction.Finish)
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.completedCookCount)
        assertEquals(1, savedRecipes.saved.single().cookCount)
    }

    /**
     * Bayrak `recordCooked` çağrısından önce yazılıyor; süreç ölümünden dönen
     * yeni ViewModel aynı oturumun ikinci "Tamamla"sı sayılır ve saymaz.
     */
    @Test
    fun `kaydedildi bayragi varken yeni viewmodel sayaci artirmaz`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val savedState = handle()
        val viewModel = createViewModel(savedState)
        advanceUntilIdle()

        viewModel.onAction(CookingModeAction.Finish)
        advanceUntilIdle()
        assertEquals(1, savedRecipes.saved.single().cookCount)

        val restored = createViewModel(savedState.afterProcessDeath())
        advanceUntilIdle()
        restored.onAction(CookingModeAction.Finish)
        advanceUntilIdle()

        assertEquals(1, savedRecipes.saved.single().cookCount)
        assertEquals(1, restored.state.value.completedCookCount)
    }

    @Test
    fun `panel kapatma ekrani kapatan efekt gonderir`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(CookingModeAction.Finish)
        advanceUntilIdle()

        val effects = mutableListOf<CookingModeEffect>()
        val collector = launch { viewModel.effects.collect { effects += it } }

        viewModel.onAction(CookingModeAction.DismissCompleted)
        advanceUntilIdle()

        assertEquals(listOf(CookingModeEffect.Finished), effects)
        collector.cancel()
    }

    // ── Sayaç ───────────────────────────────────────────────────────────────

    @Test
    fun `sayac adim metnindeki sureyle kurulur ve geri sayar`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }

        viewModel.onAction(CookingModeAction.StartTimer)
        val timer = viewModel.state.value.timer!!
        assertEquals(35 * 60, timer.totalSeconds)
        assertEquals(35 * 60, timer.remainingSeconds)
        assertTrue(timer.isRunning)
        assertEquals(2, timer.stepIndex)

        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(34 * 60, viewModel.state.value.timer?.remainingSeconds)
    }

    @Test
    fun `suresi olmayan adimda sayac kurulmaz`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(CookingModeAction.StartTimer)

        assertNull(viewModel.state.value.timer)
    }

    @Test
    fun `sayac bitince efekt gonderilir ve durur`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }

        val effects = mutableListOf<CookingModeEffect>()
        val collector = launch { viewModel.effects.collect { effects += it } }

        viewModel.onAction(CookingModeAction.StartTimer)
        advanceTimeBy(35 * 60 * 1000L + 1_000L)
        advanceUntilIdle()

        assertEquals(0, viewModel.state.value.timer?.remainingSeconds)
        assertFalse(viewModel.state.value.timer!!.isRunning)
        assertTrue(viewModel.state.value.timer!!.isFinished)
        assertEquals(listOf(CookingModeEffect.TimerFinished), effects)
        collector.cancel()
    }

    @Test
    fun `duraklatilan sayac kalan sureyi korur ve saymayi birakir`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }

        viewModel.onAction(CookingModeAction.StartTimer)
        advanceTimeBy(5 * 60_000)
        viewModel.onAction(CookingModeAction.PauseTimer)
        val paused = viewModel.state.value.timer!!
        assertFalse(paused.isRunning)
        assertEquals(30 * 60, paused.remainingSeconds)

        advanceTimeBy(10 * 60_000)
        assertEquals(30 * 60, viewModel.state.value.timer?.remainingSeconds)
    }

    @Test
    fun `surdurulen sayac kaldigi yerden devam eder`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }

        viewModel.onAction(CookingModeAction.StartTimer)
        advanceTimeBy(5 * 60_000)
        viewModel.onAction(CookingModeAction.PauseTimer)
        advanceTimeBy(10 * 60_000)

        viewModel.onAction(CookingModeAction.StartTimer)
        assertTrue(viewModel.state.value.timer!!.isRunning)
        assertEquals(35 * 60, viewModel.state.value.timer!!.totalSeconds)

        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(29 * 60, viewModel.state.value.timer?.remainingSeconds)
    }

    @Test
    fun `sayac kaldirilabilir`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }

        viewModel.onAction(CookingModeAction.StartTimer)
        viewModel.onAction(CookingModeAction.DismissTimer)

        assertNull(viewModel.state.value.timer)
        advanceTimeBy(60_000)
        assertNull(viewModel.state.value.timer)
    }

    /**
     * Sayaç adıma ait: fırın çalışırken bir sonraki adımı okumak olağan, o
     * yüzden adım değişimi sayacı durdurmaz.
     */
    @Test
    fun `adim degisimi calisan sayaci durdurmaz`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }
        viewModel.onAction(CookingModeAction.StartTimer)

        viewModel.onAction(CookingModeAction.PreviousStep)

        assertEquals(1, viewModel.state.value.currentStepIndex)
        assertTrue(viewModel.state.value.timer!!.isRunning)
        assertEquals(2, viewModel.state.value.timer!!.stepIndex)
    }

    // ── Süreç ölümü (ADR-0014) ──────────────────────────────────────────────

    @Test
    fun `surec olumunde bulunulan adim korunur`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val savedState = handle()
        val viewModel = createViewModel(savedState)
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }

        val restored = createViewModel(savedState.afterProcessDeath())
        advanceUntilIdle()

        assertEquals(2, restored.state.value.currentStepIndex)
        assertEquals(steps[2].text, restored.state.value.currentStep?.text)
    }

    /**
     * Fırındaki yemeğin sayacı süreç ölümünde durduğu yerden devam etseydi
     * yemek yanardı: ölü geçen süre de sayılmalı. Bu yüzden kalan süre değil
     * **bitiş anı** saklanıyor.
     */
    @Test
    fun `surec olumunde sayac olu gecen sureyi de sayar`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val savedState = handle()
        val viewModel = createViewModel(savedState)
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }
        viewModel.onAction(CookingModeAction.StartTimer)
        advanceTimeBy(60_000)

        // Süreç ölü geçen 10 dakika.
        val bundled = savedState.afterProcessDeath()
        advanceTimeBy(10 * 60_000)

        val restored = createViewModel(bundled)
        runCurrent()

        val timer = restored.state.value.timer!!
        assertTrue(timer.isRunning)
        assertEquals(2, timer.stepIndex)
        assertEquals(24 * 60, timer.remainingSeconds)

        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(23 * 60, restored.state.value.timer?.remainingSeconds)
    }

    @Test
    fun `surec olumunde duraklatilmis sayac duraklatilmis doner`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val savedState = handle()
        val viewModel = createViewModel(savedState)
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }
        viewModel.onAction(CookingModeAction.StartTimer)
        advanceTimeBy(5 * 60_000)
        viewModel.onAction(CookingModeAction.PauseTimer)

        val bundled = savedState.afterProcessDeath()
        advanceTimeBy(10 * 60_000)
        val restored = createViewModel(bundled)
        advanceUntilIdle()

        val timer = restored.state.value.timer!!
        assertFalse(timer.isRunning)
        assertEquals(30 * 60, timer.remainingSeconds)
    }

    /** Kayıt silinirse tarif geçmişten okunmaya devam eder; ekran boşalmaz. */
    @Test
    fun `kayit silinse de gecmis varken tarif kalir`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        history.record(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()

        savedRecipes.delete(RECIPE_ID)
        advanceUntilIdle()

        assertEquals(RECIPE_ID, viewModel.state.value.recipe?.id)
        assertEquals(1, history.observeHistory().first().size)
    }


    // ── Bildirim ve alarm (issue #164) ──────────────────────────────────────

    @Test
    fun `sayac baslatilinca bildirim tarif ve adim bilgisiyle kurulur`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }

        viewModel.onAction(CookingModeAction.StartTimer)

        val session = notifier.started.single()
        assertEquals("Tarif $RECIPE_ID", session.recipeTitle)
        assertEquals(3, session.stepNumber)
        assertEquals(3, session.stepCount)
        assertEquals(
            clock.nowMillis() + 35 * 60 * 1000L,
            session.deadlineEpochMillis,
        )
    }

    @Test
    fun `duraklat ve sayaci kapat bildirimi iptal eder`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }

        viewModel.onAction(CookingModeAction.StartTimer)
        viewModel.onAction(CookingModeAction.PauseTimer)
        assertEquals(1, notifier.cancelCount)

        viewModel.onAction(CookingModeAction.StartTimer)
        viewModel.onAction(CookingModeAction.DismissTimer)
        assertEquals(2, notifier.cancelCount)
    }

    @Test
    fun `tamamla bildirimi iptal eder`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }
        viewModel.onAction(CookingModeAction.StartTimer)

        viewModel.onAction(CookingModeAction.Finish)

        assertEquals(1, notifier.cancelCount)
    }

    /**
     * Süre dolduğunda ViewModel bildirimi **iptal etmez**: uyarıyı alarm
     * gönderiyor ve bu döngü uygulama arka plandayken de tikliyor. İptal
     * etseydi tam ihtiyaç duyulan anda bildirim düşerdi.
     */
    @Test
    fun `sure dolunca bildirim iptal edilmez`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }

        viewModel.onAction(CookingModeAction.StartTimer)
        advanceTimeBy(35 * 60 * 1000L + 1_000L)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.timer!!.isFinished)
        assertEquals(0, notifier.cancelCount)
    }

    /**
     * Bildirim ve alarm sistemde duruyor; süreç ölümünden kendiliğinden sağ
     * çıkıyorlar. Yeniden kurulsalardı aynı alarm ikinci kez planlanır ve
     * bildirim yeniden gönderilirdi.
     */
    @Test
    fun `surec olumunden donen sayac bildirimi yeniden kurmaz`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val savedState = handle()
        val viewModel = createViewModel(savedState)
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }
        viewModel.onAction(CookingModeAction.StartTimer)
        assertEquals(1, notifier.started.size)

        val restored = createViewModel(savedState.afterProcessDeath())
        runCurrent()

        assertTrue(restored.state.value.timer!!.isRunning)
        assertEquals(1, notifier.started.size)
        assertEquals(0, notifier.cancelCount)
    }

    /**
     * Tarif henüz yüklenmemişken sayaç kurulamaz zaten (adım yok), ama
     * kurulabilseydi başlıksız bir bildirim kullanıcıya hangi yemeğin sayacı
     * olduğunu söylemezdi. Kural tek satır ve kolayca kaybolur.
     */
    @Test
    fun `tarif yokken bildirim kurulmaz`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(CookingModeAction.StartTimer)

        assertTrue(notifier.started.isEmpty())
    }

    @Test
    fun `sayac sondurulup yeniden kurulunca yeni bitis ani bildirilir`() = runTest(testDispatcher) {
        savedRecipes.save(recipe())
        val viewModel = createViewModel()
        advanceUntilIdle()
        repeat(2) { viewModel.onAction(CookingModeAction.NextStep) }

        viewModel.onAction(CookingModeAction.StartTimer)
        val first = notifier.started.single().deadlineEpochMillis
        advanceTimeBy(5 * 60_000)
        runCurrent()
        viewModel.onAction(CookingModeAction.PauseTimer)
        advanceTimeBy(10 * 60_000)
        viewModel.onAction(CookingModeAction.StartTimer)

        val second = notifier.started.last().deadlineEpochMillis
        // Duraklamada geçen 10 dakika bitiş anını ileri taşır; eski alarm
        // kalsaydı uyarı erken çalardı.
        assertEquals(first + 10 * 60_000L, second)
        assertEquals(listOf("start", "cancel", "start"), notifier.calls)
    }
    // ── Mutfağın hazırlığı (issue #200) ─────────────────────────────────────

    /**
     * "Pişirme Modu'nu dene" adımının gerçek kaynağı ekranın açılmasıdır: kalıcı
     * bir veri yok, bu yüzden ViewModel oluşurken adım mandala yazılır.
     */
    @Test
    fun `viewmodel olusunca pisirme modu adimi mandala yazilir`() = runTest(testDispatcher) {
        assertEquals(emptySet<String>(), preferences.kitchenReadinessLatchedSteps.first())

        createViewModel()
        advanceUntilIdle()

        assertTrue(
            "COOKING_MODE mandala yazılmalı",
            preferences.kitchenReadinessLatchedSteps.first()
                .contains(KitchenReadinessStep.COOKING_MODE.name),
        )
    }

    // ── Alerjen tercihleri (issue #233) ─────────────────────────────────────

    @Test
    fun `kullanici alerjenleri pisirme modu durumuna akar`() = runTest(testDispatcher) {
        preferences.setAllergens(listOf("süt", "yer fıstığı"))
        savedRecipes.save(recipe())

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(listOf("süt", "yer fıstığı"), viewModel.state.value.userAllergens)
    }

    @Test
    fun `kayitli tarifin displayTitle ve personalNote alanlari pisirme modu durumuna akar`() = runTest(testDispatcher) {
        savedRecipes.save(
            recipe = recipe(),
            personalization = RecipePersonalization(
                userTitle = "Fıstık Ezmeli Sos",
                userNote = "Servis ederken tereyağı ekle.",
            ),
        )
        history.record(recipe())

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals("Fıstık Ezmeli Sos", viewModel.state.value.displayTitle)
        assertEquals("Servis ederken tereyağı ekle.", viewModel.state.value.personalNote)

        // Kayıt silinip geçmişe düşüldüğünde sahiplenme alanları temizlenir.
        savedRecipes.delete(RECIPE_ID)
        advanceUntilIdle()

        assertNull(viewModel.state.value.displayTitle)
        assertNull(viewModel.state.value.personalNote)
    }

    private companion object {
        const val RECIPE_ID = "rcp-cooking"
    }
}
