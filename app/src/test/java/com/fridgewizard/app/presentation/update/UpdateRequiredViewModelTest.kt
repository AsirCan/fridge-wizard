package com.fridgewizard.app.presentation.update

import android.app.Activity
import com.fridgewizard.app.domain.update.UpdateRequiredState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [UpdateRequiredViewModel] ve mağaza bağlantı yardımcıları birim testleri
 * (issue #237).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UpdateRequiredViewModelTest {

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
    fun `IMMEDIATE basarisiz olunca magaza sayfasina dusulur`() = runTest(testDispatcher) {
        val state = UpdateRequiredState().apply { notifyUpdateRequired() }
        val viewModel = UpdateRequiredViewModel(state)
        val effects = mutableListOf<UpdateRequiredEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(UpdateRequiredAction.UpdateClicked)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLaunchingUpdate)
        assertEquals(listOf(UpdateRequiredEffect.StartImmediateUpdate), effects)

        viewModel.onAction(UpdateRequiredAction.UpdateFlowFinished(InAppUpdateOutcome.FallbackToStore))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLaunchingUpdate)
        assertEquals(
            listOf(
                UpdateRequiredEffect.StartImmediateUpdate,
                UpdateRequiredEffect.OpenPlayStore,
            ),
            effects,
        )
        collector.cancel()
    }

    @Test
    fun `kullanici iptal edince otomatik yeniden baslatma veya magaza dongusu olmaz`() =
        runTest(testDispatcher) {
            val viewModel = UpdateRequiredViewModel(UpdateRequiredState())
            val effects = mutableListOf<UpdateRequiredEffect>()
            val collector = launch { viewModel.effects.toList(effects) }

            viewModel.onAction(UpdateRequiredAction.UpdateClicked)
            advanceUntilIdle()
            viewModel.onAction(UpdateRequiredAction.UpdateFlowFinished(InAppUpdateOutcome.Cancelled))
            advanceUntilIdle()

            assertFalse(viewModel.state.value.isLaunchingUpdate)
            assertEquals(
                "RESULT_CANCELED sonrası yeni bir başlatma veya mağaza efekti çıkmamalı",
                listOf(UpdateRequiredEffect.StartImmediateUpdate),
                effects,
            )
            collector.cancel()
        }

    @Test
    fun `tekrar dene bellek ici durumu sifirlar ve geri doner`() = runTest(testDispatcher) {
        val updateState = UpdateRequiredState().apply { notifyUpdateRequired() }
        assertTrue(updateState.isUpdateRequired.value)

        val viewModel = UpdateRequiredViewModel(updateState)
        val effects = mutableListOf<UpdateRequiredEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(UpdateRequiredAction.RetryClicked)
        advanceUntilIdle()

        assertFalse("Tekrar dene bayrağı sıfırlamalı", updateState.isUpdateRequired.value)
        assertEquals(listOf(UpdateRequiredEffect.NavigateBack), effects)
        collector.cancel()
    }

    @Test
    fun `kayitli tariflerime git cevrimdisi hedefe yonlendirir`() = runTest(testDispatcher) {
        val viewModel = UpdateRequiredViewModel(UpdateRequiredState())
        val effects = mutableListOf<UpdateRequiredEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(UpdateRequiredAction.BrowseSavedRecipesClicked)
        advanceUntilIdle()

        assertEquals(listOf(UpdateRequiredEffect.NavigateToSavedRecipes), effects)
        collector.cancel()
    }

    @Test
    fun `guncelleme surerken cift tiklama ikinci akis baslatmaz`() = runTest(testDispatcher) {
        val viewModel = UpdateRequiredViewModel(UpdateRequiredState())
        val effects = mutableListOf<UpdateRequiredEffect>()
        val collector = launch { viewModel.effects.toList(effects) }

        viewModel.onAction(UpdateRequiredAction.UpdateClicked)
        viewModel.onAction(UpdateRequiredAction.UpdateClicked)
        advanceUntilIdle()

        assertEquals(listOf(UpdateRequiredEffect.StartImmediateUpdate), effects)
        collector.cancel()
    }

    @Test
    fun `guncelleme baslatilip sonuc gelmeden ekran resume olunca dugme yeniden etkinlesir`() =
        runTest(testDispatcher) {
            val viewModel = UpdateRequiredViewModel(UpdateRequiredState())
            val effects = mutableListOf<UpdateRequiredEffect>()
            val collector = launch { viewModel.effects.toList(effects) }

            viewModel.onAction(UpdateRequiredAction.UpdateClicked)
            advanceUntilIdle()
            assertTrue("akış başlarken düğme kilitli olmalı", viewModel.state.value.isLaunchingUpdate)

            // Döndürme veya kesinti sonrası sonuç dönmeden ekran ON_RESUME'a gelir.
            viewModel.onAction(UpdateRequiredAction.ScreenResumed)
            advanceUntilIdle()

            assertFalse(
                "resume sonrası isLaunchingUpdate sıfırlanmalı ve düğme yeniden etkinleşmeli",
                viewModel.state.value.isLaunchingUpdate,
            )

            // Düğme gerçekten tekrar çalışmalı.
            viewModel.onAction(UpdateRequiredAction.UpdateClicked)
            advanceUntilIdle()
            assertEquals(
                listOf(
                    UpdateRequiredEffect.StartImmediateUpdate,
                    UpdateRequiredEffect.StartImmediateUpdate,
                ),
                effects,
            )
            collector.cancel()
        }

    @Test
    fun `staging paket soneki magaza adresinden atilir`() {
        assertEquals("com.fridgewizard.app", resolveStorePackageName("com.fridgewizard.app.staging"))
        assertEquals("com.fridgewizard.app", resolveStorePackageName("com.fridgewizard.app"))
        assertEquals(
            "market://details?id=com.fridgewizard.app",
            marketStoreUri("com.fridgewizard.app.staging"),
        )
        assertEquals(
            "https://play.google.com/store/apps/details?id=com.fridgewizard.app",
            webStoreUri("com.fridgewizard.app.staging"),
        )
    }

    @Test
    fun `activity sonucu dogru InAppUpdateOutcome degerine eslenir`() {
        assertEquals(InAppUpdateOutcome.Completed, mapActivityResultToOutcome(Activity.RESULT_OK))
        assertEquals(InAppUpdateOutcome.Cancelled, mapActivityResultToOutcome(Activity.RESULT_CANCELED))
        assertEquals(InAppUpdateOutcome.FallbackToStore, mapActivityResultToOutcome(1))
    }
}
