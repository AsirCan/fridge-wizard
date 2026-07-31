package com.fridgewizard.app.domain.model

import com.fridgewizard.shared.measurement.MeasurementUnit

/**
 * Birim fiyat türü (ADR-0005).
 */
enum class PriceUnitType {
    KILOGRAM,
    LITER,
    PIECE,
}

/**
 * Birim bazında hesaplanmış adil karşılaştırma fiyatı (₺/kg, ₺/L, ₺/adet).
 */
data class NormalizedUnitPrice(
    val valuePerBaseUnit: Double,
    val unitType: PriceUnitType,
    val currency: String = "TRY",
)

/**
 * Market fiyat bilgisi domain modeli (ADR-0005).
 * Lisanslı veri sağlayıcısı bulunduğunda kullanılacak sözleşme modelidir.
 */
data class MarketPrice(
    val marketId: String,
    val marketName: String,
    val productName: String,
    val rawPrice: Double,
    val packageAmount: Double,
    val packageUnit: MeasurementUnit,
    val normalizedUnitPrice: NormalizedUnitPrice,
    val currency: String = "TRY",
    val lastUpdatedMillis: Long,
    val isStale: Boolean = false,
)
