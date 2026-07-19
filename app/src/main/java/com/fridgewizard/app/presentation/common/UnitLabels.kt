package com.fridgewizard.app.presentation.common

import androidx.annotation.StringRes
import com.fridgewizard.app.R
import com.fridgewizard.app.domain.model.MeasurementUnit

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

/** Miktarı gereksiz ondalık olmadan gösterir: 2.0 → "2", 1.5 → "1.5". */
fun formatQuantity(quantity: Double): String =
    if (quantity % 1.0 == 0.0) quantity.toLong().toString() else quantity.toString()
