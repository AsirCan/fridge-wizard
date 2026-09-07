package com.fridgewizard.app.core.model

/**
 * Bir web bağlantısından ayrıştırılmış, **henüz kullanıcı onayından geçmemiş**
 * tarif (issue #150, ADR-0023).
 *
 * [Recipe] değil ve olmamalı. Aradaki fark tek bir alanda değil, **kesinlik
 * derecesinde**:
 *
 * | | [Recipe] | [ImportedRecipe] |
 * |---|---|---|
 * | Malzemeler | Yapılandırılmış ([RecipeIngredient]: ad, miktar, birim) | Ham **dize** ("2 su bardağı un") |
 * | Kaynak | Model üretti, şema doğruladı | Yabancı bir sayfa yazdı |
 * | Eksik alan | Şema zorunlu kılıyor | Sayfada olmayabilir — hepsi nullable |
 *
 * Malzemelerin dize kalması ADR-0023'ün kararı: kanonik birime çevirme
 * istemcinin **önizleme adımında** yapılıyor ve kullanıcı orada düzeltebiliyor.
 * Sunucunun tahminini kesinmiş gibi döndürmek, düzeltilemeyen bir yanlış
 * üretirdi.
 *
 * Aynı gerekçe alanların nullable olmasında da geçerli: bir tarif sayfasında
 * porsiyon yazmıyorsa, "4" varsayıp göstermek uydurmak olur. `null`,
 * kullanıcıya "bunu sen doldur" demenin veri modelindeki karşılığı.
 */
data class ImportedRecipe(
    val title: String,
    /** Ayrıştırmanın yapıldığı adres. **Saklanmaz** (ADR-0023 Karar 4); yalnız kaynağı göstermek için taşınır. */
    val sourceUrl: String,
    val description: String? = null,
    val imageUrl: String? = null,
    val servings: Int? = null,
    val prepTimeMinutes: Int? = null,
    val cookTimeMinutes: Int? = null,
    val totalTimeMinutes: Int? = null,
    /** Ham malzeme satırları; normalizasyon önizleme adımında. */
    val ingredients: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
)
