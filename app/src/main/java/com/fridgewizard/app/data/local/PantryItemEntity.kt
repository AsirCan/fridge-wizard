package com.fridgewizard.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Kiler kaleminin Room satırı (issue #21).
 * [unit] kanonik birim adı veya null; [expiryEpochDay] epoch gün sayısı veya null.
 */
@Entity(tableName = "pantry_items")
data class PantryItemEntity(
    @PrimaryKey val id: String,
    val name: String,
    val quantity: Double?,
    val unit: String?,
    val expiryEpochDay: Long?,
    val addedAtEpochMillis: Long,
)
