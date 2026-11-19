package com.fridgewizard.app.presentation.common

import android.text.format.DateFormat
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Currency
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val MICROS_PER_UNIT = BigDecimal.valueOf(1_000_000L)
private const val FALLBACK_DAY_MONTH_PATTERN = "d MMMM"

/**
 * Play Billing mikro para tutarını (milyonda bir birim) [locale] ve ISO 4217
 * [currencyCode] kurallarına göre biçimlendirir (issue #204).
 *
 * Para birimi simgesi ve ondalık ayracı elle birleştirilmez; doğrudan
 * [NumberFormat.getCurrencyInstance] ve [Currency.getInstance] kullanılır.
 */
fun formatMoneyMicros(
    micros: Long,
    currencyCode: String,
    locale: Locale = Locale.getDefault(),
): String {
    val formatter = NumberFormat.getCurrencyInstance(locale).apply {
        roundingMode = RoundingMode.HALF_UP
    }
    val currency = runCatching { Currency.getInstance(currencyCode) }.getOrNull()
    if (currency != null) {
        formatter.currency = currency
        val fractionDigits = currency.defaultFractionDigits.coerceAtLeast(0)
        formatter.minimumFractionDigits = fractionDigits
        formatter.maximumFractionDigits = fractionDigits
    }
    val amount = BigDecimal.valueOf(micros).divide(MICROS_PER_UNIT)
    return formatter.format(amount)
}

/**
 * Epoch milisaniyesini gün + tam ay biçiminde ("1 Ekim" / "October 1")
 * yerelleştirir (issue #204).
 *
 * `java.time` yerine `DateFormat.getBestDateTimePattern(..., "dMMMM")` ve
 * [SimpleDateFormat] kullanılır; `minSdk = 24` üzerinde desugaring olmadan
 * çalışır.
 */
fun formatDayMonth(
    epochMillis: Long,
    locale: Locale = Locale.getDefault(),
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    val pattern = DateFormat.getBestDateTimePattern(locale, "dMMMM")
        ?.takeIf { it.isNotBlank() }
        ?: FALLBACK_DAY_MONTH_PATTERN
    val formatter = SimpleDateFormat(pattern, locale).apply {
        this.timeZone = timeZone
    }
    return formatter.format(Date(epochMillis))
}
