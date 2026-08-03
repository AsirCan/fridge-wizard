package com.fridgewizard.backend.validation

import com.fridgewizard.shared.measurement.MeasurementUnit

/**
 * AI tarafından veya ham metin olarak gelen Türkçe ve İngilizce birimleri
 * kanonik [MeasurementUnit] dizgisine ("g", "kg", "tbsp", "cup" vb.) normalize eden yardımcı.
 */
object TurkishUnitNormalizer {

    fun normalize(rawUnit: String?): String? {
        if (rawUnit.isNullOrBlank()) return null
        val unitEnum = MeasurementUnit.fromRaw(rawUnit)
        return unitEnum?.canonical ?: rawUnit.trim().lowercase()
    }
}
