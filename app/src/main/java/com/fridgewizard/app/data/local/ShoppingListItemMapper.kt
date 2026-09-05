package com.fridgewizard.app.data.local

import com.fridgewizard.shared.measurement.MeasurementUnit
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
        aisleOverride = item.aisleOverrideId,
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
        // #154'ten beri bu bir enum adı değil, **reyon kimliği**; burada
        // doğrulanmaz çünkü doğrulayacak liste (kullanıcının reyonları) veri
        // katmanının bu noktasında yok. Silinmiş bir reyona işaret eden yetim
        // kayıt `ShoppingListItem.resolveAisleId` ile ekranda çözülür.
        aisleOverrideId = entity.aisleOverride,
    )
}
