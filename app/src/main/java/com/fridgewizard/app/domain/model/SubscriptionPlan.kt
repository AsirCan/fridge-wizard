package com.fridgewizard.app.domain.model

/** Abonelik faturalama dönemi (issue #204). */
enum class BillingPeriod {
    MONTHLY,
    YEARLY,
}

/**
 * Play Billing `ProductDetails` alanlarının domain izdüşümü (issue #204).
 *
 * [priceAmountMicros] ve [currencyCode], Play Billing'in `priceAmountMicros`
 * (mikro birim) ve ISO 4217 `priceCurrencyCode` alanlarından gelir. Fiyat
 * kaynak kodda **sabitlenmez**; tek doğru kaynak mağazadır, böylece vergi ve
 * bölgesel fiyatlandırma mağaza tarafında kalır.
 */
data class SubscriptionPlan(
    val productId: String,
    val period: BillingPeriod,
    val priceAmountMicros: Long,
    val currencyCode: String,
)

/**
 * Yıllık ve aylık planlardan türetilmiş yükseltme teklifi (issue #204).
 *
 * [yearlyPerMonthMicros] yıllık planın aylık eşdeğeridir; [savingsPercent]
 * `null` ise tasarruf rozeti gösterilmez. [perRecipeMicros] aylık eşdeğerin
 * kotadaki tarif sayısına bölümüdür.
 */
data class UpgradeOffer(
    val yearly: SubscriptionPlan,
    val monthly: SubscriptionPlan,
    val yearlyPerMonthMicros: Long,
    val savingsPercent: Int?,
    val perRecipeMicros: Long,
) {
    /** Teklifteki tüm tutarlar aynı para birimindedir; katalog bunu doğrular. */
    val currencyCode: String get() = yearly.currencyCode
}
