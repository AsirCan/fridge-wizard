package com.fridgewizard.app.domain.model

import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlin.math.roundToLong

/**
 * Paket fiyatından temel birim fiyatını (₺/kg, ₺/L, ₺/adet) hesaplar (ADR-0005).
 * Örnek: 500g 45 TL → 90.0 ₺/kg.
 */
object UnitPriceCalculator {

    fun calculate(
        rawPrice: Double,
        packageAmount: Double,
        unit: MeasurementUnit,
        currency: String = "TRY",
    ): NormalizedUnitPrice? {
        if (rawPrice <= 0.0 || packageAmount <= 0.0) return null

        val (valuePerBaseUnit, unitType) = when (unit) {
            MeasurementUnit.GRAM -> {
                val kgAmount = packageAmount / 1000.0
                (rawPrice / kgAmount) to PriceUnitType.KILOGRAM
            }
            MeasurementUnit.KILOGRAM -> {
                (rawPrice / packageAmount) to PriceUnitType.KILOGRAM
            }
            MeasurementUnit.MILLILITER -> {
                val literAmount = packageAmount / 1000.0
                (rawPrice / literAmount) to PriceUnitType.LITER
            }
            MeasurementUnit.LITER -> {
                (rawPrice / packageAmount) to PriceUnitType.LITER
            }
            MeasurementUnit.PIECE -> {
                (rawPrice / packageAmount) to PriceUnitType.PIECE
            }
            else -> return null
        }

        // 2 ondalık basamağa yuvarlama
        val roundedValue = (valuePerBaseUnit * 100).roundToLong() / 100.0
        return NormalizedUnitPrice(
            valuePerBaseUnit = roundedValue,
            unitType = unitType,
            currency = currency,
        )
    }
}
