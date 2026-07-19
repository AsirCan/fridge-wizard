package com.fridgewizard.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Üretilen tarifin geçmiş satırı (Faz 6b F2). Geçmiş yalnız gösterim ve
 * yeniden açma içindir; tarif içeriği alan bazında sorgulanmadığından tek
 * bir sürümlenmiş API DTO payload'ı olarak saklanır (kolon çoğaltması yok).
 */
@Entity(tableName = "recipe_history")
data class RecipeHistoryEntity(
    @PrimaryKey val id: String,
    val payloadJson: String,
    val generatedAtEpochMillis: Long,
)
