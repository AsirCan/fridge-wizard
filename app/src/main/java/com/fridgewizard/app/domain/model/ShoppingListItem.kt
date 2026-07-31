package com.fridgewizard.app.domain.model

import com.fridgewizard.shared.measurement.MeasurementUnit

/**
 * Çevrimdışı alışveriş listesi kalemi (ROADMAP 12.6.4).
 * [sourceRecipeTitle], kalemin hangi tariften geldiğini korur (12.6.4 "tarif kaynağını koruma").
 */
data class ShoppingListItem(
    val id: String,
    val name: String,
    val quantity: Double?,
    val unit: MeasurementUnit?,
    val isChecked: Boolean = false,
    val sourceRecipeTitle: String? = null,
    val addedAtEpochMillis: Long,
)

/**
 * Otomatik birleştirmede kullanılan birim boyutu. Yalnız aynı gruptaki
 * kalemler birleştirilir; kaşık/bardak gibi hacim birimleri ml'ye çevrimi
 * güvenli olmadığı için (ROADMAP "dönüşümü güvenli olmayan kalemler")
 * kendi başına grup sayılır.
 */
enum class UnitMergeGroup { MASS, VOLUME, PIECE, TABLESPOON, TEASPOON, CUP, CLOVE, SLICE, BUNCH, UNSPECIFIED }

fun MeasurementUnit?.mergeGroup(): UnitMergeGroup = when (this) {
    MeasurementUnit.GRAM, MeasurementUnit.KILOGRAM -> UnitMergeGroup.MASS
    MeasurementUnit.MILLILITER, MeasurementUnit.LITER -> UnitMergeGroup.VOLUME
    MeasurementUnit.PIECE -> UnitMergeGroup.PIECE
    MeasurementUnit.TABLESPOON -> UnitMergeGroup.TABLESPOON
    MeasurementUnit.TEASPOON -> UnitMergeGroup.TEASPOON
    MeasurementUnit.CUP -> UnitMergeGroup.CUP
    MeasurementUnit.CLOVE -> UnitMergeGroup.CLOVE
    MeasurementUnit.SLICE -> UnitMergeGroup.SLICE
    MeasurementUnit.BUNCH -> UnitMergeGroup.BUNCH
    null -> UnitMergeGroup.UNSPECIFIED
}
