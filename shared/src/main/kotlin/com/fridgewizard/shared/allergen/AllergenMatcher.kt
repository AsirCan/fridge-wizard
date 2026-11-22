package com.fridgewizard.shared.allergen

import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Deterministik alerjen eşleşmesi sonucu.
 *
 * @property userAllergen Kullanıcının ayarlara girdiği özgün alerjen metni.
 * @property matchedTerm Tarif metninde eşleşen normalize edilmiş ifade.
 * @property groupId Eşleşmenin ait olduğu kanonik sözlük grubu kimliği;
 *   sözlük dışı serbest metin girdilerinde `null`.
 */
data class AllergenMatch(
    val userAllergen: String,
    val matchedTerm: String,
    val groupId: String? = null,
)

/**
 * Tarif metinlerini (başlık, açıklama, malzeme adları, adımlar ve isteğe bağlı ek
 * kullanıcı metinleri) kullanıcının bildirdiği alerjenlere karşı deterministik
 * olarak tarayan saf Kotlin eşleştirici (issue #233, ADR-0024).
 *
 * ## Türkçe normalizasyon ve parça bazlı dışlama
 *
 * Metinler `Locale.forLanguageTag("tr")` ile küçük harfe çevrilir, `NFD` ile
 * aksan işaretlerinden ayrıştırılır ve `ı -> i` dönüşümü uygulanır. Dışlama
 * maskeleri (`patates unu`, `yulaf sütü`, `almond butter` vb.) birleşik metinde
 * değil, noktalama (`,`, `;`, `.`, `/` vb.) ve bağlaç (`ve`, `veya`, `ile`,
 * `and`, `or`, `with`) sınırlarıyla bölünmüş tekil ifade parçaları içinde
 * uygulanır; böylece `"patates, un ve tuz"` gibi sıralı malzemelerde gerçek
 * alerjen yanlışlıkla maskelenmez.
 *
 * ## `yer fıstığı` ile `Antep fıstığı` / `çam fıstığı` ayrımı
 *
 * - Açıkça belirtilen `Antep fıstığı`, `Şam fıstığı`, `boz/toz/yeşil/file fıstık`
 *   ve `çam/dolmalık fıstık` ifadeleri `yer fıstığı` grubunda dışlanır.
 * - Açıkça belirtilen `yer fıstığı`, `fıstık ezmesi` ve `çam/dolmalık fıstık`
 *   ifadeleri `Antep fıstığı` ve `ağaç yemişi` gruplarında dışlanır.
 * - Belirsiz yalın `"fıstık"` / `"fıstıkları"` / `"fıstık içi"` ifadeleri ise
 *   yanlış negatif riskini önlemek için hem `yer fıstığı` hem `Antep fıstığı`
 *   kullanıcısı için uyarı üretir (ADR-0024).
 *
 * ## Kelime sınırı, alt terimler ve serbest metin desteği
 *
 * AB 14 ana alerjen grubu, yaygın alt terimler (`yoğurt`, `krema`, `un`, `ekmek`,
 * `makarna`, `somon`, `hamsi`, `midye`, `kalamar`) ve kuruyemiş alt grupları TR/EN
 * eş anlamlı sözlükle taranır. Sözlükte olmayan 3+ harfli veya çok kelimeli özel
 * kullanıcı girdileri (ör. *"muz"*, *"çilek"*, *"kırmızı biber"*, *"green pea"*)
 * son kelimeye Türkçe çekim ve İngilizce çoğul ekleri uygulanarak taranır ve
 * derlenen [Regex] örüntüleri sınırlı önbellekte saklanır.
 */
object AllergenMatcher {

    private val TURKISH_LOCALE: Locale = Locale.forLanguageTag("tr")
    private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{Nd}]+")

    /**
     * Dışlama maskelerinin ötesine taşmaması gereken noktalama sınırları.
     * Kesme işareti (`'`, `’`) ve tire (`-`) bilinçli olarak hariçtir;
     * `"doesn't contain"`, `"gluten-free"`, `"dairy-free"` bütün kalır.
     */
    private val CLAUSE_PUNCTUATION_REGEX = Regex("[,;.:!?/|()\\[\\]\\r\\n\\u2013\\u2014\\u2022+&]+")

    /** Normalize edilmiş parça içinde iki ayrı malzemeyi bağlayan bağlaç sınırları. */
    private val CLAUSE_CONJUNCTION_REGEX = Regex("(?:^| )(?:ve|veya|ya da|ile|and|or|with)(?= |$)")

    private const val MAX_CUSTOM_CACHE_SIZE = 256
    private const val DETERMINISTIC_PREFIX_TR = "otomatik kontrol"
    private const val DETERMINISTIC_PREFIX_EN = "automatic check"

    private val USER_ALLERGEN_NOISE_SUFFIXES = listOf(
        " alerjisi",
        " alerjim",
        " alerji",
        " intoleransi",
        " intolerans",
        " hassasiyeti",
        " allergy",
        " allergies",
        " intolerance",
        " sensitivity",
    )

    private data class AllergenGroup(
        val id: String,
        val userAliases: Set<String>,
        val patterns: List<Regex>,
        val exclusions: List<Regex> = emptyList(),
    ) {
        val aliasPatterns: List<Regex> = userAliases.map { alias ->
            Regex("(?:^| )${Regex.escape(alias)}(?= |$)")
        }
    }

    private data class CustomAllergenRule(
        val patterns: List<Regex>,
        val exclusions: List<Regex>,
    )

    private val customRuleCache = ConcurrentHashMap<String, CustomAllergenRule>()

    /**
     * Mevcut bir uyarı satırının olumsuz, ikame ya da yalnızca filtreleme
     * bildiren bir ifade içerip içermediğini tespit eder; böyle satırlar
     * deterministik uyarı enjeksiyonunu asla bastırmaz.
     */
    private val NEGATIVE_WARNING_REGEX = Regex(
        "(?:^| )(?:" +
            "icermez|icermemektedir|icermiyor|icermeyen" +
            "|bulunmaz|bulunmamaktadir|bulunmuyor|bulunmayan" +
            "|yok|yoktur|filtrelendi|filtrelenmistir" +
            "|kullanilmamistir|kullanilmadi|kullanilmaz|kullanilmiyor|kullanilmayan" +
            "|eklenmemistir|eklenmedi|eklenmez|eklenmiyor|eklenmeyen" +
            "|cikarildi|cikarilmistir|haric|haricinde|disinda|yerine|olmadan|degil|degildir" +
            "|arindirilmis|arindirilmistir" +
            "|free|without|filtered|no|none|neither|nor" +
            "|not contain|does not contain|doesn t contain|do not contain|don t contain" +
            "|omitted|omit|excluded|exclude|excluding" +
            "|replaced|replace|substituted|substitute|instead of" +
            "|not used|was not used|were not used|not added|not included|removed|absent|avoided|left out" +
            ")(?= |$)",
    )

    // ── Ortak kural yardımcıları ─────────────────────────────────────────────

    private const val TR_VOWELS = "aeiou"

    /**
     * Ünsüzle biten gövde veya çoğul (`-lar/-ler`) sonrası gelebilecek yığılan
     * Türkçe iyelik/hâl/vasıta ek dizisi (normalize edilmiş alfabe).
     *
     * Ünsüz sonrası doğrudan `y/s` kaynaştırma harfine izin verilmez; böylece
     * `sut` kökü `sutyen` ile, `kek` kökü `kekik`/`kekiği` ile eşleşmez.
     */
    private const val TR_CONSONANT_INFLECTION =
        "(?:" +
            "[iu](?:n(?:i|u|a|e|da|de|dan|den|in|un|daki|deki)|yl[ae]|l[ae])?" +
            "|(?:imiz|umuz|iniz|unuz|im|um|in|un)(?:[iuae]|in|un|d[ae]n?|l[ae]|d[ae]ki)?" +
            "|d[ae]ki|t[ae]ki|d[ae]n?|t[ae]n?|l[ae]|[ae]" +
            ")"

    /**
     * Ünlüyle biten gövde veya `-lı/-lu` yapım eki sonrası gelebilecek yığılan
     * Türkçe çoğul/iyelik/hâl/vasıta ek dizisi (`y/s/n` kaynaştırma harfleri dahil).
     *
     * Örnekler: `yumurtaya`, `yumurtasını`, `yumurtalarını`, `makarnasını`,
     * `sütlüsü`, `dondurmasını`.
     */
    private const val TR_VOWEL_INFLECTION =
        "(?:" +
            "s[iu](?:n(?:i|u|a|e|da|de|dan|den|in|un|daki|deki)|yl[ae]|l[ae])?" +
            "|y(?:i|u|a|e|la|le)" +
            "|n(?:in|un)" +
            "|(?:miz|muz|niz|nuz|[mn])(?:[iuae]|in|un|d[ae]n?|l[ae]|d[ae]ki)?" +
            "|l[ae]r(?:$TR_CONSONANT_INFLECTION)?" +
            "|d[ae]ki|d[ae]n?" +
            ")"

    /** Yalnız tam token veya çok kelimeli ifade eşleşmesi. */
    private fun exact(vararg terms: String): List<Regex> = terms.map { term ->
        Regex("(?:^| )${Regex.escape(term)}(?= |$)")
    }

    /**
     * Yığılan Türkçe yapım/çoğul/iyelik/hâl ekleri ile kaynaştırma harfli
     * (`y/s/n`) çekimlere izin veren, ancak `-siz/-suz` yokluk ekini reddeden
     * token sınırı örüntüsü.
     */
    private fun trWord(stem: String, softenedStem: String? = null): Regex {
        val stems = buildList {
            add(stem)
            if (softenedStem != null && softenedStem != stem) add(softenedStem)
        }
        return trWordFromStems(stems)
    }

    private fun trWordFromStems(stems: List<String>): Regex {
        val distinctStems = stems.distinct()
        val body = distinctStems.joinToString("|", transform = ::trStemPattern)
            .let { if (distinctStems.size == 1) it else "(?:$it)" }
        val base = distinctStems.joinToString("|", transform = Regex::escape)
            .let { if (distinctStems.size == 1) it else "(?:$it)" }
        return Regex("(?:^| )(?!(?:$base)(?:siz|suz))$body(?= |$)")
    }

    /**
     * Çok kelimeli Türkçe ifadelerde (`antep fıstığı`, `krem şanti`, `tere yağı` vb.)
     * son kelimeye yığılan Türkçe ekleri uygulayan ve `-siz/-suz` yokluk ekini
     * reddeden token sınırı örüntüsü.
     */
    private fun trMultiWord(prefix: String, stem: String, softenedStem: String? = null): Regex {
        val stems = buildList {
            add(stem)
            if (softenedStem != null && softenedStem != stem) add(softenedStem)
        }
        return trMultiWordFromStems(prefix, stems)
    }

    private fun trMultiWordFromStems(prefix: String, stems: List<String>): Regex {
        val distinctStems = stems.distinct()
        val escapedPrefix = Regex.escape(prefix)
        val body = distinctStems.joinToString("|", transform = ::trStemPattern)
            .let { if (distinctStems.size == 1) it else "(?:$it)" }
        val base = distinctStems.joinToString("|", transform = Regex::escape)
            .let { if (distinctStems.size == 1) it else "(?:$it)" }
        return Regex("(?:^| )$escapedPrefix (?!(?:$base)(?:siz|suz))$body(?= |$)")
    }

    private fun trStemPattern(stem: String): String {
        val escaped = Regex.escape(stem)
        val endsWithVowel = stem.isNotEmpty() && stem.last() in TR_VOWELS
        val suffix = if (endsWithVowel) {
            "(?:l[iu](?:$TR_VOWEL_INFLECTION)?|$TR_VOWEL_INFLECTION)?"
        } else {
            "(?:l[iu](?:$TR_VOWEL_INFLECTION)?|l[ae]r(?:$TR_CONSONANT_INFLECTION)?|$TR_CONSONANT_INFLECTION)?"
        }
        return "$escaped$suffix"
    }

    private fun enStemPattern(stem: String): String {
        val escaped = Regex.escape(stem)
        return if (stem.length >= 3 && stem.endsWith('y') && stem[stem.length - 2] !in TR_VOWELS) {
            "(?:$escaped(?:s)?|${Regex.escape(stem.dropLast(1))}ies)"
        } else {
            "$escaped(?:s|es)?"
        }
    }

    /**
     * Maskelenecek dışlama ifadeleri. Eşleşme aramasından önce tekil ifade parçası
     * içinde boşlukla değiştirilir ki `Antep fıstığı` içindeki `fıstığı` veya
     * `hindistan cevizi` içindeki `cevizi` yanlış pozitif üretmesin.
     */
    private fun exclusion(vararg patterns: String): List<Regex> = patterns.map { pattern ->
        Regex("(?:^| )$pattern(?= |$)")
    }

    // ── Kanonik TR/EN alerjen sözlüğü ───────────────────────────────────────

    private val PEANUT_PATTERNS: List<Regex> = listOf(
        trMultiWord("yer", "fistik", "fistig"),
        // Belirsiz yalın "fıstık" / "fıstıkları" hem yer fıstığı hem Antep fıstığı
        // kullanıcısı için uyarı üretir (ADR-0024).
        trWord("fistik", "fistig"),
        Regex("(?:^| )peanut(?:s|ty|butter)?(?= |$)"),
        Regex("(?:^| )arachis(?= |$)"),
        Regex("(?:^| )groundnut(?:s)?(?= |$)"),
    )

    private val PEANUT_EXCLUSIONS: List<Regex> = exclusion(
        "antep fistig[a-z]*",
        "antep fistik[a-z]*",
        "sam fistig[a-z]*",
        "sam fistik[a-z]*",
        "boz fistig[a-z]*",
        "boz fistik[a-z]*",
        "toz fistig[a-z]*",
        "toz fistik[a-z]*",
        "yesil fistig[a-z]*",
        "yesil fistik[a-z]*",
        "file fistig[a-z]*",
        "file fistik[a-z]*",
        "cam fistig[a-z]*",
        "cam fistik[a-z]*",
        "dolmalik fistig[a-z]*",
        "dolmalik fistik[a-z]*",
        "fistiksiz[a-z]*",
        "yer fistigi icermez",
        "peanut free",
        "peanuts free",
    )

    private val PISTACHIO_PATTERNS: List<Regex> = listOf(
        trMultiWord("antep", "fistik", "fistig"),
        trMultiWord("sam", "fistik", "fistig"),
        trMultiWord("boz", "fistik", "fistig"),
        trMultiWord("toz", "fistik", "fistig"),
        trMultiWord("yesil", "fistik", "fistig"),
        trMultiWord("file", "fistik", "fistig"),
        trMultiWord("fistik", "ic"),
        // Belirsiz yalın "fıstık" / "fıstıkları" yanlış negatif riskine karşı
        // Antep fıstığı kullanıcısını da uyarır (açık yer fıstığı dışlanır).
        trWord("fistik", "fistig"),
        Regex("(?:^| )pistachio(?:s)?(?= |$)"),
    )

    /** Açıkça yer fıstığı veya çam fıstığı olduğu bilinen ifadeler Antep fıstığında dışlanır. */
    private val PISTACHIO_EXCLUSIONS: List<Regex> = exclusion(
        "yer fistig[a-z]*",
        "yer fistik[a-z]*",
        // Antep/şam/boz/toz/yeşil/file önekiyle gelen fıstık ezmesi Antep fıstığıdır;
        // yalın "fıstık ezmesi" (peanut butter) dışlanır.
        "(?<!\\b(?:antep|sam|boz|toz|yesil|file) )fistik ezme[a-z]*",
        "cam fistig[a-z]*",
        "cam fistik[a-z]*",
        "dolmalik fistig[a-z]*",
        "dolmalik fistik[a-z]*",
        "fistiksiz[a-z]*",
        "antep fistigi icermez",
        "pistachio free",
    )

    private val HAZELNUT_PATTERNS: List<Regex> = listOf(
        trWord("findik", "findig"),
        Regex("(?:^| )hazelnut(?:s)?(?= |$)"),
        Regex("(?:^| )filbert(?:s)?(?= |$)"),
        Regex("(?:^| )pralin(?:e|es|li)?(?= |$)"),
    )

    private val WALNUT_PATTERNS: List<Regex> = listOf(
        trWord("ceviz"),
        Regex("(?:^| )walnut(?:s)?(?= |$)"),
    )

    private val WALNUT_EXCLUSIONS: List<Regex> = exclusion(
        "hindistan ceviz[a-z]*",
        "muskat ceviz[a-z]*",
        "cevizsiz[a-z]*",
        "walnut free",
    )

    private val ALMOND_PATTERNS: List<Regex> = listOf(
        trWord("badem"),
        trMultiWord("badem", "ezme"),
        Regex("(?:^| )almond(?:s)?(?= |$)"),
        Regex("(?:^| )marzipan(?= |$)"),
    )

    private val CASHEW_PATTERNS: List<Regex> = listOf(
        trWord("kaju"),
        Regex("(?:^| )cashew(?:s)?(?= |$)"),
    )

    private val PINE_NUT_PATTERNS: List<Regex> = listOf(
        trMultiWord("cam", "fistik", "fistig"),
        trMultiWord("dolmalik", "fistik", "fistig"),
        Regex("(?:^| )pine nut(?:s)?(?= |$)"),
        Regex("(?:^| )pinenut(?:s)?(?= |$)"),
    )

    private val PECAN_PATTERNS: List<Regex> = listOf(
        trWord("pikan"),
        Regex("(?:^| )pecan(?:s)?(?= |$)"),
    )

    private val MACADAMIA_PATTERNS: List<Regex> = listOf(
        trWord("makadamya"),
        Regex("(?:^| )macadamia(?:s)?(?= |$)"),
    )

    private val BRAZIL_NUT_PATTERNS: List<Regex> = listOf(
        trMultiWord("brezilya", "ceviz"),
        Regex("(?:^| )brazil nut(?:s)?(?= |$)"),
    )

    private val CHESTNUT_PATTERNS: List<Regex> = listOf(
        trWord("kestane"),
        Regex("(?:^| )chestnut(?:s)?(?= |$)"),
    )

    private val OTHER_TREE_NUT_PATTERNS: List<Regex> =
        PINE_NUT_PATTERNS +
            PECAN_PATTERNS +
            MACADAMIA_PATTERNS +
            BRAZIL_NUT_PATTERNS +
            CHESTNUT_PATTERNS

    private val TREE_NUT_PATTERNS: List<Regex> =
        PISTACHIO_PATTERNS +
            HAZELNUT_PATTERNS +
            WALNUT_PATTERNS +
            ALMOND_PATTERNS +
            CASHEW_PATTERNS +
            OTHER_TREE_NUT_PATTERNS

    private val COMMON_NUT_EXCLUSIONS: List<Regex> = exclusion(
        "hindistan ceviz[a-z]*",
        "muskat ceviz[a-z]*",
        "coconut[a-z]*",
        "nutmeg[a-z]*",
        "butternut[a-z]*",
        "donut[a-z]*",
        "doughnut[a-z]*",
        "nut free",
        "tree nut free",
    )

    /** Ağaç yemişleri yer fıstığını dışlar; `all_nuts` (`kuruyemiş`) ise dışlamaz. */
    private val TREE_NUT_EXCLUSIONS: List<Regex> =
        COMMON_NUT_EXCLUSIONS + exclusion(
            "yer fistig[a-z]*",
            "yer fistik[a-z]*",
            // Antep/şam/boz/toz/yeşil/file/çam/dolmalık önekiyle gelen fıstık ezmesi
            // ağaç yemişidir; yalnızca yalın "fıstık ezmesi" (peanut butter) dışlanır.
            "(?<!\\b(?:antep|sam|boz|toz|yesil|file|cam|dolmalik) )fistik ezme[a-z]*",
            "fistiksiz[a-z]*",
        )

    private val FISH_PATTERNS: List<Regex> = listOf(
        trWord("balik", "balig"),
        trWord("somon"),
        trWord("hamsi"),
        trWord("levrek", "levreg"),
        trWord("cipura"),
        trWord("cupra"),
        trWord("palamut", "palamud"),
        trWord("uskumru"),
        trWord("sardalya"),
        trWord("alabalik", "alabalig"),
        trWord("mezgit", "mezgid"),
        trWord("lufer"),
        trWord("istavrit", "istavrid"),
        trWord("ancuez"),
        trWord("havyar"),
        trMultiWord("ton", "balik", "balig"),
        Regex("(?:^| )fish(?:es)?(?= |$)"),
        Regex("(?:^| )salmon(?= |$)"),
        Regex("(?:^| )tuna(?= |$)"),
        Regex("(?:^| )sardine(?:s)?(?= |$)"),
        Regex("(?:^| )trout(?= |$)"),
        Regex("(?:^| )cod(?= |$)"),
        Regex("(?:^| )mackerel(?= |$)"),
        Regex("(?:^| )anchov(?:y|ies)(?= |$)"),
        Regex("(?:^| )herring(?= |$)"),
        Regex("(?:^| )tilapia(?= |$)"),
        Regex("(?:^| )halibut(?= |$)"),
        Regex("(?:^| )haddock(?= |$)"),
        Regex("(?:^| )worcestershire(?= |$)"),
        Regex("(?:^| )caviar(?= |$)"),
    )

    private val SHELLFISH_PATTERNS: List<Regex> = listOf(
        trWord("karides"),
        trWord("yengec"),
        trWord("istakoz"),
        trWord("kerevit", "kerevid"),
        trWord("midye"),
        trWord("istiridye"),
        trWord("kalamar"),
        trWord("ahtapot", "ahtapod"),
        trMultiWord("deniz", "tarak", "tarag"),
        Regex("(?:^| )shellfish(?= |$)"),
        Regex("(?:^| )crustacean(?:s)?(?= |$)"),
        Regex("(?:^| )shrimp(?:s)?(?= |$)"),
        Regex("(?:^| )prawn(?:s)?(?= |$)"),
        Regex("(?:^| )crab(?:s)?(?= |$)"),
        Regex("(?:^| )lobster(?:s)?(?= |$)"),
        Regex("(?:^| )crayfish(?= |$)"),
        Regex("(?:^| )crawfish(?= |$)"),
        Regex("(?:^| )mussel(?:s)?(?= |$)"),
        Regex("(?:^| )oyster(?:s)?(?= |$)"),
        Regex("(?:^| )squid(?= |$)"),
        Regex("(?:^| )calamari(?= |$)"),
        Regex("(?:^| )octopus(?= |$)"),
        Regex("(?:^| )clam(?:s)?(?= |$)"),
        Regex("(?:^| )scallop(?:s)?(?= |$)"),
    )

    private val MOLLUSC_PATTERNS: List<Regex> = listOf(
        trWord("midye"),
        trWord("istiridye"),
        trWord("kalamar"),
        trWord("ahtapot", "ahtapod"),
        trWord("salyangoz"),
        trMultiWord("deniz", "tarak", "tarag"),
        Regex("(?:^| )mollus[ck](?:s)?(?= |$)"),
        Regex("(?:^| )mussel(?:s)?(?= |$)"),
        Regex("(?:^| )oyster(?:s)?(?= |$)"),
        Regex("(?:^| )squid(?= |$)"),
        Regex("(?:^| )calamari(?= |$)"),
        Regex("(?:^| )octopus(?= |$)"),
        Regex("(?:^| )clam(?:s)?(?= |$)"),
        Regex("(?:^| )scallop(?:s)?(?= |$)"),
        Regex("(?:^| )snail(?:s)?(?= |$)"),
        Regex("(?:^| )escargot(?= |$)"),
    )

    private val GROUPS: List<AllergenGroup> = listOf(
        AllergenGroup(
            id = "peanut",
            userAliases = setOf(
                "yer fistigi",
                "yer fistik",
                "fistik",
                "fistik ezmesi",
                "peanut",
                "peanuts",
                "peanut butter",
                "arachis",
                "groundnut",
                "groundnuts",
            ),
            patterns = PEANUT_PATTERNS,
            exclusions = PEANUT_EXCLUSIONS,
        ),
        AllergenGroup(
            id = "pistachio",
            userAliases = setOf(
                "antep fistigi",
                "antep fistik",
                "sam fistigi",
                "sam fistik",
                "boz fistik",
                "boz fistigi",
                "toz fistik",
                "yesil fistik",
                "file fistik",
                "pistachio",
                "pistachios",
            ),
            patterns = PISTACHIO_PATTERNS,
            exclusions = PISTACHIO_EXCLUSIONS,
        ),
        AllergenGroup(
            id = "hazelnut",
            userAliases = setOf("findik", "hazelnut", "hazelnuts", "filbert", "filberts"),
            patterns = HAZELNUT_PATTERNS,
            exclusions = exclusion("findiksiz[a-z]*", "hazelnut free"),
        ),
        AllergenGroup(
            id = "walnut",
            userAliases = setOf("ceviz", "walnut", "walnuts"),
            patterns = WALNUT_PATTERNS,
            exclusions = WALNUT_EXCLUSIONS,
        ),
        AllergenGroup(
            id = "almond",
            userAliases = setOf("badem", "almond", "almonds"),
            patterns = ALMOND_PATTERNS,
            exclusions = exclusion("bademsiz[a-z]*", "almond free"),
        ),
        AllergenGroup(
            id = "cashew",
            userAliases = setOf("kaju", "cashew", "cashews"),
            patterns = CASHEW_PATTERNS,
            exclusions = exclusion("kajusuz[a-z]*", "cashew free"),
        ),
        AllergenGroup(
            id = "pine_nut",
            userAliases = setOf(
                "cam fistigi",
                "cam fistik",
                "dolmalik fistik",
                "dolmalik fistigi",
                "pine nut",
                "pine nuts",
                "pinenut",
                "pinenuts",
            ),
            patterns = PINE_NUT_PATTERNS,
            exclusions = exclusion("cam fistigi icermez", "pine nut free"),
        ),
        AllergenGroup(
            id = "brazil_nut",
            userAliases = setOf("brezilya cevizi", "brezilya ceviz", "brazil nut", "brazil nuts"),
            patterns = BRAZIL_NUT_PATTERNS,
            exclusions = exclusion("brazil nut free"),
        ),
        AllergenGroup(
            id = "pecan",
            userAliases = setOf("pikan", "pikan cevizi", "pecan", "pecans"),
            patterns = PECAN_PATTERNS,
            exclusions = exclusion("pikansiz[a-z]*", "pecan free"),
        ),
        AllergenGroup(
            id = "macadamia",
            userAliases = setOf("makadamya", "makadamya findigi", "macadamia", "macadamias"),
            patterns = MACADAMIA_PATTERNS,
            exclusions = exclusion("macadamia free"),
        ),
        AllergenGroup(
            id = "chestnut",
            userAliases = setOf("kestane", "chestnut", "chestnuts"),
            patterns = CHESTNUT_PATTERNS,
            exclusions = exclusion("kestanesiz[a-z]*", "chestnut free"),
        ),
        AllergenGroup(
            id = "coconut",
            userAliases = setOf("hindistan cevizi", "hindistan ceviz", "coconut", "coconuts"),
            patterns = listOf(
                trMultiWord("hindistan", "ceviz"),
                Regex("(?:^| )coconut(?:s)?(?= |$)"),
            ),
            exclusions = exclusion("coconut free"),
        ),
        AllergenGroup(
            id = "tree_nuts",
            userAliases = setOf(
                "agac yemisi",
                "agac yemisleri",
                "sert kabuklu yemis",
                "sert kabuklu yemisler",
                "kabuklu yemis",
                "kabuklu yemisler",
                "tree nut",
                "tree nuts",
            ),
            patterns = TREE_NUT_PATTERNS,
            exclusions = TREE_NUT_EXCLUSIONS,
        ),
        AllergenGroup(
            id = "all_nuts",
            userAliases = setOf(
                "kuruyemis",
                "kuruyemisler",
                "kuru yemis",
                "kuru yemisler",
                "nut",
                "nuts",
            ),
            patterns = TREE_NUT_PATTERNS + PEANUT_PATTERNS + exact("kuruyemis", "kuruyemisler", "nut", "nuts"),
            exclusions = COMMON_NUT_EXCLUSIONS + exclusion("fistiksiz[a-z]*", "peanut free", "peanuts free"),
        ),
        AllergenGroup(
            id = "milk",
            userAliases = setOf(
                "sut",
                "sut urunu",
                "sut urunleri",
                "laktoz",
                "milk",
                "dairy",
                "dairy products",
                "lactose",
                "casein",
                "kazein",
                "peynir",
                "tereyagi",
                "yogurt",
                "yoghurt",
                "krema",
                "kaymak",
                "ayran",
                "kefir",
                "labne",
                "kasar",
                "dondurma",
                "butter",
                "cheese",
                "cream",
                "whey",
            ),
            patterns = listOf(
                trWord("sut"),
                trWord("sutlac"),
                trWord("suttoz"),
                trMultiWord("sut", "toz"),
                trWord("dondurma"),
                trWord("muhallebi"),
                trMultiWord("krem", "santi"),
                trWord("kremsanti"),
                trWord("laktoz"),
                trWord("tereyag"),
                trMultiWord("tere", "yag"),
                trWord("peynir"),
                trWord("kasar"),
                trWord("yogurt", "yogurd"),
                trWord("krema"),
                trWord("kaymak", "kaymag"),
                trWord("ayran"),
                trWord("kefir"),
                trWord("labne"),
                trWord("kazein"),
                trWord("besamel"),
                trWord("tulum"),
                trWord("hellim"),
                trWord("parmesan"),
                trWord("mozzarella"),
                trWord("chedar"),
                trWord("cheddar"),
                trWord("ricotta"),
                trWord("mascarpone"),
                Regex("(?:^| )lor(?:u(?:nu|na|nda|ndan|yla)?|un|lu|la|dan|da)?(?= |$)"),
                Regex("(?:^| )milk(?:s|y)?(?= |$)"),
                Regex("(?:^| )milk powder(?= |$)"),
                Regex("(?:^| )ice cream(?:s)?(?= |$)"),
                Regex("(?:^| )whipped cream(?= |$)"),
                Regex("(?:^| )clotted cream(?= |$)"),
                Regex("(?:^| )custard(?:s)?(?= |$)"),
                Regex("(?:^| )dairy(?= |$)"),
                Regex("(?:^| )lactose(?= |$)"),
                Regex("(?:^| )butter(?:s|y|milk)?(?= |$)"),
                Regex("(?:^| )cheese(?:s|y)?(?= |$)"),
                Regex("(?:^| )yogurt(?:s)?(?= |$)"),
                Regex("(?:^| )yoghurt(?:s)?(?= |$)"),
                Regex("(?:^| )cream(?:s|y)?(?= |$)"),
                Regex("(?:^| )whey(?= |$)"),
                Regex("(?:^| )casein(?= |$)"),
                Regex("(?:^| )ghee(?= |$)"),
                Regex("(?:^| )feta(?= |$)"),
                Regex("(?:^| )bechamel(?= |$)"),
                Regex("(?:^| )paneer(?= |$)"),
                Regex("(?:^| )kefir(?= |$)"),
            ),
            // Belirtisiz isim tamlamalarında iyelik eki (`sütü`, `kreması`, `yoğurdu`,
            // `peyniri`) zorunlu tutulur; böylece yalın "yulaf süt" gibi ayrılmış
            // malzemeler yanlışlıkla maskelenmez.
            exclusions = exclusion(
                "badem sut(?:u[a-z]*|ler[a-z]*)",
                "hindistan cevizi sut(?:u[a-z]*|ler[a-z]*)",
                "yulaf sut(?:u[a-z]*|ler[a-z]*)",
                "soya sut(?:u[a-z]*|ler[a-z]*)",
                "pirinc sut(?:u[a-z]*|ler[a-z]*)",
                "kaju sut(?:u[a-z]*|ler[a-z]*)",
                "findik sut(?:u[a-z]*|ler[a-z]*)",
                "bitkisel sut[a-z]*",
                "vegan sut[a-z]*",
                "vegan dondurma[a-z]*",
                "sutsuz dondurma[a-z]*",
                "vegan muhallebi[a-z]*",
                "vegan sutlac[a-z]*",
                "vegan krem santi[a-z]*",
                "vegan ice cream[a-z]*",
                "dairy free ice cream[a-z]*",
                "coconut ice cream[a-z]*",
                "oat ice cream[a-z]*",
                "almond milk[a-z]*",
                "coconut milk[a-z]*",
                "oat milk[a-z]*",
                "soy milk[a-z]*",
                "rice milk[a-z]*",
                "cashew milk[a-z]*",
                "hemp milk[a-z]*",
                "pea milk[a-z]*",
                "plant milk[a-z]*",
                "peanut butter[a-z]*",
                "almond butter[a-z]*",
                "cashew butter[a-z]*",
                "hazelnut butter[a-z]*",
                "sunflower butter[a-z]*",
                "cocoa butter[a-z]*",
                "shea butter[a-z]*",
                "apple butter[a-z]*",
                "pumpkin butter[a-z]*",
                "vegan butter[a-z]*",
                "plant butter[a-z]*",
                "coconut cream[a-z]*",
                "oat cream[a-z]*",
                "soy cream[a-z]*",
                "vegan cream[a-z]*",
                "cream of tartar",
                "hindistan cevizi krema(?:s[a-z]+|lar[a-z]*)",
                "badem krema(?:s[a-z]+|lar[a-z]*)",
                "fistik krema(?:s[a-z]+|lar[a-z]*)",
                "findik krema(?:s[a-z]+|lar[a-z]*)",
                "vegan krema[a-z]*",
                "vegan peynir[a-z]*",
                "bitkisel peynir[a-z]*",
                "soya peynir(?:i[a-z]*|ler[a-z]*)",
                "vegan yogurt[a-z]*",
                "vegan yogurd[a-z]*",
                "hindistan cevizi yogurd[a-z]+",
                "badem yogurd[a-z]+",
                "soya yogurd[a-z]+",
                "yulaf yogurd[a-z]+",
                "coconut yogurt[a-z]*",
                "almond yogurt[a-z]*",
                "soy yogurt[a-z]*",
                "oat yogurt[a-z]*",
                "sutsuz[a-z]*",
                "milk free",
                "dairy free",
                "butternut[a-z]*",
            ),
        ),
        AllergenGroup(
            id = "egg",
            userAliases = setOf("yumurta", "egg", "eggs", "mayonez", "mayonnaise", "mayo", "omlet", "omelet", "omelette"),
            patterns = listOf(
                trWord("yumurta"),
                trWord("mayonez"),
                trWord("omlet"),
                // Hamur bezesi ("8 bezeye ayırın") ve kumaş bez ("temiz bir beze sarın")
                // yanlış pozitiflerini önlemek için `beze` yalnız tatlı/meringue bağlamında eşlenir.
                trMultiWord("yumurta aki", "beze"),
                trMultiWord("beze", "tatli"),
                trMultiWord("beze", "kurabiye"),
                trMultiWord("beze", "pasta"),
                trMultiWord("mini", "beze"),
                trMultiWord("renkli", "beze"),
                trWord("mereng"),
                trWord("albumin"),
                Regex("(?:^| )egg(?:s|white|whites|yolk|yolks)?(?= |$)"),
                Regex("(?:^| )mayonnaise(?= |$)"),
                Regex("(?:^| )mayo(?= |$)"),
                Regex("(?:^| )omelet(?:te|s|tes)?(?= |$)"),
                Regex("(?:^| )meringue(?:s)?(?= |$)"),
                Regex("(?:^| )aioli(?= |$)"),
            ),
            exclusions = exclusion(
                "yumurtasiz[a-z]*",
                "egg free",
                "eggless",
                "vegan mayonez",
                "vegan mayonnaise",
                "vegan mayo",
            ),
        ),
        AllergenGroup(
            id = "gluten",
            userAliases = setOf(
                "gluten",
                "bugday",
                "colyak",
                "wheat",
                "celiac",
                "coeliac",
                "arpa",
                "cavdar",
                "un",
                "ekmek",
                "makarna",
                "irmik",
                "bulgur",
                "galeta",
                "kek",
                "kurabiye",
                "borek",
                "yufka",
                "flour",
                "bread",
                "pasta",
                "barley",
                "rye",
            ),
            patterns = listOf(
                trWord("gluten"),
                trWord("bugday"),
                // Kısa 2 harfli `un` için yalnız arka ünlü uyumlu isim çekimleri,
                // 1./2. çoğul iyelik (`unumuz`, `ununuz`) ve `unla-` fiil çekimleri:
                // `uzun`, `tuzunu`, `unutma`, `unutmayın`, `unvan`, `ünite` eşleşmez.
                Regex(
                    "(?:^| )un(?:" +
                        "lu(?:su(?:nu|na|nda|ndan|yla)?|lar(?:i(?:ni|na|nda|ndan|yla)?)?|y[au]|dan|da)?" +
                        "|la(?:y[a-z]+|n[a-z]+|d[a-z]+|m[a-z]+|r(?:i(?:ni|na|nda|ndan|yla)?|a|da|dan|la)?)?" +
                        "|u(?:muz|nuz)(?:u|a|da|dan|la)?" +
                        "|u(?:nu|na|nda|ndan|yla|la)?" +
                        "|un(?:u|a|da|dan|la)?" +
                        "|um(?:u|a|da|dan|la)?" +
                        "|a|da|dan|la" +
                        ")?(?= |$)",
                ),
                trWord("galeta"),
                trWord("ekmek", "ekmeg"),
                trWord("kek"),
                trWord("kurabiye"),
                trWord("simit", "simid"),
                trWord("pogaca"),
                trWord("kadayif"),
                trWord("makarna"),
                trWord("eriste"),
                trWord("sehriye"),
                trWord("bulgur"),
                trWord("irmik", "irmig"),
                trWord("kuskus"),
                trWord("arpa"),
                trWord("cavdar"),
                trWord("yufka"),
                trWord("lavas"),
                trWord("pide"),
                trWord("borek", "boreg"),
                trWord("tarhana"),
                trWord("spagetti"),
                trWord("lazanya"),
                Regex("(?:^| )wheat(?:s)?(?= |$)"),
                Regex("(?:^| )flour(?:s)?(?= |$)"),
                Regex("(?:^| )bread(?:s|crumb|crumbs)?(?= |$)"),
                Regex("(?:^| )cake(?:s)?(?= |$)"),
                Regex("(?:^| )cookie(?:s)?(?= |$)"),
                Regex("(?:^| )pastr(?:y|ies)(?= |$)"),
                Regex("(?:^| )bagel(?:s)?(?= |$)"),
                Regex("(?:^| )croissant(?:s)?(?= |$)"),
                Regex("(?:^| )biscuit(?:s)?(?= |$)"),
                Regex("(?:^| )pasta(?:s)?(?= |$)"),
                Regex("(?:^| )noodle(?:s)?(?= |$)"),
                Regex("(?:^| )spaghetti(?= |$)"),
                Regex("(?:^| )macaroni(?= |$)"),
                Regex("(?:^| )lasagn[ae](?= |$)"),
                Regex("(?:^| )couscous(?= |$)"),
                Regex("(?:^| )semolina(?= |$)"),
                Regex("(?:^| )barley(?= |$)"),
                Regex("(?:^| )rye(?= |$)"),
                Regex("(?:^| )spelt(?= |$)"),
                Regex("(?:^| )farro(?= |$)"),
                Regex("(?:^| )seitan(?= |$)"),
                Regex("(?:^| )malt(?:ed|s)?(?= |$)"),
                Regex("(?:^| )panko(?= |$)"),
                Regex("(?:^| )cracker(?:s)?(?= |$)"),
                Regex("(?:^| )tortilla(?:s)?(?= |$)"),
                Regex("(?:^| )pita(?:s)?(?= |$)"),
            ),
            // Türkçe buğdaysız un tamlamalarında iyelik eki (`unu`, `ununu`, `unları`)
            // zorunludur; böylece yalın "patates un" ifadesi yanlışlıkla maskelenmez.
            exclusions = exclusion(
                "karabugday[a-z]*",
                "kara bugday[a-z]*",
                "buckwheat[a-z]*",
                "misir un(?:u[a-z]*|lar[a-z]*)",
                "pirinc un(?:u[a-z]*|lar[a-z]*)",
                "badem un(?:u[a-z]*|lar[a-z]*)",
                "nohut un(?:u[a-z]*|lar[a-z]*)",
                "hindistan cevizi un(?:u[a-z]*|lar[a-z]*)",
                "yulaf un(?:u[a-z]*|lar[a-z]*)",
                "patates un(?:u[a-z]*|lar[a-z]*)",
                "tapiyoka un(?:u[a-z]*|lar[a-z]*)",
                "kestane un(?:u[a-z]*|lar[a-z]*)",
                "findik un(?:u[a-z]*|lar[a-z]*)",
                "mercimek un(?:u[a-z]*|lar[a-z]*)",
                "glutensiz un[a-z]*",
                "glutensiz ekmek[a-z]*",
                "glutensiz makarna[a-z]*",
                "glutensiz kek[a-z]*",
                "glutensiz kurabiye[a-z]*",
                "glutensiz pogaca[a-z]*",
                "glutensiz borek[a-z]*",
                "glutensiz simit[a-z]*",
                "glutensiz simid[a-z]*",
                "glutensiz yufka[a-z]*",
                "glutensiz kadayif[a-z]*",
                "glutensiz galeta[a-z]*",
                "glutensiz[a-z]*",
                "unsuz[a-z]*",
                "corn flour[a-z]*",
                "cornflour[a-z]*",
                "rice flour[a-z]*",
                "almond flour[a-z]*",
                "chickpea flour[a-z]*",
                "coconut flour[a-z]*",
                "oat flour[a-z]*",
                "potato flour[a-z]*",
                "tapioca flour[a-z]*",
                "cassava flour[a-z]*",
                "sorghum flour[a-z]*",
                "millet flour[a-z]*",
                "quinoa flour[a-z]*",
                "rice cake[a-z]*",
                "gluten free flour[a-z]*",
                "gluten free bread[a-z]*",
                "gluten free pasta[a-z]*",
                "gluten free cake[a-z]*",
                "gluten free cookie[a-z]*",
                "gluten free pastr[a-z]*",
                "gluten free",
                "wheat free",
                "flourless",
                "rice noodle[a-z]*",
            ),
        ),
        AllergenGroup(
            id = "soy",
            userAliases = setOf(
                "soya",
                "soya fasulyesi",
                "soy",
                "soya bean",
                "soybean",
                "soybeans",
                "tofu",
                "edamame",
                "tempeh",
                "miso",
                "tamari",
                "teriyaki",
            ),
            patterns = listOf(
                trWord("soya"),
                // `soy` yalnızca tam kelime: Türkçe `soyun` / `soymak` / `soyulmuş` fiillerini yakalamaz.
                Regex("(?:^| )soy(?:bean|beans|milk)?(?= |$)"),
                trWord("tofu"),
                trWord("edamame"),
                trWord("tempeh"),
                trWord("miso"),
                trWord("tamari"),
                trWord("teriyaki"),
            ),
            exclusions = exclusion("soyasiz[a-z]*", "soy free"),
        ),
        AllergenGroup(
            id = "sesame",
            userAliases = setOf("susam", "tahin", "sesame", "sesame seeds", "tahini", "humus", "hummus"),
            patterns = listOf(
                trWord("susam"),
                trWord("tahin"),
                // İrmik/un helvası tahin veya susam içermez; helva yalnız susam/tahin
                // bağlamında eşlenir.
                trMultiWord("tahin", "helva"),
                trMultiWord("tahinli", "helva"),
                trMultiWord("susam", "helva"),
                trMultiWord("susamli", "helva"),
                trMultiWord("yaz", "helva"),
                trWord("humus"),
                Regex("(?:^| )sesame(?:s)?(?= |$)"),
                Regex("(?:^| )tahini(?= |$)"),
                Regex("(?:^| )halvah?(?= |$)"),
                Regex("(?:^| )hummus(?= |$)"),
            ),
            exclusions = exclusion(
                "susamsiz[a-z]*",
                "tahinsiz[a-z]*",
                "sesame free",
                "semolina halvah?",
                "flour halvah?",
                "carrot halvah?",
            ),
        ),
        AllergenGroup(
            id = "fish",
            userAliases = setOf(
                "balik",
                "fish",
                "somon",
                "hamsi",
                "levrek",
                "cipura",
                "cupra",
                "palamut",
                "uskumru",
                "sardalya",
                "alabalik",
                "mezgit",
                "lufer",
                "istavrit",
                "ton baligi",
                "salmon",
                "tuna",
                "sardine",
                "sardines",
                "trout",
                "cod",
                "mackerel",
                "anchovy",
                "anchovies",
            ),
            patterns = FISH_PATTERNS,
            exclusions = exclusion("baliksiz[a-z]*", "fish free", "shellfish", "crayfish", "crawfish"),
        ),
        AllergenGroup(
            id = "shellfish",
            userAliases = setOf(
                "kabuklu deniz urunu",
                "kabuklu deniz urunleri",
                "karides",
                "yengec",
                "istakoz",
                "kerevit",
                "shellfish",
                "crustacean",
                "crustaceans",
                "shrimp",
                "prawn",
                "prawns",
                "crab",
                "crabs",
                "lobster",
                "lobsters",
                "crayfish",
            ),
            patterns = SHELLFISH_PATTERNS,
            exclusions = exclusion("shellfish free"),
        ),
        AllergenGroup(
            id = "seafood",
            userAliases = setOf(
                "deniz urunu",
                "deniz urunleri",
                "seafood",
                "seafoods",
            ),
            patterns = FISH_PATTERNS + SHELLFISH_PATTERNS + MOLLUSC_PATTERNS + listOf(
                trMultiWord("deniz", "urun"),
                Regex("(?:^| )seafood(?:s)?(?= |$)"),
            ),
            exclusions = exclusion("baliksiz[a-z]*", "fish free", "shellfish free", "seafood free"),
        ),
        AllergenGroup(
            id = "mollusc",
            userAliases = setOf(
                "yumusakca",
                "yumusakcalar",
                "midye",
                "istiridye",
                "kalamar",
                "ahtapot",
                "salyangoz",
                "deniz taragi",
                "mollusc",
                "molluscs",
                "mollusk",
                "mollusks",
                "mussel",
                "mussels",
                "oyster",
                "oysters",
                "squid",
                "calamari",
                "octopus",
                "clam",
                "clams",
                "scallop",
                "scallops",
            ),
            patterns = MOLLUSC_PATTERNS,
        ),
        AllergenGroup(
            id = "mustard",
            userAliases = setOf("hardal", "mustard", "dijon"),
            patterns = listOf(
                trWord("hardal"),
                Regex("(?:^| )mustard(?:s)?(?= |$)"),
                Regex("(?:^| )dijon(?= |$)"),
            ),
            exclusions = exclusion("hardalsiz[a-z]*", "mustard free"),
        ),
        AllergenGroup(
            id = "celery",
            userAliases = setOf("kereviz", "celery", "celeriac"),
            patterns = listOf(
                trWord("kereviz"),
                Regex("(?:^| )celery(?= |$)"),
                Regex("(?:^| )celeriac(?= |$)"),
            ),
            exclusions = exclusion("kerevizsiz[a-z]*", "celery free"),
        ),
        AllergenGroup(
            id = "lupin",
            userAliases = setOf("aci bakla", "termiye", "lupen", "lupin", "lupine", "lupini"),
            patterns = listOf(
                trMultiWord("aci", "bakla"),
                trWord("termiye"),
                trWord("lupen"),
                Regex("(?:^| )lupin(?:e|i|s)?(?= |$)"),
            ),
        ),
        AllergenGroup(
            id = "sulfite",
            userAliases = setOf(
                "sulfit",
                "sulfitler",
                "kukurt dioksit",
                "metabisulfit",
                "sulfite",
                "sulfites",
                "sulphite",
                "sulphites",
                "sulfur dioxide",
                "sulphur dioxide",
            ),
            patterns = listOf(
                trWord("sulfit"),
                trWord("metabisulfit"),
                Regex("(?:^| )kukurt dioksit(?= |$)"),
                Regex("(?:^| )sul(?:f|ph)ite(?:s)?(?= |$)"),
                Regex("(?:^| )sul(?:f|ph)ur dioxide(?= |$)"),
                Regex("(?:^| )metabisul(?:f|ph)ite(?:s)?(?= |$)"),
            ),
            exclusions = exclusion("sulfitsiz[a-z]*", "sulfite free", "sulphite free"),
        ),
    )

    private val ALIAS_TO_GROUP: Map<String, AllergenGroup> = buildMap {
        for (group in GROUPS) {
            for (alias in group.userAliases) {
                put(alias, group)
            }
        }
    }

    /**
     * Metni Türkçe kurallarına (`Locale.forLanguageTag("tr")`) uygun biçimde
     * küçük harfe çevirir, aksanları kaldırır, `ı -> i` dönüşümünü yapar ve
     * alfanümerik olmayan karakterleri tek boşlukla sadeleştirir.
     */
    fun normalize(text: String): String {
        if (text.isBlank()) return ""
        val lowered = text.lowercase(TURKISH_LOCALE)
        val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
        val stripped = buildString(decomposed.length) {
            for (ch in decomposed) {
                when {
                    Character.getType(ch) == Character.NON_SPACING_MARK.toInt() -> Unit
                    ch == '\u0131' -> append('i')
                    else -> append(ch)
                }
            }
        }
        return NON_ALNUM_REGEX.replace(stripped, " ").trim()
    }

    /**
     * Ham metni noktalama (`,`, `;`, `.`, `/` vb.) ve bağlaç (`ve`, `veya`, `ile`,
     * `and`, `or`, `with`) sınırlarından bölerek tekil normalize edilmiş ifade
     * parçaları döndürür.
     *
     * Dışlama maskeleri yalnız bu parçaların her biri içinde uygulanır; böylece
     * `"patates, un ve tuz"` gibi sıralı malzemeler yanlışlıkla `"patates unu"`
     * maskesiyle silinmez (ADR-0024).
     */
    fun normalizeToClauses(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return buildList {
            for (segment in CLAUSE_PUNCTUATION_REGEX.split(text)) {
                val normalized = normalize(segment)
                if (normalized.isEmpty()) continue
                for (clause in CLAUSE_CONJUNCTION_REGEX.split(normalized)) {
                    val trimmed = clause.trim()
                    if (trimmed.isNotEmpty()) add(trimmed)
                }
            }
        }
    }

    /**
     * Tarifin başlık, açıklama, malzeme, adım ve isteğe bağlı ek metinlerini
     * (ör. kişiselleştirilmiş başlık veya kişisel not) kullanıcının alerjenleriyle
     * karşılaştırır ve her eşleşen alerjen için tek bir [AllergenMatch] döndürür.
     */
    fun findMatches(
        allergens: List<String>,
        title: String,
        ingredients: List<String>,
        steps: List<String>,
        description: String = "",
        extraTexts: List<String> = emptyList(),
    ): List<AllergenMatch> {
        if (allergens.isEmpty()) return emptyList()

        val clauses = buildList {
            addAll(normalizeToClauses(title))
            addAll(normalizeToClauses(description))
            for (ingredient in ingredients) {
                addAll(normalizeToClauses(ingredient))
            }
            for (step in steps) {
                addAll(normalizeToClauses(step))
            }
            for (extra in extraTexts) {
                addAll(normalizeToClauses(extra))
            }
        }
        return findMatchesInClauses(allergens, clauses)
    }

    /**
     * Önceden [normalizeToClauses] ile hazırlanmış ifade parçaları üzerinde
     * deterministik alerjen taraması yapar. Değişmeyen alanların tekrar tekrar
     * normalize edilmesini önlemek için (ör. içe aktarma önizlemesi satır
     * düzenleme akışı) doğrudan kullanılabilir.
     */
    fun findMatchesInClauses(
        allergens: List<String>,
        clauses: List<String>,
    ): List<AllergenMatch> {
        if (allergens.isEmpty() || clauses.isEmpty()) return emptyList()

        val matches = mutableListOf<AllergenMatch>()
        val seenKeys = mutableSetOf<String>()

        for (rawAllergen in allergens) {
            val trimmed = rawAllergen.trim()
            val normalizedAllergen = normalize(trimmed)
            if (normalizedAllergen.isEmpty() || !seenKeys.add(normalizedAllergen)) continue

            val group = resolveGroup(normalizedAllergen)
            val matchedTerm = if (group != null) {
                findFirstMatch(clauses, group.patterns, group.exclusions)
            } else {
                val customRule = getOrBuildCustomRule(normalizedAllergen)
                findFirstMatch(clauses, customRule.patterns, customRule.exclusions)
            }

            if (matchedTerm != null) {
                matches += AllergenMatch(
                    userAllergen = trimmed,
                    matchedTerm = matchedTerm,
                    groupId = group?.id,
                )
            }
        }

        return matches
    }

    /**
     * Verilen kullanıcı alerjeninin (veya eş anlamlı grubunun) mevcut [warnings]
     * listesinde modelden gelen olumlu bir uyarı satırıyla zaten kapsanıp
     * kapsanmadığını döndürür.
     *
     * Olumsuz, ikame ya da yalnızca filtreleme bildiren satırlar (*"içermez"*,
     * *"kullanılmamıştır"*, *"filtrelendi"*, *"free"*, *"omitted"*) ile
     * [formatDeterministicWarning] tarafından üretilen deterministik uyarılar
     * kapsama sayılmaz; böylece bir grubun deterministik uyarısı başka bir
     * grubun eşleşmesini veya hatırlatmasını asla düşürmez (ADR-0024).
     */
    fun isCoveredByWarnings(allergen: String, warnings: List<String>): Boolean {
        val normalizedAllergen = normalize(allergen)
        if (normalizedAllergen.isEmpty()) return false
        return warnings.any { warning ->
            val normalizedWarning = normalize(warning)
            normalizedWarning.isNotEmpty() &&
                !isNormalizedDeterministicWarning(normalizedWarning) &&
                !NEGATIVE_WARNING_REGEX.containsMatchIn(normalizedWarning) &&
                clausesCoverAllergen(normalizeToClauses(warning), normalizedAllergen)
        }
    }

    /**
     * Eşleşen bir alerjen (veya aynı gruptaki alerjenler) için istek diline uygun
     * deterministik uyarı cümlesi üretir.
     */
    fun formatDeterministicWarning(allergen: String, language: String): String {
        val cleanAllergen = allergen.trim()
        return if (language.lowercase(Locale.ROOT).startsWith("tr")) {
            "Otomatik kontrol: Bu tarif '$cleanAllergen' içerebilir. Malzemeleri ve ürün etiketlerini kontrol edin."
        } else {
            "Automatic check: This recipe may contain '$cleanAllergen'. Please verify ingredients and product labels."
        }
    }

    /**
     * Mevcut (ör. modelden gelen) uyarıları koruyarak eşleşen alerjenler için
     * deterministik uyarı satırları ekler.
     *
     * - Aynı kanonik gruba düşen birden fazla kullanıcı alerjeni (ör. `"arpa"` ve
     *   `"buğday"` ya da `"peynir"` ve `"tereyağı"`) tek bir grup uyarısında
     *   **tamamı anılarak** birleştirilir; hiçbir eşleşen alerjen düşürülmez.
     * - Yalnız modelden gelen mevcut olumlu uyarılar kapsama sayılır; deterministik
     *   uyarılar (gerek mevcut gerek bu çağrıda üretilen) kapsama hesabına girmez,
     *   böylece bir grubun uyarısı başka bir grubun eşleşmesini asla bastırmaz.
     * - Olumsuz/ikame/filtreleme beyanları (*"kullanılmamıştır"*, *"içermez"*,
     *   *"omitted"*, *"filtrelendi"*) deterministik uyarıyı asla bastırmaz ve
     *   deterministik uyarı bu çelişkili satırların **üstünde** yer alır.
     */
    fun mergeWarnings(
        existingWarnings: List<String>,
        matches: List<AllergenMatch>,
        language: String,
    ): List<String> {
        val positiveExisting = mutableListOf<String>()
        val negativeExisting = mutableListOf<String>()
        val seenNormalized = mutableSetOf<String>()
        val positiveClauses = mutableListOf<List<String>>()

        for (warning in existingWarnings) {
            val trimmed = warning.trim()
            if (trimmed.isEmpty()) continue
            val normalized = normalize(trimmed)
            if (!seenNormalized.add(normalized)) continue
            if (NEGATIVE_WARNING_REGEX.containsMatchIn(normalized)) {
                negativeExisting += trimmed
            } else {
                positiveExisting += trimmed
                // Yalnız modelden gelen olumlu uyarılar kapsama sayılır; önceki
                // turdan kalan deterministik uyarılar başka grupları bastıramaz.
                if (!isNormalizedDeterministicWarning(normalized)) {
                    positiveClauses += normalizeToClauses(trimmed)
                }
            }
        }

        val groupedMatches = LinkedHashMap<String, MutableList<String>>()
        val groupedSeen = HashMap<String, MutableSet<String>>()
        for (match in matches) {
            val trimmedAllergen = match.userAllergen.trim()
            val normalizedAllergen = normalize(trimmedAllergen)
            if (normalizedAllergen.isEmpty()) continue
            val groupId = match.groupId ?: resolveGroup(normalizedAllergen)?.id
            val dedupKey = if (groupId != null) {
                "group:$groupId"
            } else {
                "custom:${stripAllergenNoiseSuffixes(normalizedAllergen)}"
            }
            val seenInGroup = groupedSeen.getOrPut(dedupKey) { mutableSetOf() }
            if (seenInGroup.add(normalizedAllergen)) {
                groupedMatches.getOrPut(dedupKey) { mutableListOf() }.add(trimmedAllergen)
            }
        }

        val addedDeterministic = mutableListOf<String>()
        for ((_, groupAllergens) in groupedMatches) {
            val uncoveredAllergens = groupAllergens.filterNot { allergen ->
                val normalizedAllergen = normalize(allergen)
                positiveClauses.any { clausesCoverAllergen(it, normalizedAllergen) }
            }
            if (uncoveredAllergens.isEmpty()) continue

            val combinedLabel = uncoveredAllergens.joinToString(", ")
            val deterministic = formatDeterministicWarning(combinedLabel, language)
            val normalizedDeterministic = normalize(deterministic)
            if (seenNormalized.add(normalizedDeterministic)) {
                addedDeterministic += deterministic
            }
        }

        return positiveExisting + addedDeterministic + negativeExisting
    }

    private fun isNormalizedDeterministicWarning(normalizedWarning: String): Boolean =
        normalizedWarning == DETERMINISTIC_PREFIX_TR ||
            normalizedWarning.startsWith("$DETERMINISTIC_PREFIX_TR ") ||
            normalizedWarning == DETERMINISTIC_PREFIX_EN ||
            normalizedWarning.startsWith("$DETERMINISTIC_PREFIX_EN ")

    private fun clausesCoverAllergen(clauses: List<String>, normalizedAllergen: String): Boolean {
        if (clauses.isEmpty()) return false
        val group = resolveGroup(normalizedAllergen)
        if (group != null) {
            return clauses.any { clause ->
                val sanitized = maskExclusions(clause, group.exclusions)
                sanitized.isNotEmpty() && (
                    group.patterns.any { it.containsMatchIn(sanitized) } ||
                        group.aliasPatterns.any { it.containsMatchIn(sanitized) }
                    )
            }
        }
        val customRule = getOrBuildCustomRule(normalizedAllergen)
        return clauses.any { clause ->
            val sanitized = maskExclusions(clause, customRule.exclusions)
            sanitized.isNotEmpty() && customRule.patterns.any { it.containsMatchIn(sanitized) }
        }
    }

    private fun stripAllergenNoiseSuffixes(normalizedAllergen: String): String {
        var stripped = normalizedAllergen
        var changed = true
        while (changed) {
            changed = false
            for (suffix in USER_ALLERGEN_NOISE_SUFFIXES) {
                if (stripped.endsWith(suffix)) {
                    val candidate = stripped.removeSuffix(suffix).trim()
                    if (candidate.isNotEmpty()) {
                        stripped = candidate
                        changed = true
                    }
                }
            }
        }
        return stripped
    }

    private fun resolveGroup(normalizedAllergen: String): AllergenGroup? {
        ALIAS_TO_GROUP[normalizedAllergen]?.let { return it }
        return ALIAS_TO_GROUP[stripAllergenNoiseSuffixes(normalizedAllergen)]
    }

    private fun getOrBuildCustomRule(normalizedAllergen: String): CustomAllergenRule {
        val lookupKey = stripAllergenNoiseSuffixes(normalizedAllergen)
        customRuleCache[lookupKey]?.let { return it }
        val built = buildCustomRule(lookupKey)
        if (customRuleCache.size >= MAX_CUSTOM_CACHE_SIZE) {
            customRuleCache.clear()
        }
        customRuleCache.putIfAbsent(lookupKey, built)
        return built
    }

    private fun buildCustomRule(normalizedAllergen: String): CustomAllergenRule {
        val lastSpace = normalizedAllergen.lastIndexOf(' ')
        if (lastSpace < 0) {
            val patterns = if (normalizedAllergen.length < 3) {
                exact(normalizedAllergen)
            } else {
                val stems = buildTurkishStems(normalizedAllergen)
                listOf(
                    trWordFromStems(stems),
                    Regex("(?:^| )${enStemPattern(normalizedAllergen)}(?= |$)"),
                )
            }
            val exclusions = exclusion(
                "${Regex.escape(normalizedAllergen)}siz[a-z]*",
                "${Regex.escape(normalizedAllergen)}suz[a-z]*",
                "${Regex.escape(normalizedAllergen)} free",
            )
            return CustomAllergenRule(patterns = patterns, exclusions = exclusions)
        }

        val prefix = normalizedAllergen.substring(0, lastSpace)
        val lastWord = normalizedAllergen.substring(lastSpace + 1)
        val patterns = if (lastWord.length < 3) {
            exact(normalizedAllergen)
        } else {
            val stems = buildMultiWordLastStems(lastWord)
            listOf(
                trMultiWordFromStems(prefix, stems),
                Regex("(?:^| )${Regex.escape(prefix)} ${enStemPattern(lastWord)}(?= |$)"),
            )
        }
        val exclusions = exclusion("${Regex.escape(normalizedAllergen)} free")
        return CustomAllergenRule(patterns = patterns, exclusions = exclusions)
    }

    private fun buildTurkishStems(word: String): List<String> = buildList {
        add(word)
        if (word.length >= 3) {
            when (word.last()) {
                'k' -> add(word.dropLast(1) + 'g')
                'p' -> add(word.dropLast(1) + 'b')
                't' -> add(word.dropLast(1) + 'd')
            }
        }
    }

    /**
     * Çok kelimeli Türkçe isim tamlamalarının son kelimesi iyelik ekiyle girilmiş
     * olabilir (`çam fıstığı`, `hindistan cevizi`, `nar ekşisi`). Hem girilen biçimi
     * hem ek düşürülmüş/sertleşmiş kökleri üreterek çekimli kullanımları yakalar.
     */
    private fun buildMultiWordLastStems(lastWord: String): List<String> = buildList {
        addAll(buildTurkishStems(lastWord))
        if (lastWord.length >= 4 && (lastWord.endsWith('i') || lastWord.endsWith('u'))) {
            val bare = lastWord.dropLast(1)
            add(bare)
            when (bare.last()) {
                'g' -> add(bare.dropLast(1) + 'k')
                'b' -> add(bare.dropLast(1) + 'p')
                'd' -> add(bare.dropLast(1) + 't')
            }
            if (lastWord.length >= 5 && (lastWord.endsWith("si") || lastWord.endsWith("su"))) {
                val vowelBase = lastWord.dropLast(2)
                if (vowelBase.isNotEmpty() && vowelBase.last() in TR_VOWELS) {
                    add(vowelBase)
                }
            }
        }
    }

    private fun findFirstMatch(
        clauses: List<String>,
        patterns: List<Regex>,
        exclusions: List<Regex>,
    ): String? {
        for (clause in clauses) {
            val sanitized = maskExclusions(clause, exclusions)
            if (sanitized.isEmpty()) continue
            for (pattern in patterns) {
                val match = pattern.find(sanitized)
                if (match != null) {
                    return match.value.trim()
                }
            }
        }
        return null
    }

    private fun maskExclusions(clause: String, exclusions: List<Regex>): String {
        if (exclusions.isEmpty()) return clause
        var current = clause
        for (exclusion in exclusions) {
            current = exclusion.replace(current, " ")
        }
        return NON_ALNUM_REGEX.replace(current, " ").trim()
    }
}
