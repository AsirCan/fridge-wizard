package com.fridgewizard.app.core.model

import com.fridgewizard.shared.measurement.MeasurementUnit
import java.util.Locale

/**
 * İçe aktarılan bir malzeme satırını miktar / birim / ad olarak ayırır
 * (issue #150, ADR-0023).
 *
 * Sunucu malzemeleri **dize** döndürüyor ("2 su bardağı un") ve bu bilinçli:
 * ADR-0023, kanonik birime çevirmeyi istemcinin **önizleme adımına** bıraktı,
 * çünkü orada kullanıcı düzeltebiliyor. Sunucunun tahminini kesinmiş gibi
 * döndürmek, düzeltilemeyen bir yanlış üretirdi.
 *
 * Bu ayrıştırıcı o adımın motoru ve saf Kotlin: `:core:model`'de yaşıyor,
 * `StepDurationParser` ile aynı gerekçeyle — mutfak metnine dair kararlar tek
 * yerde.
 *
 * ## Verilen kararlar
 *
 * - **Ham satır her zaman korunur** ([ParsedIngredientLine.raw]). Ayrıştırma
 *   bir **öneri**dir; ekran ham satırı da gösterebilmeli ki kullanıcı neyin
 *   yanlış anlaşıldığını görsün. Ayrıştırmanın çıktısını tek gerçek saymak,
 *   ADR-0023'ün kaçınmak istediği şeyin ta kendisi olurdu.
 * - **Bilinmeyen birim `null` kalır, uydurulmaz.** "1 tutam tuz"da `tutam`
 *   kanonik bir birim değil; miktar 1, birim `null`, ad "tutam tuz" olur.
 *   `PIECE` varsaymak, kullanıcıya yanlış bir kesinlik satmak olurdu.
 * - **Miktarsız satır bir kusur değil.** "tuz" ya da "karabiber" geçerli
 *   malzeme satırlarıdır; miktar `null` kalır ve ad tüm satırdır.
 * - **Yalnız baştaki miktar okunur.** "2 su bardağı un (250 g)" satırında
 *   parantez içindeki ikinci ölçü ada dahil edilir. İkisini birleştirmeye
 *   çalışmak, hangi ölçünün asıl olduğuna dair bir karar gerektirirdi ve o
 *   karar yanlış olduğunda kullanıcı fark edemezdi.
 *
 * ## Kapsamadığı
 *
 * Aralıklar ("2-3 adet"), yazıyla verilen miktarlar ("iki yumurta") ve
 * "yarım" gibi ifadeler tanınmaz. Tanınmayan satır **kaybolmaz**: miktarsız
 * bir malzeme olarak geçer ve kullanıcı önizlemede düzeltir.
 */
object ImportedIngredientParser {

    /**
     * Birim adayı en fazla kaç sözcük olabilir.
     *
     * İki, çünkü en uzun kanonik takma adlar iki sözcüklü: "su bardağı",
     * "yemek kaşığı", "çay kaşığı". Üçe çıkarmak, "1 kg taze fasulye"de
     * "kg taze fasulye"yi birim adayı yapardı — hiçbir zaman eşleşmez ama
     * boşuna arama demek.
     */
    private const val MAX_UNIT_WORDS = 2

    /** Unicode kesir karakterleri; tarif sitelerinde yaygın. */
    private val VULGAR_FRACTIONS = mapOf(
        '½' to 0.5, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3, '¼' to 0.25, '¾' to 0.75,
        '⅕' to 0.2, '⅖' to 0.4, '⅗' to 0.6, '⅘' to 0.8,
        '⅙' to 1.0 / 6, '⅚' to 5.0 / 6, '⅛' to 0.125, '⅜' to 0.375,
        '⅝' to 0.625, '⅞' to 0.875,
    )

    /**
     * Türkçe yerelde küçültme, İngilizce sözcükleri bozar: `PIECE` → `pıece`.
     * Kök yerelde küçültme ise Türkçe'yi bozar: `SU BARDAĞI` → `su bardaği`.
     *
     * İkisi de denenir, ilk eşleşen kazanır. Tek yerelle yetinmek, girdinin
     * dilini bilmediğimiz bir yerde bir dili sessizce kaybetmek olurdu.
     */
    private val LOOKUP_LOCALES = listOf(Locale.ROOT, Locale.forLanguageTag("tr"))

    fun parse(line: String): ParsedIngredientLine {
        val raw = line.trim()
        if (raw.isEmpty()) return ParsedIngredientLine(raw = raw, name = "")

        val words = raw.split(WHITESPACE).filter { it.isNotEmpty() }
        val (quantity, afterQuantity) = readQuantity(words)
        if (quantity == null) {
            return ParsedIngredientLine(raw = raw, name = raw)
        }

        val (unit, afterUnit) = readUnit(words, afterQuantity)
        val name = words.drop(afterUnit).joinToString(" ")
        return ParsedIngredientLine(
            raw = raw,
            quantity = quantity,
            unit = unit,
            // Miktar okunduysa ama geriye ad kalmadıysa ("2 adet") ham satır
            // ada düşer: adsız bir malzeme listede boş bir satır olurdu.
            name = name.ifBlank { raw },
        )
    }

    /**
     * Baştaki miktarı okur ve kaç sözcük tükettiğini döndürür.
     *
     * Karışık kesir ("1 1/2") iki sözcüktür ve bitişik yazımı ("1½") tek.
     */
    private fun readQuantity(words: List<String>): Pair<Double?, Int> {
        val first = words.firstOrNull() ?: return null to 0
        val firstValue = parseNumber(first) ?: return null to 0

        // "1 1/2 su bardağı" — tam sayıdan sonra gelen kesir ona eklenir.
        val second = words.getOrNull(1)
        if (second != null && firstValue == Math.floor(firstValue) && !first.containsFraction()) {
            val fraction = parseFractionOnly(second)
            if (fraction != null) return (firstValue + fraction) to 2
        }
        return firstValue to 1
    }

    /** Birim adayını uzundan kısaya dener; eşleşmezse birim yok sayılır. */
    private fun readUnit(words: List<String>, from: Int): Pair<MeasurementUnit?, Int> {
        for (size in MAX_UNIT_WORDS downTo 1) {
            if (from + size > words.size) continue
            val candidate = words.subList(from, from + size).joinToString(" ")
            val unit = lookupUnit(candidate)
            if (unit != null) return unit to (from + size)
        }
        return null to from
    }

    private fun lookupUnit(candidate: String): MeasurementUnit? {
        val cleaned = candidate.trim().trimEnd('.', ',')
        if (cleaned.isEmpty()) return null
        return LOOKUP_LOCALES.firstNotNullOfOrNull { locale ->
            MeasurementUnit.fromRaw(cleaned.lowercase(locale))
        }
    }

    /** Tam sayı, ondalık (`1.5` / `1,5`), kesir (`1/2`), unicode kesir (`½`) ve bitişik karışık (`1½`). */
    private fun parseNumber(token: String): Double? {
        val cleaned = token.trim().trimEnd(',', '.')
        if (cleaned.isEmpty()) return null

        // Bitişik karışık kesir: "1½"
        val lastChar = cleaned.last()
        VULGAR_FRACTIONS[lastChar]?.let { fraction ->
            val head = cleaned.dropLast(1)
            if (head.isEmpty()) return fraction
            val whole = head.toPlainDouble() ?: return null
            return whole + fraction
        }

        parseFractionOnly(cleaned)?.let { return it }
        return cleaned.toPlainDouble()
    }

    /** Yalnız kesir biçimleri: `1/2` ve `½`. */
    private fun parseFractionOnly(token: String): Double? {
        val cleaned = token.trim().trimEnd(',', '.')
        if (cleaned.length == 1) return VULGAR_FRACTIONS[cleaned.first()]

        val parts = cleaned.split('/')
        if (parts.size != 2) return null
        val numerator = parts[0].toPlainDouble() ?: return null
        val denominator = parts[1].toPlainDouble() ?: return null
        // Sıfıra bölme bir ayrıştırma hatası değil, anlamsız bir girdi:
        // satır miktarsız kabul edilir ve ham hâliyle korunur.
        if (denominator == 0.0) return null
        return numerator / denominator
    }

    /** Ondalık ayıracı olarak hem nokta hem virgül kabul edilir (TR yazımı). */
    private fun String.toPlainDouble(): Double? =
        replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }

    private fun String.containsFraction(): Boolean =
        contains('/') || any { it in VULGAR_FRACTIONS }

    private val WHITESPACE = Regex("""\s+""")
}

/**
 * Bir malzeme satırının ayrıştırılmış hâli.
 *
 * [raw] her zaman doludur ve ayrıştırma başarısız olsa bile kaybolmaz —
 * önizleme ekranı kullanıcıya neyin anlaşıldığını **ve** neyin yazdığını
 * gösterebilsin diye.
 */
data class ParsedIngredientLine(
    val raw: String,
    val quantity: Double? = null,
    val unit: MeasurementUnit? = null,
    val name: String,
) {
    /** Miktar ya da birim anlaşılamadıysa kullanıcı düzeltmesi beklenir. */
    val needsReview: Boolean get() = quantity == null || unit == null
}
