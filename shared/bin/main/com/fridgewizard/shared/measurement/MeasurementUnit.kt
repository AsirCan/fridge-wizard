package com.fridgewizard.shared.measurement

/**
 * Kanonik ölçü birimleri. [fromRaw], kullanıcı/AI girdisindeki Türkçe ve
 * İngilizce serbest birim adlarını kanonik birime normalize eder
 * (QA bulgusu: TR birimleri kontratta eksikti — TestSprite koşusu №1).
 *
 * ADR-0006 Karar 3: bu tablo istemci ile üretim backend'inin **ortak
 * sözleşmesidir**. Daha önce Kotlin tarafında ve QA mock'unda (`UNIT_ALIASES`)
 * ikizlenmişti; kayma somut bir QA bulgusu üretti. Artık tek kaynak burasıdır.
 */
enum class MeasurementUnit(val canonical: String) {
    GRAM("g"),
    KILOGRAM("kg"),
    MILLILITER("ml"),
    LITER("l"),
    PIECE("piece"),
    TABLESPOON("tbsp"),
    TEASPOON("tsp"),
    CUP("cup"),
    CLOVE("clove"),
    SLICE("slice"),
    BUNCH("bunch"),
    ;

    companion object {
        private val aliases: Map<String, MeasurementUnit> = buildMap {
            MeasurementUnit.entries.forEach { put(it.canonical, it) }
            put("gram", GRAM)
            put("kilogram", KILOGRAM)
            put("kilo", KILOGRAM)
            put("mililitre", MILLILITER)
            put("litre", LITER)
            put("adet", PIECE)
            put("tane", PIECE)
            put("piece", PIECE)
            put("bardak", CUP)
            put("su bardağı", CUP)
            put("su bardagi", CUP)
            put("yemek kaşığı", TABLESPOON)
            put("yemek kasigi", TABLESPOON)
            put("çay kaşığı", TEASPOON)
            put("cay kasigi", TEASPOON)
            put("diş", CLOVE)
            put("dis", CLOVE)
            put("dilim", SLICE)
            put("demet", BUNCH)
        }

        /** Bilinmeyen birimlerde null döner; çağıran taraf kullanıcıya seçim sunar. */
        fun fromRaw(raw: String): MeasurementUnit? =
            aliases[raw.trim().lowercase()]
    }
}
