package com.fridgewizard.app.presentation.common

import android.text.format.DateFormat
import com.fridgewizard.app.domain.usecase.MICROS_SCALE
import com.fridgewizard.app.domain.usecase.currencyFractionDigits
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Currency
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val FALLBACK_DAY_MONTH_PATTERN = "d MMMM"

/**
 * Play Billing mikro para tutarını (milyonda bir birim) [locale] ve ISO 4217
 * [currencyCode] kurallarına göre biçimlendirir (issue #204).
 *
 * Para birimi simgesi ve ondalık ayracı elle birleştirilmez; doğrudan
 * [NumberFormat.getCurrencyInstance] ve [Currency.getInstance] kullanılır.
 * Yuvarlama ölçeği ([currencyFractionDigits]) ve yönü ([RoundingMode.CEILING])
 * `CalculateUpgradeOfferUseCase` ile aynıdır; hesap katmanından gelen tutarlar
 * zaten alt birime hizalı olduğundan burada çelişkili yuvarlama oluşmaz.
 */
fun formatMoneyMicros(
    micros: Long,
    currencyCode: String,
    locale: Locale = Locale.getDefault(),
): String {
    val fractionDigits = currencyFractionDigits(currencyCode)
    val formatter = NumberFormat.getCurrencyInstance(locale).apply {
        roundingMode = RoundingMode.CEILING
        val currency = runCatching { Currency.getInstance(currencyCode) }.getOrNull()
        if (currency != null) {
            this.currency = currency
        }
        minimumFractionDigits = fractionDigits
        maximumFractionDigits = fractionDigits
    }
    val amount = BigDecimal.valueOf(micros, MICROS_SCALE)
        .setScale(fractionDigits, RoundingMode.CEILING)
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
