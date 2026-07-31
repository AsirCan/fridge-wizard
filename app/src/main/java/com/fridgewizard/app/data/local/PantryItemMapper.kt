package com.fridgewizard.app.data.local

import com.fridgewizard.app.domain.model.PantryItem
import com.fridgewizard.shared.measurement.MeasurementUnit

/**
 * Kiler kalemi ↔ Room satırı dönüşümü.
 * Birim kanonik adıyla saklanır; bilinmeyen ad okurken null'a düşer
 * (veri kaybı yerine "birim belirtilmemiş" davranışı).
 */
object PantryItemMapper {

    fun toEntity(item: PantryItem): PantryItemEntity = PantryItemEntity(
        id = item.id,
        name = item.name,
        quantity = item.quantity,
        unit = item.unit?.canonical,
        expiryEpochDay = item.expiryEpochDay,
        addedAtEpochMillis = item.addedAtEpochMillis,
    )

    fun toDomain(entity: PantryItemEntity): PantryItem = PantryItem(
        id = entity.id,
        name = entity.name,
        quantity = entity.quantity,
        unit = entity.unit?.let { MeasurementUnit.fromRaw(it) },
        expiryEpochDay = entity.expiryEpochDay,
        addedAtEpochMillis = entity.addedAtEpochMillis,
    )
}
