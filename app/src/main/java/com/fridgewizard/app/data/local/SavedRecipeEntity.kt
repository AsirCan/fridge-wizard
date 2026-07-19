package com.fridgewizard.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Kaydedilmiş tarifin Room satırı. Liste alanları JSON sütunlarında tutulur;
 * bu Faz 2 sadeleştirmesi ADR-0002'de belgelidir (sorgulanması gereken alanlar
 * normalize edilmiş sütunlardadır, listeler yalnızca gösterim içindir).
 */
@Entity(tableName = "saved_recipes")
data class SavedRecipeEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val languageCode: String,
    val servings: Int,
    val prepTimeMinutes: Int,
    val cookTimeMinutes: Int,
    val difficulty: String,
    val cuisine: String,
    val usedIngredientsJson: String,
    val missingIngredientsJson: String,
    val stepsJson: String,
    val dietTagsJson: String,
    val allergenWarningsJson: String,
    val safetyNotesJson: String,
    val savedAtEpochMillis: Long,
    // v4'te ALTER TABLE ... DEFAULT 0 ile eklendi; şema doğrulaması için default açık.
    @ColumnInfo(defaultValue = "0") val isFavorite: Boolean = false,
)
