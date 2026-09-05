package com.fridgewizard.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Alışveriş listesi kaleminin Room satırı; [unit] kanonik birim adı veya null.
 *
 * [aisleOverride] kullanıcının elle seçtiği reyonun enum adıdır (issue #151);
 * `null` ise reyon addan türetilir ve sözlük iyileştikçe kalem onunla birlikte
 * ilerler.
 */
@Entity(tableName = "shopping_list_items")
data class ShoppingListItemEntity(
    @PrimaryKey val id: String,
    val name: String,
    val quantity: Double?,
    val unit: String?,
    val isChecked: Boolean,
    val sourceRecipeTitle: String?,
    val addedAtEpochMillis: Long,
    val aisleOverride: String? = null,
)
