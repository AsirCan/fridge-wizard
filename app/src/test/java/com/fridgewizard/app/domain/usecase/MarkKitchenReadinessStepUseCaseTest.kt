package com.fridgewizard.app.domain.usecase

import com.fridgewizard.app.core.model.KitchenReadinessStep
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** [MarkKitchenReadinessStepUseCase] testleri (issue #200). */
class MarkKitchenReadinessStepUseCaseTest {

    @Test
    fun `adim mandala yazilir ve onceki adimlar korunur`() = runTest {
        val preferences = FakeUserPreferencesRepository(
            initialKitchenReadinessLatchedSteps = setOf(KitchenReadinessStep.PANTRY.name),
        )
        val useCase = MarkKitchenReadinessStepUseCase(preferences)

        useCase(KitchenReadinessStep.COOKING_MODE)

        assertEquals(
            setOf(
                KitchenReadinessStep.PANTRY.name,
                KitchenReadinessStep.COOKING_MODE.name,
            ),
            preferences.kitchenReadinessLatchedSteps.first(),
        )
    }

    @Test
    fun `ayni adimin tekrar yazilmasi zararsizdir`() = runTest {
        val preferences = FakeUserPreferencesRepository()
        val useCase = MarkKitchenReadinessStepUseCase(preferences)

        useCase(KitchenReadinessStep.COOKING_MODE)
        useCase(KitchenReadinessStep.COOKING_MODE)

        assertEquals(
            setOf(KitchenReadinessStep.COOKING_MODE.name),
            preferences.kitchenReadinessLatchedSteps.first(),
        )
    }
}
