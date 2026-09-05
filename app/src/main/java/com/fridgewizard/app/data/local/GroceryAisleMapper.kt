package com.fridgewizard.app.data.local

import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.core.model.ShoppingAisle

/** ShoppingAisle ↔ GroceryAisleEntity dönüşümü (issue #154). */
class GroceryAisleMapper {

    fun toEntity(aisle: ShoppingAisle): GroceryAisleEntity = GroceryAisleEntity(
        id = aisle.id,
        customName = aisle.customName,
        ordering = aisle.ordering,
    )

    /**
     * Yerleşiklik satırda ayrı bir sütun değil, kimlikten **türetilir**:
     * kimlik bir enum adıysa reyon yerleşiktir.
     *
     * Ayrı bir `isBuiltIn` sütunu da tutulabilirdi ama iki doğruluk kaynağı
     * olurdu — ve ayrıştıklarında ortaya çıkan şey, sınıflandırıcının
     * eşleyemediği bir "yerleşik" reyon olurdu.
     */
    fun toDomain(entity: GroceryAisleEntity): ShoppingAisle = ShoppingAisle(
        id = entity.id,
        builtIn = GroceryAisle.entries.firstOrNull { it.name == entity.id },
        customName = entity.customName,
        ordering = entity.ordering,
    )
}
