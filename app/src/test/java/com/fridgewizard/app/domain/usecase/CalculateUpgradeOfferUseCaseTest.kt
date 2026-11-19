package com.fridgewizard.app.domain.usecase

import com.fridgewizard.app.domain.model.BillingPeriod
import com.fridgewizard.app.domain.model.SubscriptionPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [CalculateUpgradeOfferUseCase] testleri (issue #204).
 *
 * Yuvarlama yönleri kabul ölçütüdür: aylık eşdeğer asla aşağı gösterilmez,
 * tasarruf asla abartılmaz.
 */
class CalculateUpgradeOfferUseCaseTest {

    private val useCase = CalculateUpgradeOfferUseCase()

    private fun yearlyPlan(
        priceAmountMicros: Long = 299_990_000L,
        currencyCode: String = "TRY",
    ) = SubscriptionPlan(
        productId = "quota_yearly",
        period = BillingPeriod.YEARLY,
        priceAmountMicros = priceAmountMicros,
        currencyCode = currencyCode,
    )

    private fun monthlyPlan(
        priceAmountMicros: Long = 41_990_000L,
        currencyCode: String = "TRY",
    ) = SubscriptionPlan(
        productId = "quota_monthly",
        period = BillingPeriod.MONTHLY,
        priceAmountMicros = priceAmountMicros,
        currencyCode = currencyCode,
    )

    @Test
    fun `yillik ve aylik plandan teklif hesaplanir`() {
        val offer = requireNotNull(
            useCase(
                plans = listOf(yearlyPlan(), monthlyPlan()),
                monthlyRecipeLimit = 30,
            ),
        ) { "teklif üretilmeli" }

        assertEquals(24_999_167L, offer.yearlyPerMonthMicros)
        assertEquals(40, offer.savingsPercent)
        assertEquals(833_306L, offer.perRecipeMicros)
        assertEquals("TRY", offer.currencyCode)
    }

    /**
     * Tasarruf %40,9166... iken rozet %40 göstermeli; `HALF_UP` %41 gösterip
     * olmayan indirimi vaat ederdi.
     */
    @Test
    fun `tasarruf yuzdesi tabana yuvarlanir`() {
        val offer = useCase(
            plans = listOf(
                yearlyPlan(priceAmountMicros = 7_090_000L),
                monthlyPlan(priceAmountMicros = 1_000_000L),
            ),
            monthlyRecipeLimit = 10,
        )

        assertEquals(40, offer?.savingsPercent)
    }

    @Test
    fun `yillik plan aylik toplamdan pahaliysa tasarruf rozeti gizlenir`() {
        val offer = useCase(
            plans = listOf(
                yearlyPlan(priceAmountMicros = 15_000_000L),
                monthlyPlan(priceAmountMicros = 1_000_000L),
            ),
            monthlyRecipeLimit = 10,
        )

        assertNotNull("teklif yine döner, yalnız rozet gizlenir", offer)
        assertNull(offer?.savingsPercent)
    }

    @Test
    fun `eksik plan teklif uretmez`() {
        assertNull(useCase(plans = listOf(monthlyPlan()), monthlyRecipeLimit = 30))
        assertNull(useCase(plans = listOf(yearlyPlan()), monthlyRecipeLimit = 30))
        assertNull(useCase(plans = emptyList(), monthlyRecipeLimit = 30))
    }

    @Test
    fun `para birimi uyusmazligi teklif uretmez`() {
        val offer = useCase(
            plans = listOf(yearlyPlan(currencyCode = "TRY"), monthlyPlan(currencyCode = "USD")),
            monthlyRecipeLimit = 30,
        )

        assertNull(offer)
    }

    @Test
    fun `sifir veya negatif fiyat teklif uretmez`() {
        assertNull(
            useCase(
                plans = listOf(yearlyPlan(), monthlyPlan(priceAmountMicros = 0L)),
                monthlyRecipeLimit = 30,
            ),
        )
        assertNull(
            useCase(
                plans = listOf(yearlyPlan(priceAmountMicros = -1L), monthlyPlan()),
                monthlyRecipeLimit = 30,
            ),
        )
    }

    @Test
    fun `sifir kota limiti teklif uretmez`() {
        assertNull(
            useCase(
                plans = listOf(yearlyPlan(), monthlyPlan()),
                monthlyRecipeLimit = 0,
            ),
        )
    }
}
