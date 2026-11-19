package com.fridgewizard.app.domain.usecase

import com.fridgewizard.app.domain.model.BillingPeriod
import com.fridgewizard.app.domain.model.SubscriptionPlan
import com.fridgewizard.app.presentation.common.formatMoneyMicros
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [CalculateUpgradeOfferUseCase] testleri (issue #204).
 *
 * Yuvarlama yönleri kabul ölçütüdür: aylık eşdeğer ve tarif başına fiyat para
 * biriminin alt birimine göre yukarı (`CEILING`) yuvarlanır, tasarruf yüzdesi
 * tabana (`FLOOR`) yuvarlanarak asla abartılmaz.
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

        // 299,99 / 12 = 24,999166... → TRY (2 ondalık) CEILING ile 25,00 TL
        assertEquals(25_000_000L, offer.yearlyPerMonthMicros)
        assertEquals(40, offer.savingsPercent)
        // 25,00 / 30 = 0,833333... → TRY (2 ondalık) CEILING ile 0,84 TL
        assertEquals(840_000L, offer.perRecipeMicros)
        assertEquals("TRY", offer.currencyCode)
    }

    @Test
    fun `alt birimin bir kesri fazlasi yukari yuvarlanir`() {
        // 120,01 TL / 12 = 10,000833... TL → HALF_UP 10,00 yapardı; CEILING 10,01 TL yapar.
        // 10,01 TL / 10 = 1,001 TL → HALF_UP 1,00 yapardı; CEILING 1,01 TL yapar.
        val offer = requireNotNull(
            useCase(
                plans = listOf(
                    yearlyPlan(priceAmountMicros = 120_010_000L, currencyCode = "TRY"),
                    monthlyPlan(priceAmountMicros = 15_000_000L, currencyCode = "TRY"),
                ),
                monthlyRecipeLimit = 10,
            ),
        )

        assertEquals(10_010_000L, offer.yearlyPerMonthMicros)
        assertEquals(1_010_000L, offer.perRecipeMicros)

        // Tek bir mikro birim fazlalık bile bir üst kuruşa (10_000 mikro) çıkar.
        val oneMicroExcessOffer = requireNotNull(
            useCase(
                plans = listOf(
                    yearlyPlan(priceAmountMicros = 120_000_001L, currencyCode = "USD"),
                    monthlyPlan(priceAmountMicros = 15_000_000L, currencyCode = "USD"),
                ),
                monthlyRecipeLimit = 10,
            ),
        )

        assertEquals(10_010_000L, oneMicroExcessOffer.yearlyPerMonthMicros)
        assertEquals(1_010_000L, oneMicroExcessOffer.perRecipeMicros)
    }

    @Test
    fun `tam bolunen alt birim degeri degismez`() {
        // 120,12 TL / 12 = tam 10,01 TL; 120,00 TL / 12 = tam 10,00 TL ve / 25 = tam 0,40 TL.
        val exactCentsOffer = requireNotNull(
            useCase(
                plans = listOf(
                    yearlyPlan(priceAmountMicros = 120_120_000L, currencyCode = "TRY"),
                    monthlyPlan(priceAmountMicros = 15_000_000L, currencyCode = "TRY"),
                ),
                monthlyRecipeLimit = 1,
            ),
        )
        assertEquals(10_010_000L, exactCentsOffer.yearlyPerMonthMicros)
        assertEquals(10_010_000L, exactCentsOffer.perRecipeMicros)

        val exactWholeOffer = requireNotNull(
            useCase(
                plans = listOf(
                    yearlyPlan(priceAmountMicros = 120_000_000L, currencyCode = "USD"),
                    monthlyPlan(priceAmountMicros = 15_000_000L, currencyCode = "USD"),
                ),
                monthlyRecipeLimit = 25,
            ),
        )
        assertEquals(10_000_000L, exactWholeOffer.yearlyPerMonthMicros)
        assertEquals(400_000L, exactWholeOffer.perRecipeMicros)
    }

    @Test
    fun `sifir ondalikli para biriminde tam birime yukari yuvarlanir`() {
        // JPY defaultFractionDigits = 0: 12.001 JPY / 12 = 1000,0833... → 1.001 JPY;
        // 1.001 JPY / 30 = 33,3666... → 34 JPY.
        val fractionalJpyOffer = requireNotNull(
            useCase(
                plans = listOf(
                    yearlyPlan(priceAmountMicros = 12_001_000_000L, currencyCode = "JPY"),
                    monthlyPlan(priceAmountMicros = 1_500_000_000L, currencyCode = "JPY"),
                ),
                monthlyRecipeLimit = 30,
            ),
        )
        assertEquals(1_001_000_000L, fractionalJpyOffer.yearlyPerMonthMicros)
        assertEquals(34_000_000L, fractionalJpyOffer.perRecipeMicros)

        // Tam bölünen JPY değeri değişmez: 12.000 / 12 = 1.000 JPY, 1.000 / 25 = 40 JPY.
        val exactJpyOffer = requireNotNull(
            useCase(
                plans = listOf(
                    yearlyPlan(priceAmountMicros = 12_000_000_000L, currencyCode = "JPY"),
                    monthlyPlan(priceAmountMicros = 1_500_000_000L, currencyCode = "JPY"),
                ),
                monthlyRecipeLimit = 25,
            ),
        )
        assertEquals(1_000_000_000L, exactJpyOffer.yearlyPerMonthMicros)
        assertEquals(40_000_000L, exactJpyOffer.perRecipeMicros)
    }

    @Test
    fun `hesap ve bicimlendirme arasinda celiskili yuvarlama olmaz`() {
        // 100,00 USD / 12 = 8,333333... USD → CEILING ile 8,34 USD (HALF_UP olsaydı 8,33 olurdu).
        val usdOffer = requireNotNull(
            useCase(
                plans = listOf(
                    yearlyPlan(priceAmountMicros = 100_000_000L, currencyCode = "USD"),
                    monthlyPlan(priceAmountMicros = 12_000_000L, currencyCode = "USD"),
                ),
                monthlyRecipeLimit = 30,
            ),
        )
        assertEquals(8_340_000L, usdOffer.yearlyPerMonthMicros)
        assertEquals(280_000L, usdOffer.perRecipeMicros)
        assertEquals(
            formatMoneyMicros(8_340_000L, "USD", Locale.US),
            formatMoneyMicros(usdOffer.yearlyPerMonthMicros, "USD", Locale.US),
        )
        // Ham mikro değer doğrudan biçimlendirildiğinde de CEILING ile aynı sonucu verir.
        assertEquals(
            formatMoneyMicros(8_340_000L, "USD", Locale.US),
            formatMoneyMicros(8_330_001L, "USD", Locale.US),
        )
        assertEquals(
            formatMoneyMicros(1_001_000_000L, "JPY", Locale.US),
            formatMoneyMicros(1_000_000_001L, "JPY", Locale.US),
        )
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
