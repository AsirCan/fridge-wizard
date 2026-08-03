package com.fridgewizard.app.domain.model

/**
 * Ayarlar ekranında sunulan yerleşik mutfak (cuisine) seçenekleri (issue #23).
 * Değerler API kontratına giden kanonik kimliklerdir; UI etiketleri TR/EN
 * kaynaklardan çözülür (bkz. cuisineLabel). Kontrat serbest metne de izin
 * verir; bu liste yalnız yerleşik seçenekleri tanımlar.
 *
 * [POPULAR]: hızlı erişim chip'leri olarak ekranda görünen alt küme.
 * [CATEGORIZED]: aranabilir bottom sheet'te bölge bazlı gruplandırılmış tam liste.
 */
object Cuisines {

    // ── Türkiye & Yakın ──
    const val TURKISH = "turkish"
    const val OTTOMAN = "ottoman"
    const val AEGEAN = "aegean"
    const val BLACK_SEA = "black-sea"
    const val SOUTHEASTERN = "southeastern"

    // ── Akdeniz & Güney Avrupa ──
    const val MEDITERRANEAN = "mediterranean"
    const val GREEK = "greek"
    const val ITALIAN = "italian"
    const val SPANISH = "spanish"
    const val FRENCH = "french"
    const val PORTUGUESE = "portuguese"

    // ── Ortadoğu & Kuzey Afrika ──
    const val LEBANESE = "lebanese"
    const val PERSIAN = "persian"
    const val ARAB = "arab"
    const val MOROCCAN = "moroccan"
    const val EGYPTIAN = "egyptian"
    const val ISRAELI = "israeli"

    // ── Güney Asya ──
    const val INDIAN = "indian"
    const val PAKISTANI = "pakistani"
    const val SRI_LANKAN = "sri-lankan"
    const val NEPALI = "nepali"

    // ── Doğu Asya ──
    const val CHINESE = "chinese"
    const val JAPANESE = "japanese"
    const val KOREAN = "korean"
    const val TAIWANESE = "taiwanese"

    // ── Güneydoğu Asya ──
    const val THAI = "thai"
    const val VIETNAMESE = "vietnamese"
    const val INDONESIAN = "indonesian"
    const val MALAYSIAN = "malaysian"
    const val FILIPINO = "filipino"

    // ── Avrupa ──
    const val GERMAN = "german"
    const val BRITISH = "british"
    const val HUNGARIAN = "hungarian"
    const val RUSSIAN = "russian"
    const val POLISH = "polish"
    const val SCANDINAVIAN = "scandinavian"

    // ── Amerika ──
    const val AMERICAN = "american"
    const val MEXICAN = "mexican"
    const val BRAZILIAN = "brazilian"
    const val ARGENTINIAN = "argentinian"
    const val PERUVIAN = "peruvian"
    const val CARIBBEAN = "caribbean"

    // ── Afrika ──
    const val ETHIOPIAN = "ethiopian"
    const val NIGERIAN = "nigerian"
    const val SOUTH_AFRICAN = "south-african"

    /** Ekranda hızlı erişim chip'i olarak görünen en popüler mutfaklar. */
    val POPULAR = listOf(
        TURKISH, ITALIAN, JAPANESE, CHINESE, INDIAN,
        FRENCH, MEXICAN, KOREAN, THAI, MEDITERRANEAN,
    )

    /** Tüm yerleşik mutfakların düz listesi. */
    val ALL = listOf(
        // Türkiye & Yakın
        TURKISH, OTTOMAN, AEGEAN, BLACK_SEA, SOUTHEASTERN,
        // Akdeniz & Güney Avrupa
        MEDITERRANEAN, GREEK, ITALIAN, SPANISH, FRENCH, PORTUGUESE,
        // Ortadoğu & Kuzey Afrika
        LEBANESE, PERSIAN, ARAB, MOROCCAN, EGYPTIAN, ISRAELI,
        // Güney Asya
        INDIAN, PAKISTANI, SRI_LANKAN, NEPALI,
        // Doğu Asya
        CHINESE, JAPANESE, KOREAN, TAIWANESE,
        // Güneydoğu Asya
        THAI, VIETNAMESE, INDONESIAN, MALAYSIAN, FILIPINO,
        // Avrupa
        GERMAN, BRITISH, HUNGARIAN, RUSSIAN, POLISH, SCANDINAVIAN,
        // Amerika
        AMERICAN, MEXICAN, BRAZILIAN, ARGENTINIAN, PERUVIAN, CARIBBEAN,
        // Afrika
        ETHIOPIAN, NIGERIAN, SOUTH_AFRICAN,
    )

    /**
     * Geriye uyumluluk: mevcut testlerde ve UI'da `STANDARD` referansı
     * popüler listeye yönlendirilir.
     */
    @Deprecated("POPULAR veya ALL kullanın", ReplaceWith("POPULAR"))
    val STANDARD = POPULAR

    /** Gruplandırılmış mutfak seçenekleri (bottom sheet bölgeleri). */
    data class Group(val regionKey: String, val cuisines: List<String>)

    /**
     * [regionKey] değerleri string kaynaklarından çözülür.
     * Anahtar biçimi: `cuisine_region_<key>`.
     */
    val CATEGORIZED = listOf(
        Group(
            regionKey = "turkey_nearby",
            cuisines = listOf(TURKISH, OTTOMAN, AEGEAN, BLACK_SEA, SOUTHEASTERN),
        ),
        Group(
            regionKey = "mediterranean_south_europe",
            cuisines = listOf(MEDITERRANEAN, GREEK, ITALIAN, SPANISH, FRENCH, PORTUGUESE),
        ),
        Group(
            regionKey = "middle_east_north_africa",
            cuisines = listOf(LEBANESE, PERSIAN, ARAB, MOROCCAN, EGYPTIAN, ISRAELI),
        ),
        Group(
            regionKey = "south_asia",
            cuisines = listOf(INDIAN, PAKISTANI, SRI_LANKAN, NEPALI),
        ),
        Group(
            regionKey = "east_asia",
            cuisines = listOf(CHINESE, JAPANESE, KOREAN, TAIWANESE),
        ),
        Group(
            regionKey = "southeast_asia",
            cuisines = listOf(THAI, VIETNAMESE, INDONESIAN, MALAYSIAN, FILIPINO),
        ),
        Group(
            regionKey = "europe",
            cuisines = listOf(GERMAN, BRITISH, HUNGARIAN, RUSSIAN, POLISH, SCANDINAVIAN),
        ),
        Group(
            regionKey = "americas",
            cuisines = listOf(AMERICAN, MEXICAN, BRAZILIAN, ARGENTINIAN, PERUVIAN, CARIBBEAN),
        ),
        Group(
            regionKey = "africa",
            cuisines = listOf(ETHIOPIAN, NIGERIAN, SOUTH_AFRICAN),
        ),
    )
}
