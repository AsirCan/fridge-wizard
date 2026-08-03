package com.fridgewizard.app.domain.model

/**
 * Ayarlar ekranında sunulan diyet etiketleri.
 * Değerler API kontratına giden kanonik kimliklerdir; UI etiketleri
 * TR/EN kaynaklardan çözülür. Kontrat serbest etikete de izin verir,
 * bu liste yalnız yerleşik seçenekleri tanımlar.
 *
 * [POPULAR]: hızlı erişim chip'leri olarak ekranda görünen alt küme.
 * [CATEGORIZED]: aranabilir bottom sheet'te gruplandırılmış tam liste.
 */
object DietTags {

    // ── Beslenme biçimi ──
    const val VEGETARIAN = "vegetarian"
    const val VEGAN = "vegan"
    const val PESCATARIAN = "pescatarian"
    const val FLEXITARIAN = "flexitarian"
    const val OVO_VEGETARIAN = "ovo-vegetarian"
    const val LACTO_VEGETARIAN = "lacto-vegetarian"

    // ── Kısıtlama / Düşük ──
    const val GLUTEN_FREE = "gluten-free"
    const val LACTOSE_FREE = "lactose-free"
    const val LOW_CARB = "low-carb"
    const val LOW_FAT = "low-fat"
    const val LOW_SODIUM = "low-sodium"
    const val SUGAR_FREE = "sugar-free"
    const val LOW_CALORIE = "low-calorie"

    // ── Popüler diyetler ──
    const val KETO = "keto"
    const val PALEO = "paleo"
    const val WHOLE30 = "whole30"
    const val DASH = "dash"
    const val MEDITERRANEAN_DIET = "mediterranean-diet"
    const val LOW_FODMAP = "low-fodmap"

    // ── Dini / kültürel ──
    const val HALAL = "halal"
    const val KOSHER = "kosher"

    // ── Diğer ──
    const val RAW_FOOD = "raw-food"
    const val MACROBIOTIC = "macrobiotic"
    const val FRUITARIAN = "fruitarian"

    /** Ekranda hızlı erişim chip'i olarak görünen en popüler etiketler. */
    val POPULAR = listOf(
        VEGETARIAN, VEGAN, GLUTEN_FREE, LACTOSE_FREE,
        KETO, PALEO, HALAL, LOW_CARB,
    )

    /** Tüm yerleşik etiketlerin düz listesi. */
    val ALL = listOf(
        // Beslenme biçimi
        VEGETARIAN, VEGAN, PESCATARIAN, FLEXITARIAN, OVO_VEGETARIAN, LACTO_VEGETARIAN,
        // Kısıtlama
        GLUTEN_FREE, LACTOSE_FREE, LOW_CARB, LOW_FAT, LOW_SODIUM, SUGAR_FREE, LOW_CALORIE,
        // Popüler diyetler
        KETO, PALEO, WHOLE30, DASH, MEDITERRANEAN_DIET, LOW_FODMAP,
        // Dini / kültürel
        HALAL, KOSHER,
        // Diğer
        RAW_FOOD, MACROBIOTIC, FRUITARIAN,
    )

    /**
     * Geriye uyumluluk: mevcut testlerde ve UI'da `STANDARD` referansı
     * popüler listeye yönlendirilir.
     */
    @Deprecated("POPULAR veya ALL kullanın", ReplaceWith("POPULAR"))
    val STANDARD = POPULAR

    /** Gruplandırılmış diyet etiketleri (bottom sheet kategorileri). */
    data class Group(val categoryKey: String, val tags: List<String>)

    /**
     * [categoryKey] değerleri string kaynaklarından çözülür.
     * Anahtar biçimi: `diet_category_<key>`.
     */
    val CATEGORIZED = listOf(
        Group(
            categoryKey = "nutrition_style",
            tags = listOf(VEGETARIAN, VEGAN, PESCATARIAN, FLEXITARIAN, OVO_VEGETARIAN, LACTO_VEGETARIAN),
        ),
        Group(
            categoryKey = "restriction",
            tags = listOf(GLUTEN_FREE, LACTOSE_FREE, LOW_CARB, LOW_FAT, LOW_SODIUM, SUGAR_FREE, LOW_CALORIE),
        ),
        Group(
            categoryKey = "popular_diet",
            tags = listOf(KETO, PALEO, WHOLE30, DASH, MEDITERRANEAN_DIET, LOW_FODMAP),
        ),
        Group(
            categoryKey = "religious_cultural",
            tags = listOf(HALAL, KOSHER),
        ),
        Group(
            categoryKey = "other",
            tags = listOf(RAW_FOOD, MACROBIOTIC, FRUITARIAN),
        ),
    )
}
