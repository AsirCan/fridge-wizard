package com.fridgewizard.app.core.model

/**
 * Kaydetme anında isteğe bağlı sahiplenme bilgisi (issue #202).
 *
 * İki alan da **bağımsız olarak boş olabilir**: kullanıcı yalnız ad verip
 * not bırakmayabilir, yalnız not yazıp AI başlığını koruyabilir. Bu yüzden
 * alanlar `String` değil nullable; "boş metin" ile "verilmedi" ayrımı
 * kaydetme semantiğinde farklı davranır — verilmeyen alan mevcut değeri
 * korur, verilen alan (boşluğa normalize edilerek) yazılır.
 */
data class RecipePersonalization(
    val userTitle: String? = null,
    val userNote: String? = null,
)
