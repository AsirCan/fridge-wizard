package com.fridgewizard.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Alışveriş listesi kaleminin Room satırı; [unit] kanonik birim adı veya null. */
@Entity(tableName = "shopping_list_items")
data class ShoppingListItemEntity(
    @PrimaryKey val id: String,
    val name: String,
    val quantity: Double?,
    val unit: String?,
    val isChecked: Boolean,
    val sourceRecipeTitle: String?,
    val addedAtEpochMillis: Long,
)
