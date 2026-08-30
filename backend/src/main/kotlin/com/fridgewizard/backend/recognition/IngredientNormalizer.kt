package com.fridgewizard.backend.recognition

import com.fridgewizard.backend.recognition.IngredientCatalog.Category
import com.fridgewizard.backend.recognition.IngredientCatalog.Entry

/**
 * Ham malzeme adını kanonik kimliğe eşler (issue #3, ROADMAP §9.3.4).
 *
 * Model aynı şeyi her seferinde aynı biçimde söylemez: "domates",
 * "Domatesler", "kırmızı domates", "tomatoes" ve "Tomato" tek bir malzemedir.
 * Kanonik kimlik olmadan kiler birleştirme ve tarif eşleştirmesi bunları dört
 * ayrı satır sayar.
 *
 * **Kural tabanlı, model tabanlı değil.** Normalizasyonu modele bırakmak
 * (ör. "kanonik id de üret") ikinci bir hata kaynağı açardı: model uydurduğu
 * bir kimliği kararlılıkla tekrar etmez ve kullanıcının kilerindeki kayıtlar
 * sürüm sürüm kayardı. Buradaki kurallar deterministiktir ve testlidir.
 *
 * **Katalogda olmayan ad reddedilmez.** Bilinmeyen malzeme `ing-x-` önekli
 * türetilmiş bir kimlikle geçer ve kullanıcı doğrulamasına düşer; katalog
 * eksikliği, gerçekten buzdolabında duran bir şeyi görünmez yapmamalı.
 */
object IngredientNormalizer {

    /** Normalizasyon sonucu. */
    data class Normalized(
        val id: String,
        /** İstenen dildeki görünen ad. */
        val displayName: String,
        /** Modelin verdiği ham ad; kullanıcı "bu ne demek" diyebilsin diye korunur. */
        val rawName: String,
        val category: Category,
        /** Katalogda karşılığı bulundu mu; ölçüm ve katalog boşluğu takibi için. */
        val isKnown: Boolean,
    )

    /**
     * Türkçe çoğul ekleri. Sıra önemli: uzun ek önce denenir, yoksa "domatesler"
     * için "-ler" yerine "-r" düşürülürdü.
     */
    private val turkishPluralSuffixes = listOf("lar", "ler")

    /**
     * Ada eklenen ama malzemeyi değiştirmeyen niteleyiciler. Yalnız **tam
     * eşleşme bulunamadığında** düşürülür: "taze soğan" ve "kuru fasulye"
     * katalogda kendi başına birer malzemedir ve bunlar düşürülürse yanlış
     * malzemeye eşlenirlerdi.
     */
    private val modifiers = setOf(
        "taze", "kuru", "kirmizi", "yesil", "sari", "beyaz", "siyah", "mor",
        "buyuk", "kucuk", "orta", "tam", "yagli", "yagsiz", "light", "organik",
        "dogal", "cherry", "baby", "fresh", "dried", "red", "green", "yellow",
        "white", "black", "large", "small", "whole", "raw", "ripe", "olgun",
        "dilimlenmis", "dogranmis", "rendelenmis", "sliced", "chopped", "grated",
        "bir", "adet", "tane", "paket", "kutu", "sise", "a", "an", "the",
    )

    /** Katlanmış ad → katalog girdisi. Çakışmalar `init` içinde yakalanır. */
    private val lookup: Map<String, Entry> = buildMap {
        IngredientCatalog.entries.forEach { entry ->
            (listOf(entry.turkish, entry.english) + entry.aliases).forEach { alias ->
                val key = fold(alias)
                val existing = put(key, entry)
                require(existing == null || existing.id == entry.id) {
                    "Malzeme takma adı iki kanonik kimliğe eşleşiyor: '$key' " +
                        "(${existing?.id} ve ${entry.id})"
                }
            }
        }
    }

    /**
     * @param rawName modelin verdiği ad
     * @param language `tr` veya `en`; görünen adın dili
     * @return null — ad boş ya da anlamsızsa (aday tamamen düşürülür)
     */
    fun normalize(rawName: String, language: String): Normalized? {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_RAW_NAME_LENGTH) return null

        val folded = fold(trimmed)
        if (folded.isEmpty()) return null

        val entry = lookup[folded]
            ?: lookup[singularize(folded)]
            ?: matchWithoutModifiers(folded)

        if (entry != null) {
            return Normalized(
                id = entry.id,
                displayName = if (language == "tr") entry.turkish else entry.english,
                rawName = trimmed,
                category = entry.category,
                isKnown = true,
            )
        }

        // Katalog dışı: kimlik ham addan **deterministik** türetilir. Hash
        // kullanılmıyor — okunabilir bir kimlik, log ve katalog boşluğu
        // analizinde doğrudan işe yarıyor.
        return Normalized(
            id = UNKNOWN_ID_PREFIX + folded.replace(' ', '-'),
            displayName = trimmed,
            rawName = trimmed,
            category = Category.OTHER,
            isKnown = false,
        )
    }

    /**
     * Niteleyicileri düşürerek eşleşme arar: "kırmızı kiraz domatesleri" →
     * "domates". Kalan sözcükler sağdan sola denenir çünkü hem Türkçede hem
     * İngilizcede ana ad genellikle sonda olur ("cherry tomato", "bal kabağı").
     */
    private fun matchWithoutModifiers(folded: String): Entry? {
        val words = folded.split(' ').filter { it.isNotBlank() }
        if (words.size < 2) return null

        val kept = words.filterNot { it in modifiers }
        if (kept.isEmpty()) return null

        keyCandidates(kept).forEach { candidate ->
            lookup[candidate]?.let { return it }
            lookup[singularize(candidate)]?.let { return it }
        }
        return null
    }

    /**
     * Sağdan sola daralan aday anahtarlar: ["bal kabagi", "kabagi"] gibi.
     * En uzun eşleşme önce denenir ki "bal kabağı", "kabak"a düşmesin.
     */
    private fun keyCandidates(words: List<String>): List<String> =
        words.indices.map { start -> words.subList(start, words.size).joinToString(" ") }

    /** Türkçe çoğul ve İngilizce `-s/-es/-ies` eklerini düşürür. */
    private fun singularize(folded: String): String {
        val words = folded.split(' ')
        val last = words.last()
        val singular = turkishSingular(last) ?: englishSingular(last) ?: return folded
        return (words.dropLast(1) + singular).joinToString(" ")
    }

    private fun turkishSingular(word: String): String? {
        turkishPluralSuffixes.forEach { suffix ->
            if (word.length > suffix.length + MIN_STEM_LENGTH && word.endsWith(suffix)) {
                return word.dropLast(suffix.length)
            }
        }
        return null
    }

    private fun englishSingular(word: String): String? = when {
        word.length > MIN_STEM_LENGTH + 3 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length > MIN_STEM_LENGTH + 2 && word.endsWith("oes") -> word.dropLast(2)
        word.length > MIN_STEM_LENGTH + 2 && word.endsWith("ses") -> word.dropLast(2)
        // "olives" → "olive"; "-ss" korunur ("cress" çoğul değildir).
        word.length > MIN_STEM_LENGTH + 1 && word.endsWith("s") && !word.endsWith("ss") ->
            word.dropLast(1)

        else -> null
    }

    /**
     * Karşılaştırma biçimi: küçük harf, aksansız, noktalama ve fazla boşluk yok.
     *
     * **Locale'e bağlı `lowercase()` kullanılmıyor.** Türkçe locale'de
     * `"I".lowercase()` → `"ı"`, kök locale'de `"İ".lowercase()` → birleşik
     * noktalı `"i̇"` üretir. İkisi de sunucunun hangi locale ile açıldığına
     * göre farklı sonuç verir; kota anahtarları gibi burada da davranış
     * ortamdan bağımsız olmalı. Türkçeye özgü harfler bu yüzden **önce elle**
     * eşlenir.
     */
    internal fun fold(raw: String): String {
        val builder = StringBuilder(raw.length)
        raw.forEach { char ->
            when (char) {
                'İ', 'I', 'ı', 'i' -> builder.append('i')
                'Ğ', 'ğ' -> builder.append('g')
                'Ü', 'ü' -> builder.append('u')
                'Ş', 'ş' -> builder.append('s')
                'Ö', 'ö' -> builder.append('o')
                'Ç', 'ç' -> builder.append('c')
                'Â', 'â' -> builder.append('a')
                'Î', 'î' -> builder.append('i')
                'Û', 'û' -> builder.append('u')
                else -> when {
                    char.isLetterOrDigit() -> builder.append(char.lowercaseChar())
                    // Noktalama ve kontrol karakterleri boşluğa iner; ayırıcı
                    // olarak kalmaları "domates, salatalık" gibi girdilerde
                    // sözcük sınırını korur.
                    else -> builder.append(' ')
                }
            }
        }
        return builder.toString().split(' ').filter { it.isNotBlank() }.joinToString(" ")
    }

    /** Bilinmeyen malzeme kimliği öneki; katalog kimlikleriyle çakışmaz. */
    const val UNKNOWN_ID_PREFIX = "ing-x-"

    /** Aşırı uzun ad model kusuru ya da enjeksiyon denemesidir; aday düşer. */
    private const val MAX_RAW_NAME_LENGTH = 64

    /** Ek düşürmenin kökü tüketmemesi için asgari gövde uzunluğu. */
    private const val MIN_STEM_LENGTH = 2
}
