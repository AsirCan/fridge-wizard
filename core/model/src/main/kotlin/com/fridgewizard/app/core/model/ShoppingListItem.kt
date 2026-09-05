package com.fridgewizard.app.core.model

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
    /**
     * Kullanıcının elle seçtiği reyon; `null` ise reyon
     * [GroceryAisleClassifier] ile addan türetilir (issue #151).
     *
     * Yalnız **geçersiz kılma** saklanır, çözülmüş reyon değil. Türetilmiş
     * değer de saklansaydı sözlük her iyileştiğinde eski kalemler eski
     * reyonlarında donup kalırdı; kullanıcı da "ben böyle seçmemiştim" diyeceği
     * bir listeyle baş başa kalırdı. Bu hâliyle sözlük ilerler, kullanıcının
     * verdiği karar yerinde kalır.
     */
    val aisleOverride: GroceryAisle? = null,
) {
    /** Kalemin gösterileceği reyon: kullanıcı kararı varsa o, yoksa sözlük. */
    val aisle: GroceryAisle
        get() = aisleOverride ?: GroceryAisleClassifier.classify(name)
}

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
