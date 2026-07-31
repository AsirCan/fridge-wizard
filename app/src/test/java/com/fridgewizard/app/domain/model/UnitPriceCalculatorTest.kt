package com.fridgewizard.app.domain.model

import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnitPriceCalculatorTest {

    @Test
    fun `calculates price per kg for grams correctly`() {
        // 500g for 45 TRY -> 90 TRY/kg
        val result = UnitPriceCalculator.calculate(
            rawPrice = 45.0,
            packageAmount = 500.0,
            unit = MeasurementUnit.GRAM,
        )

        assertEquals(90.0, result?.valuePerBaseUnit ?: 0.0, 0.001)
        assertEquals(PriceUnitType.KILOGRAM, result?.unitType)
        assertEquals("TRY", result?.currency)
    }

    @Test
    fun `calculates price per kg for kilograms correctly`() {
        // 2.5kg for 100 TRY -> 40 TRY/kg
        val result = UnitPriceCalculator.calculate(
            rawPrice = 100.0,
            packageAmount = 2.5,
            unit = MeasurementUnit.KILOGRAM,
        )

        assertEquals(40.0, result?.valuePerBaseUnit ?: 0.0, 0.001)
        assertEquals(PriceUnitType.KILOGRAM, result?.unitType)
    }

    @Test
    fun `calculates price per liter for milliliters correctly`() {
        // 250ml for 15 TRY -> 60 TRY/L
        val result = UnitPriceCalculator.calculate(
            rawPrice = 15.0,
            packageAmount = 250.0,
            unit = MeasurementUnit.MILLILITER,
        )

        assertEquals(60.0, result?.valuePerBaseUnit ?: 0.0, 0.001)
        assertEquals(PriceUnitType.LITER, result?.unitType)
    }

    @Test
    fun `calculates price per piece correctly`() {
        // 10 pieces for 30 TRY -> 3 TRY/piece
        val result = UnitPriceCalculator.calculate(
            rawPrice = 30.0,
            packageAmount = 10.0,
            unit = MeasurementUnit.PIECE,
        )

        assertEquals(3.0, result?.valuePerBaseUnit ?: 0.0, 0.001)
        assertEquals(PriceUnitType.PIECE, result?.unitType)
    }

    @Test
    fun `returns null for invalid inputs or unmapped units`() {
        assertNull(UnitPriceCalculator.calculate(0.0, 500.0, MeasurementUnit.GRAM))
        assertNull(UnitPriceCalculator.calculate(50.0, 0.0, MeasurementUnit.GRAM))
        assertNull(UnitPriceCalculator.calculate(50.0, 1.0, MeasurementUnit.CUP))
    }
}
