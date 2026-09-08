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
    /**
     * Tarif bir web bağlantısından içe aktarıldıysa **kaynak adresi**
     * (issue #150, ADR-0023). Üretilen tariflerde `null`.
     *
     * ADR-0023 Karar 4 sunucunun adresi **saklamamasını** şart koşuyor; bu
     * sütun o kararı çiğnemiyor çünkü sakladığı yer kullanıcının **kendi
     * cihazı**. Aradaki fark gizlilik politikasının dayandığı ayrımın ta
     * kendisi: cihazda kalan veri ile sunucuya giden veri.
     *
     * Kullanıcı açısından gerekçesi basit — kaydettiği tarifin nereden
     * geldiğini görebilmeli ve kaynağa dönebilmeli. Saklanmasaydı, kaydedilen
     * tarif kökeni bilinmeyen bir metin olurdu.
     *
     * v9'da `ALTER TABLE` ile eklendi; mevcut satırlar `NULL` kalıyor —
     * doldurulacak bir değer yok, hiçbiri içe aktarılmadı.
     */
    val sourceUrl: String? = null,
)
