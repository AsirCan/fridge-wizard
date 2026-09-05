package com.fridgewizard.app.data.local

import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.core.model.ShoppingListItem

/** ShoppingListItem ↔ ShoppingListItemEntity dönüşümü. */
class ShoppingListItemMapper {

    fun toEntity(item: ShoppingListItem): ShoppingListItemEntity = ShoppingListItemEntity(
        id = item.id,
        name = item.name,
        quantity = item.quantity,
        unit = item.unit?.canonical,
        isChecked = item.isChecked,
        sourceRecipeTitle = item.sourceRecipeTitle,
        addedAtEpochMillis = item.addedAtEpochMillis,
        aisleOverride = item.aisleOverride?.name,
    )

    fun toDomain(entity: ShoppingListItemEntity): ShoppingListItem = ShoppingListItem(
        id = entity.id,
        name = entity.name,
        quantity = entity.quantity,
        // Bilinmeyen saklanmış birim tahmin edilmez; null'a düşer (sessiz bozulma yok).
        unit = entity.unit?.let(MeasurementUnit::fromRaw),
        isChecked = entity.isChecked,
        sourceRecipeTitle = entity.sourceRecipeTitle,
        addedAtEpochMillis = entity.addedAtEpochMillis,
        // Birimle aynı ilke: tanınmayan bir enum adı tahmin edilmez, `null`'a
        // düşer ve reyon sözlükten yeniden türetilir. Alternatifi bir varsayılan
        // reyona sabitlemekti — o da kullanıcının hiç vermediği bir kararı
        // vermiş gibi göstermek olurdu.
        aisleOverride = entity.aisleOverride?.let { stored ->
            GroceryAisle.entries.firstOrNull { it.name == stored }
        },
    )
}
