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
    /**
     * [com.fridgewizard.app.core.common.SearchText.fold] uygulanmış başlık
     * (issue #34). Arama SQL'de çalışsın diye yazım anında denormalize edilir;
     * katlama NFD ayrıştırma + kombine işaret temizliği gerektirdiğinden
     * SQLite ifadesiyle üretilemez. v6'da ALTER TABLE ile eklendi, mevcut
     * satırlar migration içinde Kotlin tarafında dolduruldu.
     */
    @ColumnInfo(defaultValue = "") val searchableText: String = "",
)
