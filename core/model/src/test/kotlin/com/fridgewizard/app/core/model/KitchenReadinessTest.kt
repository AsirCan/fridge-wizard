package com.fridgewizard.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Mutfağın hazırlığı" hesabının birim testleri (issue #200).
 *
 * Odak, kabul ölçütlerinin iki tanesi: yüzde **asla sıfır değildir** ve
 * 8/8'de kart kalıcı olarak kapanır. Saf fonksiyon olduğu için altyapı
 * gerekmez.
 */
class KitchenReadinessTest {

    @Test
    fun `toplam adim sayisi enumdan turer`() {
        assertEquals(8, KitchenReadiness.TOTAL_STEPS)
    }

    @Test
    fun `hic adim yokken yuzde tabandan baslar, sifir degil`() {
        val readiness = KitchenReadiness(emptySet())

        assertEquals(0, readiness.completedCount)
        assertEquals(8, readiness.remainingCount)
        assertEquals(12, readiness.percent)
        assertEquals(KitchenReadinessStep.ONBOARDING, readiness.nextStep)
        assertFalse(readiness.isComplete)
        assertFalse(readiness.isFinalStretch)
    }

    @Test
    fun `uc adimda yuzde 37 ve siradaki adim ilk tarif`() {
        val readiness = KitchenReadiness(
            setOf(
                KitchenReadinessStep.ONBOARDING,
                KitchenReadinessStep.PANTRY,
                KitchenReadinessStep.SERVINGS,
            ),
        )

        assertEquals(3, readiness.completedCount)
        assertEquals("tamsayı bölme aşağı yuvarlar", 37, readiness.percent)
        assertEquals(KitchenReadinessStep.FIRST_RECIPE, readiness.nextStep)
        assertFalse(readiness.isFinalStretch)
    }

    @Test
    fun `alti adimda yuzde 75 ve son duzluk baslar`() {
        val readiness = KitchenReadiness(
            KitchenReadinessStep.entries.take(6).toSet(),
        )

        assertEquals(75, readiness.percent)
        assertTrue(readiness.isFinalStretch)
        assertFalse(readiness.isComplete)
    }

    @Test
    fun `sekizde sekiz yuzde 100, tamam ve son duzluk degil`() {
        val readiness = KitchenReadiness(KitchenReadinessStep.entries.toSet())

        assertEquals(100, readiness.percent)
        assertTrue(readiness.isComplete)
        assertNull("tüm adımlar bitince sıradaki adım yok", readiness.nextStep)
        assertFalse("tamamlanmış kart için 'son adımlar' dili kullanılmaz", readiness.isFinalStretch)
    }

    @Test
    fun `siradaki adim enum sirasina uyar`() {
        assertEquals(
            "sıra ONBOARDING → PANTRY → SERVINGS şeklindedir",
            KitchenReadinessStep.PANTRY,
            KitchenReadiness(setOf(KitchenReadinessStep.ONBOARDING)).nextStep,
        )
        assertEquals(
            KitchenReadinessStep.ONBOARDING,
            KitchenReadiness(setOf(KitchenReadinessStep.PANTRY)).nextStep,
        )
        assertEquals(
            KitchenReadinessStep.DIET_PREFERENCES,
            KitchenReadiness(
                setOf(
                    KitchenReadinessStep.ONBOARDING,
                    KitchenReadinessStep.PANTRY,
                    KitchenReadinessStep.SERVINGS,
                    KitchenReadinessStep.FIRST_RECIPE,
                    KitchenReadinessStep.FIRST_SAVE,
                ),
            ).nextStep,
        )
    }

    // ── Türetme kuralları ───────────────────────────────────────────────────

    @Test
    fun `bos anlik goruntu hicbir adim turetmez`() {
        val derived = deriveKitchenReadinessSteps(
            KitchenReadinessSnapshot(
                hasCompletedOnboarding = false,
                pantryItemCount = 0,
                hasChosenDefaultServings = false,
                recipeHistoryCount = 0,
                savedRecipeCount = 0,
                hasDietOrAllergenPreference = false,
                shoppingListItemCount = 0,
            ),
        )

        assertEquals(emptySet<KitchenReadinessStep>(), derived)
    }

    @Test
    fun `her kural yalniz kendi adimini acar`() {
        fun snapshot(
            onboarding: Boolean = false,
            pantry: Int = 0,
            servings: Boolean = false,
            history: Int = 0,
            saved: Int = 0,
            diet: Boolean = false,
            shopping: Int = 0,
        ) = KitchenReadinessSnapshot(
            hasCompletedOnboarding = onboarding,
            pantryItemCount = pantry,
            hasChosenDefaultServings = servings,
            recipeHistoryCount = history,
            savedRecipeCount = saved,
            hasDietOrAllergenPreference = diet,
            shoppingListItemCount = shopping,
        )

        assertEquals(
            setOf(KitchenReadinessStep.ONBOARDING),
            deriveKitchenReadinessSteps(snapshot(onboarding = true)),
        )
        assertEquals(
            setOf(KitchenReadinessStep.PANTRY),
            deriveKitchenReadinessSteps(snapshot(pantry = 1)),
        )
        assertEquals(
            setOf(KitchenReadinessStep.SERVINGS),
            deriveKitchenReadinessSteps(snapshot(servings = true)),
        )
        assertEquals(
            setOf(KitchenReadinessStep.FIRST_RECIPE),
            deriveKitchenReadinessSteps(snapshot(history = 1)),
        )
        assertEquals(
            setOf(KitchenReadinessStep.FIRST_SAVE),
            deriveKitchenReadinessSteps(snapshot(saved = 1)),
        )
        assertEquals(
            setOf(KitchenReadinessStep.DIET_PREFERENCES),
            deriveKitchenReadinessSteps(snapshot(diet = true)),
        )
        assertEquals(
            setOf(KitchenReadinessStep.SHOPPING_LIST),
            deriveKitchenReadinessSteps(snapshot(shopping = 1)),
        )
    }

    /**
     * Pişirme modu **türetilmez**: kalıcı verisi yok, yalnız olay kaydıyla
     * gelir (bkz. `MarkKitchenReadinessStepUseCase`).
     */
    @Test
    fun `tam anlik goruntu yedi adim turetir, pisirme modu haric`() {
        val derived = deriveKitchenReadinessSteps(
            KitchenReadinessSnapshot(
                hasCompletedOnboarding = true,
                pantryItemCount = 3,
                hasChosenDefaultServings = true,
                recipeHistoryCount = 2,
                savedRecipeCount = 1,
                hasDietOrAllergenPreference = true,
                shoppingListItemCount = 4,
            ),
        )

        assertEquals(7, derived.size)
        assertFalse(derived.contains(KitchenReadinessStep.COOKING_MODE))
    }
}
