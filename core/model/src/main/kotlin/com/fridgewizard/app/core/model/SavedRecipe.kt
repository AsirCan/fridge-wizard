package com.fridgewizard.app.core.model

/** Kalıcı kayıttaki tarif ve kayda özgü meta veriler (Faz 6b F3). */
data class SavedRecipe(
    val recipe: Recipe,
    val isFavorite: Boolean = false,
    /**
     * Tarif bir web bağlantısından içe aktarıldıysa kaynak adresi
     * (issue #150). Üretilen tariflerde `null`.
     *
     * [Recipe]'in değil kaydın alanı: aynı tarif ikinci kez üretilebilir ama
     * "nereden geldiği" kaydın hikâyesidir, tarifin değil.
     */
    val sourceUrl: String? = null,
)
