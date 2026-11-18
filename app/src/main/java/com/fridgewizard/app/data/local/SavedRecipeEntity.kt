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
    /**
     * Kullanıcının tarife verdiği ad (issue #202). `null` ise listede ve
     * detayda AI'nın ürettiği [title] gösterilir; boş dize asla yazılmaz,
     * boşluklu metinler yazım anında `null`'a normalize edilir.
     *
     * [title]'ın yerine geçmez, onu **ezer**: AI başlığı kayıtta kalır çünkü
     * yeniden üretimde veya ad temizlendiğinde geri dönülecek değer odur.
     *
     * v10'da ALTER TABLE ile eklendi (issue #202); mevcut satırlar `NULL`
     * kalıyor — hiçbiri kullanıcı adı taşımıyor.
     */
    val userTitle: String? = null,
    /**
     * Kullanıcının tarife düştüğü kişisel not (issue #202).
     *
     * **Yalnız cihazda kalır** ve paylaşıma varsayılan olarak girmez: not,
     * tarifin kendisi değil kullanıcının özel bağlamıdır ("annemin ölçüsü",
     * "tuzu azalt"). v10'da ALTER TABLE ile eklendi (issue #202).
     */
    val userNote: String? = null,
    /**
     * Tarifin kaç kez pişirildiği (issue #202). Sayaç yalnız artar; "son
     * pişirme" zamanı ayrı sütunda tutulur ki geçmiş yeniden yazılmasın.
     *
     * v10'da ALTER TABLE ile eklendi (issue #202); varsayılan `0` çünkü
     * mevcut kayıtların pişirilmiş olduğuna dair bir kanıt yok.
     */
    @ColumnInfo(defaultValue = "0") val cookCount: Int = 0,
    /**
     * En son pişirilme anı (issue #202). `cookCount` sıfırdan büyükken
     * doludur; v10'da ALTER TABLE ile eklendi ve mevcut satırlar `NULL`
     * kalıyor — geçmişe dönük bir zaman uydurulmuyor.
     */
    val lastCookedAtEpochMillis: Long? = null,
)
