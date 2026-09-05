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
     * Kullanıcının elle seçtiği reyonun **kimliği**; `null` ise reyon
     * [GroceryAisleClassifier] ile addan türetilir (issue #151).
     *
     * Yalnız **geçersiz kılma** saklanır, çözülmüş reyon değil. Türetilmiş
     * değer de saklansaydı sözlük her iyileştiğinde eski kalemler eski
     * reyonlarında donup kalırdı; kullanıcı da "ben böyle seçmemiştim" diyeceği
     * bir listeyle baş başa kalırdı. Bu hâliyle sözlük ilerler, kullanıcının
     * verdiği karar yerinde kalır.
     *
     * #154'te tip `GroceryAisle`'dan `String`'e genişledi: kullanıcı artık
     * kendi reyonunu ekleyebiliyor ve onun kimliği bir enum sabiti değil.
     * Yerleşik reyon kimlikleri enum adının **aynısı** olduğu için saklanan
     * eski değerler olduğu gibi geçerli kaldı (bkz. [ShoppingAisle]).
     */
    val aisleOverrideId: String? = null,
) {
    /**
     * Kalemin **ham** reyon kimliği: kullanıcı kararı varsa o, yoksa sözlük.
     *
     * "Ham", çünkü geçersiz kılma artık silinmiş bir reyonu gösteriyor olabilir.
     * Ekranda kullanılacak reyon [resolveAisleId] ile bulunur — orada mevcut
     * reyon listesine karşı doğrulanır.
     */
    val rawAisleId: String
        get() = aisleOverrideId ?: GroceryAisleClassifier.classify(name).name
}

/**
 * Kalemin gerçekten gösterileceği reyon kimliği (issue #154).
 *
 * [ShoppingListItem.aisleOverrideId] silinmiş bir reyona işaret ediyorsa
 * **yetim** kalmıştır; bu durumda karar sessizce düşürülür ve reyon sözlükten
 * yeniden türetilir. Silme akışı bu kayıtları zaten temizliyor, ama kural
 * burada da duruyor: bir yetim kayıt hiçbir koşulda kalemi ekranda görünmeyen
 * bir gruba gömmemeli — kullanıcı için kalem "kaybolmuş" olurdu.
 *
 * Sözlüğün döndürdüğü yerleşik reyon da listede bulunamazsa (kuramsal olarak
 * mümkün: yerleşik reyonlar silinemez) kalem [GroceryAisle.OTHER]'a düşer.
 */
fun ShoppingListItem.resolveAisleId(knownAisleIds: Set<String>): String = when {
    rawAisleId in knownAisleIds -> rawAisleId
    GroceryAisleClassifier.classify(name).name in knownAisleIds ->
        GroceryAisleClassifier.classify(name).name
    else -> GroceryAisle.OTHER.name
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
