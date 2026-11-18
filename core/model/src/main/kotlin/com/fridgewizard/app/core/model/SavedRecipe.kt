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
    /**
     * Kullanıcının tarife verdiği ad (issue #202). `null` ya da boş ise
     * gösterimde AI başlığı kullanılır; [displayTitle] bu kuralı tek yerde
     * uygular.
     */
    val userTitle: String? = null,
    /**
     * Kullanıcının kişisel notu (issue #202). Yalnız cihazda kalır ve
     * paylaşıma varsayılan olarak girmez — tarifin değil kullanıcının
     * bağlamıdır.
     */
    val userNote: String? = null,
    /** Tarifin kaç kez pişirildiği (issue #202); yalnız artar. */
    val cookCount: Int = 0,
    /** En son pişirilme anı (issue #202); [cookCount] sıfırken `null`. */
    val lastCookedAtEpochMillis: Long? = null,
) {
    /**
     * Ekranlarda gösterilecek başlık. Kullanıcı adı boşluktan ibaretse
     * yok sayılır: aksi halde liste ve detay ekranları boş bir başlık
     * çizerdi. Kural burada tutuluyor ki her çağıran kendi `if`'ini yazmasın.
     */
    val displayTitle: String get() = userTitle?.takeIf { it.isNotBlank() } ?: recipe.title

    /** Kullanıcı bu kayda ad veya not eklemişse `true` (issue #202). */
    val isPersonalized: Boolean get() = !userTitle.isNullOrBlank() || !userNote.isNullOrBlank()
}
