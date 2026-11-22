package com.fridgewizard.app.presentation.navigation

import com.fridgewizard.app.testing.FakeOnboardingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
class AppStartViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `clean install starts with onboarding`() = runTest {
        val viewModel = AppStartViewModel(FakeOnboardingRepository(initialCompleted = false))

        advanceUntilIdle()

        assertEquals(AppStartState.ONBOARDING, viewModel.state.value)
    }

    @Test
    fun `completed onboarding starts with the main flow`() = runTest {
        val viewModel = AppStartViewModel(FakeOnboardingRepository(initialCompleted = true))

        advanceUntilIdle()

        assertEquals(AppStartState.MAIN, viewModel.state.value)
    }

    /**
     * "Tüm verilerimi sil" (issue #18) bayrağı da temizler. Başlangıç hedefi
     * tepkisel olsaydı tanıtım, kullanıcı Ayarlar'dayken üzerine açılırdı.
     * Karar bir kez verilir; tanıtım bir sonraki açılışta görünür.
     */
    @Test
    fun `flag reset after startup does not reopen onboarding`() = runTest {
        val repository = FakeOnboardingRepository(initialCompleted = true)
        val viewModel = AppStartViewModel(repository)
        advanceUntilIdle()

        repository.setValue(false)
        advanceUntilIdle()

        assertEquals(AppStartState.MAIN, viewModel.state.value)
    }

    /** Bayrak okunana kadar NavHost kurulmaz. */
    @Test
    fun `initial state is loading before the flag is read`() = runTest {
        val viewModel = AppStartViewModel(FakeOnboardingRepository(initialCompleted = true))

        assertEquals(AppStartState.LOADING, viewModel.state.value)
        assertTrue(viewModel.shouldKeepSplashOnScreen())
    }

    @Test
    fun `shouldKeepSplashOnScreen yalniz LOADING durumunda true doner`() {
        assertTrue(shouldKeepSplashOnScreen(AppStartState.LOADING))
        assertFalse(shouldKeepSplashOnScreen(AppStartState.ONBOARDING))
        assertFalse(shouldKeepSplashOnScreen(AppStartState.MAIN))
    }

    @Test
    fun `baslangic hedefi okununca acilis ekrani kosulu false olur`() = runTest {
        val viewModel = AppStartViewModel(FakeOnboardingRepository(initialCompleted = true))
        assertTrue(viewModel.shouldKeepSplashOnScreen())

        advanceUntilIdle()

        assertEquals(AppStartState.MAIN, viewModel.state.value)
        assertFalse(viewModel.shouldKeepSplashOnScreen())
    }

    /**
     * Okuma hatasında (ör. bozuk DataStore) akış LOADING'de kilitlenip sonsuz
     * açılış ekranına yol açmamalı; güvenli varsayılan olan tanıtıma düşer.
     */
    @Test
    fun `okuma hatasinda sonsuz acilis ekrani olusmaz tanitima dusulur`() = runTest {
        val viewModel = AppStartViewModel(FakeOnboardingRepository(failOnRead = true))
        assertTrue(viewModel.shouldKeepSplashOnScreen())

        advanceUntilIdle()

        assertEquals(AppStartState.ONBOARDING, viewModel.state.value)
        assertFalse(viewModel.shouldKeepSplashOnScreen())
    }
}
