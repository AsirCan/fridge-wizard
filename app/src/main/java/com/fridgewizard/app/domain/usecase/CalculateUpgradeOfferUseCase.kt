package com.fridgewizard.app.domain.usecase

import com.fridgewizard.app.domain.model.BillingPeriod
import com.fridgewizard.app.domain.model.SubscriptionPlan
import com.fridgewizard.app.domain.model.UpgradeOffer
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject

/**
 * Mağaza kataloğundaki iki plandan yükseltme teklifini hesaplar (issue #204).
 *
 * Saf hesaptır: ağ, saat ve mağaza durumuna dokunmaz; aynı girdi her zaman aynı
 * çıktıyı verir. Girdi geçersizse `null` döner — eksik plan, farklı para
 * birimi, sıfır/negatif fiyat ya da sıfır kota ile teklif üretmek kullanıcıya
 * karşılaştırılamaz bir fiyat gösterirdi.
 *
 * ## Yuvarlama yönleri
 *
 * Tüketici mevzuatı gösterilen referans fiyatın gerçekte ödenenden farklı
 * görünmemesini ister; bu yüzden iki yön bilinçli olarak farklıdır:
 *
 * - **Aylık eşdeğer ve tarif başına tutar `HALF_UP`**: yıllık fiyatın 12'ye
 *   bölümü aylık gösterilirken aşağı yuvarlanırsa ekrandaki aylık tutar
 *   gerçekte tahsil edilenden düşük görünür. Yukarı yuvarlamak, gösterilen
 *   tutarın asla ödenenin altında kalmamasını sağlar.
 * - **Tasarruf yüzdesi `FLOOR`**: tasarruf asla abartılmaz. `HALF_UP` %40,6'yı
 *   %41 göstererek kullanıcıya gerçekte olmayan indirim vaat ederdi.
 */
class CalculateUpgradeOfferUseCase @Inject constructor() {

    operator fun invoke(plans: List<SubscriptionPlan>, monthlyRecipeLimit: Int): UpgradeOffer? {
        val yearly = plans.firstOrNull { it.period == BillingPeriod.YEARLY } ?: return null
        val monthly = plans.firstOrNull { it.period == BillingPeriod.MONTHLY } ?: return null

        // Farklı para birimlerindeki tutarlar karşılaştırılamaz; teklif
        // üretmek yanıltıcı bir indirim göstermek olurdu.
        if (yearly.currencyCode != monthly.currencyCode) return null
        if (yearly.priceAmountMicros <= 0 || monthly.priceAmountMicros <= 0) return null
        if (monthlyRecipeLimit <= 0) return null

        val yearlyMicros = BigDecimal.valueOf(yearly.priceAmountMicros)
        val monthlyYearMicros = BigDecimal.valueOf(monthly.priceAmountMicros)
            .multiply(MONTHS_PER_YEAR)

        // Aylık eşdeğer: kuruş aşağı gösterilmez (gerekçe sınıf KDoc'unda).
        val yearlyPerMonthMicros = yearlyMicros
            .divide(MONTHS_PER_YEAR, 0, RoundingMode.HALF_UP)
            .longValueExact()

        // Tasarruf: (1 - yıllık / (aylık * 12)) * 100, tabana yuvarlanır.
        // Bölme yerine tam sayı pay/payda ile hesaplanır; ara yuvarlama yok.
        val savingsRaw = monthlyYearMicros
            .subtract(yearlyMicros)
            .multiply(HUNDRED)
            .divide(monthlyYearMicros, 0, RoundingMode.FLOOR)

        // Sıfır ya da negatif tasarrufta rozet gizlenir; yanıltıcı indirim yok.
        val savingsPercent = savingsRaw
            .takeIf { it > BigDecimal.ZERO }
            ?.intValueExact()

        val perRecipeMicros = BigDecimal.valueOf(yearlyPerMonthMicros)
            .divide(BigDecimal.valueOf(monthlyRecipeLimit.toLong()), 0, RoundingMode.HALF_UP)
            .longValueExact()

        return UpgradeOffer(
            yearly = yearly,
            monthly = monthly,
            yearlyPerMonthMicros = yearlyPerMonthMicros,
            savingsPercent = savingsPercent,
            perRecipeMicros = perRecipeMicros,
        )
    }

    private companion object {
        val MONTHS_PER_YEAR: BigDecimal = BigDecimal.valueOf(12)
        val HUNDRED: BigDecimal = BigDecimal.valueOf(100)
    }
}
