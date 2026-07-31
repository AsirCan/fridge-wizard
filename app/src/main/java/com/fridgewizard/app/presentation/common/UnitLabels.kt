package com.fridgewizard.app.presentation.common

import androidx.annotation.StringRes
import com.fridgewizard.app.R
import com.fridgewizard.shared.measurement.MeasurementUnit
import java.text.NumberFormat
import java.util.Locale

/** Kanonik ölçü birimini kullanıcıya gösterilecek yerelleştirilmiş etikete eşler. */
@StringRes
fun MeasurementUnit.toLabelRes(): Int = when (this) {
    MeasurementUnit.GRAM -> R.string.unit_gram
    MeasurementUnit.KILOGRAM -> R.string.unit_kilogram
    MeasurementUnit.MILLILITER -> R.string.unit_milliliter
    MeasurementUnit.LITER -> R.string.unit_liter
    MeasurementUnit.PIECE -> R.string.unit_piece
    MeasurementUnit.TABLESPOON -> R.string.unit_tablespoon
    MeasurementUnit.TEASPOON -> R.string.unit_teaspoon
    MeasurementUnit.CUP -> R.string.unit_cup
    MeasurementUnit.CLOVE -> R.string.unit_clove
    MeasurementUnit.SLICE -> R.string.unit_slice
    MeasurementUnit.BUNCH -> R.string.unit_bunch
}

/**
 * Miktarı locale'e göre gereksiz ondalık olmadan gösterir: 2.0 → "2",
 * 1.5 → "1.5" (en) / "1,5" (tr). Varsayılan locale, per-app dil seçimini izler.
 */
fun formatQuantity(quantity: Double, locale: Locale = Locale.getDefault()): String =
    if (quantity % 1.0 == 0.0) {
        quantity.toLong().toString()
    } else {
        NumberFormat.getNumberInstance(locale)
            .apply { maximumFractionDigits = 2 }
            .format(quantity)
    }
