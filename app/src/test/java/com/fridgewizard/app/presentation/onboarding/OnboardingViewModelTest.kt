package com.fridgewizard.app.presentation.onboarding

import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.testing.FakeOnboardingRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        repository: FakeOnboardingRepository,
        signInAvailable: Boolean = true,
    ) = OnboardingViewModel(
        onboardingRepository = repository,
        dispatchers = TestDispatcherProvider(testDispatcher),
        signInAvailability = { signInAvailable },
    )

    @Test
    fun `finishing marks onboarding completed and closes the screen`() = runTest {
        val repository = FakeOnboardingRepository()
        val viewModel = createViewModel(repository)
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(OnboardingAction.Finish)
        advanceUntilIdle()

        assertTrue(repository.isCompleted)
        assertEquals(listOf(OnboardingEffect.Completed), effects)
        collector.cancel()
    }

    /** Atlama da tamamlama sayılır: tanıtım bir daha gösterilmez. */
    @Test
    fun `skipping marks onboarding completed`() = runTest {
        val repository = FakeOnboardingRepository()
        val viewModel = createViewModel(repository)

        viewModel.onAction(OnboardingAction.Skip)
        advanceUntilIdle()

        assertTrue(repository.isCompleted)
    }

    /**
     * Bayrak yazılamazsa kullanıcı tanıtım ekranında kilitlenmemeli: ekran
     * yine kapanır, tanıtım yalnız bir sonraki açılışta tekrar görünür.
     */
    @Test
    fun `screen closes even when the flag cannot be written`() = runTest {
        val repository = FakeOnboardingRepository(failOnWrite = true)
        val viewModel = createViewModel(repository)
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(OnboardingAction.Finish)
        advanceUntilIdle()

        assertFalse(repository.isCompleted)
        assertEquals(listOf(OnboardingEffect.Completed), effects)
        collector.cancel()
    }

    /** Çift dokunma ikinci bir yazma ve ikinci bir kapanma etkisi üretmez. */
    @Test
    fun `repeated taps produce a single completion`() = runTest {
        val repository = FakeOnboardingRepository()
        val viewModel = createViewModel(repository)
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(OnboardingAction.Finish)
        viewModel.onAction(OnboardingAction.Finish)
        advanceUntilIdle()

        assertEquals(listOf(OnboardingEffect.Completed), effects)
        collector.cancel()
    }

    // --- Son sayfadaki isteğe bağlı giriş teklifi (issue #103) ---

    @Test
    fun `giris secildiginde bayrak yazilir ve hesap ekranina yonlendirilir`() = runTest {
        val repository = FakeOnboardingRepository()
        val viewModel = createViewModel(repository)
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(OnboardingAction.FinishWithSignIn)
        advanceUntilIdle()

        // Tanıtım tamamlanmış sayılır: kullanıcı giriş yapsa da yapmasa da
        // bir daha görmemeli.
        assertTrue("tanıtım bayrağı yazılmalı", repository.isCompleted)
        assertEquals(listOf(OnboardingEffect.CompletedWithSignIn), effects)
        collector.cancel()
    }

    /**
     * Disk hatası kullanıcının niyetini geçersiz kılmaz: bayrak yazılamasa da
     * hesap ekranına gidilir, tanıtım sonraki açılışta yeniden görünür.
     */
    @Test
    fun `bayrak yazilamasa da hesap ekranina gidilir`() = runTest {
        val repository = FakeOnboardingRepository(failOnWrite = true)
        val viewModel = createViewModel(repository)
        val effects = mutableListOf<OnboardingEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(OnboardingAction.FinishWithSignIn)
        advanceUntilIdle()

        assertEquals(listOf(OnboardingEffect.CompletedWithSignIn), effects)
        collector.cancel()
    }

    @Test
    fun `giris kullanilamazken teklif gosterilmez`() = runTest {
        // Debug derlemesi: AUTH_MODE=shared-key olduğu için sunucu belirteç
        // uçlarını yayımlamıyor; çalışmayan bir düğme gösterilmemeli.
        val viewModel = createViewModel(FakeOnboardingRepository(), signInAvailable = false)

        assertEquals(false, viewModel.state.value.isSignInAvailable)
    }

    @Test
    fun `giris kullanilabilirken teklif gosterilir`() = runTest {
        val viewModel = createViewModel(FakeOnboardingRepository(), signInAvailable = true)

        assertEquals(true, viewModel.state.value.isSignInAvailable)
    }
}
