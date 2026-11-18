package com.fridgewizard.app.domain.usecase

import com.fridgewizard.app.core.model.KitchenReadiness
import com.fridgewizard.app.core.model.KitchenReadinessStep
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.testing.FakeOnboardingRepository
import com.fridgewizard.app.testing.FakePantryRepository
import com.fridgewizard.app.testing.FakeRecipeHistoryRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
import com.fridgewizard.app.testing.FakeShoppingListRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.sampleRecipe
import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ObserveKitchenReadinessUseCase] testleri (issue #200).
 *
 * Kabul ölçütünün çekirdeği burada: gerçek veri silinse bile yüzde
 * **azalmaz**, çünkü bir kez gözlenen adım mandala yazılır.
 */
class ObserveKitchenReadinessUseCaseTest {

    private val onboarding = FakeOnboardingRepository()
    private val pantry = FakePantryRepository()
    private val preferences = FakeUserPreferencesRepository()
    private val history = FakeRecipeHistoryRepository()
    private val saved = FakeSavedRecipeRepository()
    private val shopping = FakeShoppingListRepository()

    private val useCase = ObserveKitchenReadinessUseCase(
        onboardingRepository = onboarding,
        pantryRepository = pantry,
        userPreferencesRepository = preferences,
        recipeHistoryRepository = history,
        savedRecipeRepository = saved,
        shoppingListRepository = shopping,
    )

    private fun pantryItem() = PantryItem(
        id = "pnt-1",
        name = "süt",
        quantity = 1.0,
        unit = MeasurementUnit.LITER,
        addedAtEpochMillis = 1L,
    )

    private fun shoppingItem() = ShoppingListItem(
        id = "shop-1",
        name = "yumurta",
        quantity = 3.0,
        unit = MeasurementUnit.PIECE,
        addedAtEpochMillis = 1L,
    )

    @Test
    fun `kiler bosaltilinca adim tamamlanmis kalir ve yuzde azalmaz`() = runTest {
        onboarding.setValue(true)
        pantry.items.value = listOf(pantryItem())

        val before = useCase().first()
        assertTrue(
            "kiler doluyken PANTRY tamamlanmalı",
            before.completedSteps.contains(KitchenReadinessStep.PANTRY),
        )
        val percentBefore = before.percent

        // Kullanıcı kileri boşalttı: türetilen kümeden adım düşer, mandaldan
        // düşmez. Çubuk geri gitseydi kullanıcı ilerlemesini kaybederdi.
        pantry.clearAll()
        val after = useCase().first()

        assertTrue(
            "mandal sayesinde PANTRY tamamlanmış kalmalı",
            after.completedSteps.contains(KitchenReadinessStep.PANTRY),
        )
        assertEquals("yüzde asla azalmaz", percentBefore, after.percent)
    }

    @Test
    fun `yeni turetilen adim mandala yazilir`() = runTest {
        assertEquals(emptySet<String>(), preferences.kitchenReadinessLatchedSteps.first())

        preferences.setDietTags(setOf("vejetaryen"))
        val readiness = useCase().first()

        assertTrue(readiness.completedSteps.contains(KitchenReadinessStep.DIET_PREFERENCES))
        assertEquals(
            setOf(KitchenReadinessStep.DIET_PREFERENCES.name),
            preferences.kitchenReadinessLatchedSteps.first(),
        )
    }

    /**
     * Mandalda saklanan tanınmayan ad (eski/yeni sürüm farkı) kartı
     * düşürmemeli; sessizce yok sayılır.
     */
    @Test
    fun `mandaldaki bilinmeyen adim yok sayilir`() = runTest {
        val prefs = FakeUserPreferencesRepository(
            initialKitchenReadinessLatchedSteps = setOf("GELECEK_ADIM"),
        )
        val isolatedUseCase = ObserveKitchenReadinessUseCase(
            onboardingRepository = onboarding,
            pantryRepository = pantry,
            userPreferencesRepository = prefs,
            recipeHistoryRepository = history,
            savedRecipeRepository = saved,
            shoppingListRepository = shopping,
        )

        val readiness = isolatedUseCase().first()

        assertEquals(emptySet<KitchenReadinessStep>(), readiness.completedSteps)
        assertEquals(KitchenReadiness.FLOOR_PERCENT, readiness.percent)
    }

    /**
     * Türetilebilen yedi adım tamamlanınca yüzde 87 olur; sekizinci adım
     * (COOKING_MODE) yalnız olay kaydıyla gelir.
     */
    @Test
    fun `tum turetilen adimlar tamamlaninca yuzde 87 olur`() = runTest {
        onboarding.setValue(true)
        pantry.items.value = listOf(pantryItem())
        preferences.setDefaultServings(4)
        history.record(sampleRecipe(id = "rcp-history"))
        saved.save(sampleRecipe(id = "rcp-saved"))
        preferences.setAllergens(listOf("fındık"))
        shopping.addItemsMerging(listOf(shoppingItem()))

        val readiness = useCase().first()

        assertEquals(7, readiness.completedCount)
        assertEquals(87, readiness.percent)
        assertEquals(KitchenReadinessStep.COOKING_MODE, readiness.nextStep)
    }
}
