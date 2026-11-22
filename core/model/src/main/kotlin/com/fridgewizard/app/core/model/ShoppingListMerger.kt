package com.fridgewizard.app.core.model

import com.fridgewizard.shared.measurement.MeasurementUnit

/**
 * Alışveriş listesi birleştirme kuralları (ROADMAP 12.6.4, README planı):
 *
 * - Birleştirme anahtarı: normalize ad + [UnitMergeGroup].
 * - Kütle `g`, hacim `ml` tabanında toplanır; toplam 1000'i geçerse
 *   okunabilirlik için `kg`/`l` olarak formatlanır.
 * - Boyutu uyuşmayan kalemler otomatik birleştirilmez (kullanıcıya kalır).
 * - İşaretlenmiş (tamamlanmış) kalemler asla birleştirilmez; yeni ihtiyaç
 *   ayrı kalem olarak eklenir.
 * - Bilinen miktar, miktarsız bir kalemle birleşince kaybolmaz.
 */
object ShoppingListMerger {

    private const val BASE_PER_KILO = 1000.0

    private data class MergeKey(val normalizedName: String, val group: UnitMergeGroup)

    fun merge(
        existing: List<ShoppingListItem>,
        incoming: List<ShoppingListItem>,
    ): List<ShoppingListItem> {
        val checked = existing.filter { it.isChecked }
        val mergeable = existing.filterNot { it.isChecked } + incoming

        val merged = mergeable
            .groupBy { MergeKey(ingredientNameKey(it.name), it.unit.mergeGroup()) }
            .map { (key, group) -> mergeGroup(key.group, group) }

        return checked + merged
    }

    /**
     * Var olan bir kalemi günceller; kalem işaretsizse aynı ad ve birim
     * grubundaki diğer işaretsiz kalemlerle [merge] kurallarıyla birleştirir
     * (issue #239).
     *
     * İşaretli kalemler asla birleştirilmez: güncellenen kalem işaretliyse
     * yalnız kendi ad/miktar/birimi değişir, işaretli durumu, reyon geçersiz
     * kılması, tarif kaynağı ve eklenme zamanı korunur. Kimlik listede yoksa
     * liste değişmeden döner.
     */
    fun updateAndMerge(
        existing: List<ShoppingListItem>,
        itemId: String,
        name: String,
        quantity: Double?,
        unit: MeasurementUnit?,
    ): List<ShoppingListItem> {
        val target = existing.firstOrNull { it.id == itemId } ?: return existing
        val updated = target.copy(
            name = name.trim(),
            quantity = quantity,
            unit = unit,
        )
        if (updated.isChecked) {
            return existing.map { if (it.id == itemId) updated else it }
        }
        val others = existing.filterNot { it.id == itemId }
        return merge(existing = others, incoming = listOf(updated))
    }

    private fun mergeGroup(group: UnitMergeGroup, items: List<ShoppingListItem>): ShoppingListItem {
        val first = items.first()
        if (items.size == 1) return first

        val (quantity, unit) = combinedQuantity(group, items)
        return ShoppingListItem(
            id = first.id,
            name = first.name.trim(),
            quantity = quantity,
            unit = unit,
            isChecked = false,
            sourceRecipeTitle = items.firstNotNullOfOrNull { it.sourceRecipeTitle },
            addedAtEpochMillis = items.minOf { it.addedAtEpochMillis },
            // Kullanıcının elle seçtiği reyon birleştirmede kaybolmaz (issue
            // #151). Aynı malzeme tariften yeniden eklendiğinde kalem
            // birleşiyor; geçersiz kılma düşseydi kullanıcının düzeltmesi
            // sessizce geri alınır ve kalem eski, yanlış reyonuna dönerdi.
            aisleOverrideId = items.firstNotNullOfOrNull { it.aisleOverrideId },
        )
    }

    private fun combinedQuantity(
        group: UnitMergeGroup,
        items: List<ShoppingListItem>,
    ): Pair<Double?, MeasurementUnit?> {
        val quantified = items.filter { it.quantity != null }
        if (quantified.isEmpty()) return null to items.first().unit

        return when (group) {
            UnitMergeGroup.MASS -> readable(
                baseTotal = quantified.sumOf { it.baseAmount() },
                baseUnit = MeasurementUnit.GRAM,
                largeUnit = MeasurementUnit.KILOGRAM,
            )

            UnitMergeGroup.VOLUME -> readable(
                baseTotal = quantified.sumOf { it.baseAmount() },
                baseUnit = MeasurementUnit.MILLILITER,
                largeUnit = MeasurementUnit.LITER,
            )

            else -> quantified.sumOf { it.quantity!! } to quantified.first().unit
        }
    }

    /** Kütle/hacim toplamını g↔kg, ml↔l arasında okunabilir birime çevirir. */
    private fun readable(
        baseTotal: Double,
        baseUnit: MeasurementUnit,
        largeUnit: MeasurementUnit,
    ): Pair<Double, MeasurementUnit> =
        if (baseTotal >= BASE_PER_KILO) (baseTotal / BASE_PER_KILO) to largeUnit else baseTotal to baseUnit

    /** Kalemin miktarını grubun taban birimine (g veya ml) çevirir. */
    private fun ShoppingListItem.baseAmount(): Double {
        val amount = requireNotNull(quantity)
        return when (unit) {
            MeasurementUnit.KILOGRAM, MeasurementUnit.LITER -> amount * BASE_PER_KILO
            else -> amount
        }
    }
}
