package com.fridgewizard.shared.allergen

import java.text.Normalizer
import java.util.Locale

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
 * Tarif metinlerini (başlık, açıklama, malzeme adları ve adımlar) kullanıcının
 * bildirdiği alerjenlere karşı deterministik olarak tarayan saf Kotlin eşleştirici
 * (issue #233, ADR-0024).
 *
 * ## Türkçe normalizasyon
 *
 * Metinler `Locale.forLanguageTag("tr")` ile küçük harfe çevrilir, `NFD` ile
 * aksan/noktalama işaretlerinden ayrıştırılır ve `ı -> i` dönüşümü uygulanır.
 * Böylece Türkçe `İ/I/ı/i` (`İRMİK`, `FISTIK`, `SÜT`) ile İngilizce büyük/küçük
 * harf (`MILK`, `PISTACHIO`) tek kanonik biçimde eşleşir.
 *
 * ## `yer fıstığı` ile `Antep fıstığı` / `çam fıstığı` ayrımı
 *
 * Yer fıstığı (*peanut / arachis*) botanik olarak baklagildir; Antep fıstığı
 * (*pistachio*) ve çam fıstığı (*pine nut*) ise ağaç yemişidir.
 *
 * - Kullanıcı `"yer fıstığı"`, `"fıstık"` veya `"peanut"` girdiğinde `PEANUT`
 *   grubu seçilir; `Antep fıstığı`, `Şam fıstığı`, `çam fıstığı`, `dolmalık fıstık`,
 *   `pistachio` ve `pine nut` ifadeleri taranmadan önce maskelenir ve yanlış
 *   pozitif üretmez.
 * - Kullanıcı `"Antep fıstığı"`, `"Şam fıstığı"` veya `"pistachio"` girdiğinde
 *   yalnızca `PISTACHIO` grubu taranır; `"yer fıstığı"` veya `"peanut"` ile
 *   eşleşmez.
 * - Kullanıcı `"ağaç yemişi"`, `"kabuklu yemiş"` veya `"tree nuts"` girdiğinde
 *   `TREE_NUTS` grubu (fındık, ceviz, badem, Antep fıstığı, kaju, çam fıstığı vb.)
 *   taranır; `"yer fıstığı"` / `"peanut"` dışarıda kalır.
 * - Kullanıcı genel `"kuruyemiş"`, `"nut"` veya `"nuts"` girdiğinde hem yer fıstığı
 *   hem ağaç yemişleri birlikte taranır (`hindistan cevizi`, `muskat cevizi`,
 *   `coconut`, `nutmeg`, `butternut`, `donut` dışlanır).
 *
 * ## Kelime sınırı ve serbest metin desteği
 *
 * Ayarlar ekranında alerjenler sabit bir seçim listesi değil serbest metin olarak
 * girilir (`RecipeRequestLimits.MAX_ALLERGENS`). Bilinen ana alerjenler (AB 14
 * + yaygın kuruyemiş alt grupları) TR/EN eş anlamlı sözlükle taranır; sözlükte
 * yer almayan özel kullanıcı girdileri (ör. *"çilek"*, *"kivi"*) için kelime
 * sınırlı doğrudan eşleştirme uygulanır. Tüm örüntüler token sınırlarıyla
 * (`(?:^| )...( ?= |$)`) çalışır; böylece `egg`/`eggplant`, `nut`/`nutmeg`,
 * `butter`/`butternut`, `un`/`uzun`/`tuzunu`/`unutmayın`, `soy`/`soyun` gibi
 * alt dize kaynaklı yanlış pozitifler engellenir.
 */
object AllergenMatcher {

    private val TURKISH_LOCALE: Locale = Locale.forLanguageTag("tr")
    private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{Nd}]+")

    private val USER_ALLERGEN_NOISE_SUFFIXES = listOf(
        " alerjisi",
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

    /**
     * Mevcut bir uyarı satırının olumsuz ya da yalnızca filtreleme bildiren bir
     * ifade içerip içermediğini tespit eder; böyle satırlar deterministik uyarı
     * enjeksiyonunu bastırmaz.
     */
    private val NEGATIVE_WARNING_REGEX = Regex(
        "(?:^| )(?:" +
            "icermez|icermemektedir|icermiyor|bulunmaz|bulunmamaktadir|yok|yoktur|filtrelendi" +
            "|free|without|filtered|no|none|not contain|does not contain|doesn t contain|do not contain" +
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
        val alternatives = buildList {
            add(trStemPattern(stem))
            if (softenedStem != null && softenedStem != stem) {
                add(trStemPattern(softenedStem))
            }
        }
        val body = if (alternatives.size == 1) {
            alternatives.single()
        } else {
            "(?:${alternatives.joinToString("|")})"
        }
        val base = if (softenedStem != null && softenedStem != stem) {
            "(?:${Regex.escape(stem)}|${Regex.escape(softenedStem)})"
        } else {
            Regex.escape(stem)
        }
        return Regex("(?:^| )(?!(?:$base)(?:siz|suz))$body(?= |$)")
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

    /** İngilizce tekil/çoğul token sınırı örüntüsü. */
    private fun enWord(vararg stems: String): List<Regex> = stems.map { stem ->
        Regex("(?:^| )${Regex.escape(stem)}(?:s|es)?(?= |$)")
    }

    /**
     * Maskelenecek dışlama ifadeleri. Eşleşme aramasından önce boşlukla değiştirilir
     * ki `Antep fıstığı` içindeki `fıstığı` veya `hindistan cevizi` içindeki `cevizi`
     * yanlış pozitif üretmesin.
     */
    private fun exclusion(vararg patterns: String): List<Regex> = patterns.map { pattern ->
        Regex("(?:^| )$pattern(?= |$)")
    }

    // ── Kanonik TR/EN alerjen sözlüğü ───────────────────────────────────────

    private val PEANUT_PATTERNS: List<Regex> = listOf(
        trWord("yer fistik", "yer fistig"),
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
        "cam fistig[a-z]*",
        "cam fistik[a-z]*",
        "dolmalik fistig[a-z]*",
        "dolmalik fistik[a-z]*",
        "fistiksiz",
        "yer fistigi icermez",
        "peanut free",
        "peanuts free",
    )

    private val PISTACHIO_PATTERNS: List<Regex> = listOf(
        Regex("(?:^| )antep fistig[a-z]*(?= |$)"),
        Regex("(?:^| )antep fistik[a-z]*(?= |$)"),
        Regex("(?:^| )sam fistig[a-z]*(?= |$)"),
        Regex("(?:^| )sam fistik[a-z]*(?= |$)"),
        Regex("(?:^| )pistachio(?:s)?(?= |$)"),
    )

    private val PISTACHIO_EXCLUSIONS: List<Regex> = exclusion(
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
        "cevizsiz",
        "walnut free",
    )

    private val ALMOND_PATTERNS: List<Regex> = listOf(
        trWord("badem"),
        Regex("(?:^| )almond(?:s)?(?= |$)"),
        Regex("(?:^| )marzipan(?= |$)"),
        Regex("(?:^| )badem ezme[a-z]*(?= |$)"),
    )

    private val CASHEW_PATTERNS: List<Regex> = listOf(
        trWord("kaju"),
        Regex("(?:^| )cashew(?:s)?(?= |$)"),
    )

    private val OTHER_TREE_NUT_PATTERNS: List<Regex> = listOf(
        Regex("(?:^| )cam fistig[a-z]*(?= |$)"),
        Regex("(?:^| )cam fistik[a-z]*(?= |$)"),
        Regex("(?:^| )dolmalik fistig[a-z]*(?= |$)"),
        Regex("(?:^| )dolmalik fistik[a-z]*(?= |$)"),
        Regex("(?:^| )pine nut(?:s)?(?= |$)"),
        Regex("(?:^| )pinenut(?:s)?(?= |$)"),
        trWord("pikan"),
        Regex("(?:^| )pecan(?:s)?(?= |$)"),
        trWord("makadamya"),
        Regex("(?:^| )macadamia(?:s)?(?= |$)"),
        Regex("(?:^| )brezilya ceviz[a-z]*(?= |$)"),
        Regex("(?:^| )brazil nut(?:s)?(?= |$)"),
        trWord("kestane"),
        Regex("(?:^| )chestnut(?:s)?(?= |$)"),
    )

    private val TREE_NUT_PATTERNS: List<Regex> =
        PISTACHIO_PATTERNS +
            HAZELNUT_PATTERNS +
            WALNUT_PATTERNS +
            ALMOND_PATTERNS +
            CASHEW_PATTERNS +
            OTHER_TREE_NUT_PATTERNS

    private val TREE_NUT_EXCLUSIONS: List<Regex> = exclusion(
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
        trWord("mezgit"),
        trWord("lufer"),
        trWord("istavrit"),
        trWord("ancuez"),
        trWord("havyar"),
        Regex("(?:^| )ton balig[a-z]*(?= |$)"),
        Regex("(?:^| )ton balik[a-z]*(?= |$)"),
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
        trWord("kerevit"),
        trWord("midye"),
        trWord("istiridye"),
        trWord("kalamar"),
        trWord("ahtapot"),
        Regex("(?:^| )deniz tarag[a-z]*(?= |$)"),
        Regex("(?:^| )deniz tarak[a-z]*(?= |$)"),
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
        trWord("ahtapot"),
        trWord("salyangoz"),
        Regex("(?:^| )deniz tarag[a-z]*(?= |$)"),
        Regex("(?:^| )deniz tarak[a-z]*(?= |$)"),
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
                "peanut",
                "peanuts",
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
            exclusions = exclusion("findiksiz", "hazelnut free"),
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
            exclusions = exclusion("bademsiz", "almond free"),
        ),
        AllergenGroup(
            id = "cashew",
            userAliases = setOf("kaju", "cashew", "cashews"),
            patterns = CASHEW_PATTERNS,
            exclusions = exclusion("kajusuz", "cashew free"),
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
            exclusions = TREE_NUT_EXCLUSIONS + exclusion("fistiksiz", "peanut free", "peanuts free"),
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
            ),
            patterns = listOf(
                trWord("sut"),
                trWord("sutlac"),
                trWord("suttoz"),
                Regex("(?:^| )sut toz[a-z]*(?= |$)"),
                trWord("dondurma"),
                trWord("muhallebi"),
                Regex("(?:^| )krem santi[a-z]*(?= |$)"),
                trWord("kremsanti"),
                trWord("laktoz"),
                trWord("tereyag"),
                Regex("(?:^| )tere yag[a-z]*(?= |$)"),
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
            exclusions = exclusion(
                "badem sut[a-z]*",
                "hindistan cevizi sut[a-z]*",
                "yulaf sut[a-z]*",
                "soya sut[a-z]*",
                "pirinc sut[a-z]*",
                "kaju sut[a-z]*",
                "findik sut[a-z]*",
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
                "hindistan cevizi krema[a-z]*",
                "badem krema[a-z]*",
                "fistik krema[a-z]*",
                "findik krema[a-z]*",
                "vegan krema[a-z]*",
                "vegan peynir[a-z]*",
                "bitkisel peynir[a-z]*",
                "soya peynir[a-z]*",
                "vegan yogurt[a-z]*",
                "vegan yogurd[a-z]*",
                "hindistan cevizi yogurd[a-z]*",
                "badem yogurd[a-z]*",
                "soya yogurd[a-z]*",
                "yulaf yogurd[a-z]*",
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
            userAliases = setOf("yumurta", "egg", "eggs"),
            patterns = listOf(
                trWord("yumurta"),
                trWord("mayonez"),
                trWord("omlet"),
                trWord("beze"),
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
                "yumurtasiz",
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
            ),
            patterns = listOf(
                trWord("gluten"),
                trWord("bugday"),
                // Kısa 2 harfli `un` için yalnız arka ünlü uyumlu çekimler:
                // `uzun`, `tuzunu`, `unutma`, `unutmayın`, `unvan`, `ünite` eşleşmez.
                Regex("(?:^| )un(?:lu(?:su(?:nu|na|nda|ndan|yla)?|lar(?:i(?:ni|na|nda|ndan|yla)?)?|y[au]|dan|da)?|lar(?:i(?:ni|na|nda|ndan|yla)?|a|da|dan|la)?|u(?:nu|na|nda|ndan|yla|la)?|un(?:u|a|da|dan|la)?|um(?:u|a|da|dan|la)?|a|da|dan|la)?(?= |$)"),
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
            exclusions = exclusion(
                "karabugday[a-z]*",
                "kara bugday[a-z]*",
                "buckwheat[a-z]*",
                "misir un[a-z]*",
                "pirinc un[a-z]*",
                "badem un[a-z]*",
                "nohut un[a-z]*",
                "hindistan cevizi un[a-z]*",
                "yulaf un[a-z]*",
                "patates un[a-z]*",
                "tapiyoka un[a-z]*",
                "kestane un[a-z]*",
                "findik un[a-z]*",
                "mercimek un[a-z]*",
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
            userAliases = setOf("soya", "soya fasulyesi", "soy", "soya bean", "soybean", "soybeans"),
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
            exclusions = exclusion("soyasiz", "soy free"),
        ),
        AllergenGroup(
            id = "sesame",
            userAliases = setOf("susam", "tahin", "sesame", "sesame seeds", "tahini"),
            patterns = listOf(
                trWord("susam"),
                trWord("tahin"),
                trWord("helva"),
                trWord("humus"),
                Regex("(?:^| )sesame(?:s)?(?= |$)"),
                Regex("(?:^| )tahini(?= |$)"),
                Regex("(?:^| )halvah?(?= |$)"),
                Regex("(?:^| )hummus(?= |$)"),
            ),
            exclusions = exclusion("susamsiz", "tahinsiz", "sesame free"),
        ),
        AllergenGroup(
            id = "fish",
            userAliases = setOf("balik", "fish"),
            patterns = FISH_PATTERNS,
            exclusions = exclusion("baliksiz", "fish free", "shellfish", "crayfish", "crawfish"),
        ),
        AllergenGroup(
            id = "shellfish",
            userAliases = setOf(
                "kabuklu deniz urunu",
                "kabuklu deniz urunleri",
                "karides",
                "shellfish",
                "crustacean",
                "crustaceans",
                "shrimp",
                "prawn",
                "prawns",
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
                Regex("(?:^| )deniz urun[a-z]*(?= |$)"),
                Regex("(?:^| )seafood(?:s)?(?= |$)"),
            ),
            exclusions = exclusion("baliksiz", "fish free", "shellfish free", "seafood free"),
        ),
        AllergenGroup(
            id = "mollusc",
            userAliases = setOf("yumusakca", "yumusakcalar", "mollusc", "molluscs", "mollusk", "mollusks"),
            patterns = MOLLUSC_PATTERNS,
        ),
        AllergenGroup(
            id = "mustard",
            userAliases = setOf("hardal", "mustard"),
            patterns = listOf(
                trWord("hardal"),
                Regex("(?:^| )mustard(?:s)?(?= |$)"),
                Regex("(?:^| )dijon(?= |$)"),
            ),
            exclusions = exclusion("hardalsiz", "mustard free"),
        ),
        AllergenGroup(
            id = "celery",
            userAliases = setOf("kereviz", "celery", "celeriac"),
            patterns = listOf(
                trWord("kereviz"),
                Regex("(?:^| )celery(?= |$)"),
                Regex("(?:^| )celeriac(?= |$)"),
            ),
            exclusions = exclusion("kerevizsiz", "celery free"),
        ),
        AllergenGroup(
            id = "lupin",
            userAliases = setOf("aci bakla", "termiye", "lupen", "lupin", "lupine", "lupini"),
            patterns = listOf(
                Regex("(?:^| )aci bakla[a-z]*(?= |$)"),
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
            exclusions = exclusion("sulfitsiz", "sulfite free", "sulphite free"),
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
     * Tarifin başlık, açıklama, malzeme ve adımlarını kullanıcının alerjenleriyle
     * karşılaştırır ve her eşleşen alerjen için tek bir [AllergenMatch] döndürür.
     *
     * Her alan ayrı taranır; böylece komşu iki alanın uç kelimeleri birleşip
     * sahte bir ifade oluşturamaz.
     */
    fun findMatches(
        allergens: List<String>,
        title: String,
        ingredients: List<String>,
        steps: List<String>,
        description: String = "",
    ): List<AllergenMatch> {
        if (allergens.isEmpty()) return emptyList()

        val normalizedFields = buildList {
            normalize(title).takeIf { it.isNotEmpty() }?.let(::add)
            normalize(description).takeIf { it.isNotEmpty() }?.let(::add)
            for (ingredient in ingredients) {
                normalize(ingredient).takeIf { it.isNotEmpty() }?.let(::add)
            }
            for (step in steps) {
                normalize(step).takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
        if (normalizedFields.isEmpty()) return emptyList()

        val matches = mutableListOf<AllergenMatch>()
        val seenKeys = mutableSetOf<String>()

        for (rawAllergen in allergens) {
            val trimmed = rawAllergen.trim()
            val normalizedAllergen = normalize(trimmed)
            if (normalizedAllergen.isEmpty() || !seenKeys.add(normalizedAllergen)) continue

            val group = resolveGroup(normalizedAllergen)
            val matchedTerm = if (group != null) {
                findFirstMatch(normalizedFields, group.patterns, group.exclusions)
            } else {
                val fallbackPatterns = buildCustomPatterns(normalizedAllergen)
                val fallbackExclusions = exclusion(
                    "${Regex.escape(normalizedAllergen)}siz",
                    "${Regex.escape(normalizedAllergen)}suz",
                    "${Regex.escape(normalizedAllergen)} free",
                )
                findFirstMatch(normalizedFields, fallbackPatterns, fallbackExclusions)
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
     * listesinde olumlu bir uyarı satırıyla zaten kapsanıp kapsanmadığını döndürür.
     *
     * Olumsuz ya da yalnızca filtreleme bildiren satırlar (*"içermez"*,
     * *"filtrelendi"*, *"free"*) uyarı kapsamı sayılmaz.
     */
    fun isCoveredByWarnings(allergen: String, warnings: List<String>): Boolean {
        val normalizedAllergen = normalize(allergen)
        if (normalizedAllergen.isEmpty()) return false
        return warnings.any { warning ->
            val normalizedWarning = normalize(warning)
            normalizedWarning.isNotEmpty() && warningCoversAllergen(normalizedWarning, normalizedAllergen)
        }
    }

    /**
     * Eşleşen bir alerjen için istek diline uygun deterministik uyarı cümlesi üretir.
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
     * Mevcut (ör. modelden gelen) uyarıları koruyarak eşleşen her alerjen grubu
     * için tekilleştirilmiş deterministik uyarı satırları ekler.
     *
     * Eş anlamlı alerjen girdileri (ör. `süt` ve `süt ürünleri`) kanonik grup
     * kimliği üzerinden tekilleştirilir; mevcut uyarılarda aynı grubu olumlu
     * biçimde bildiren bir satır zaten varsa ikinci bir satır eklenmez.
     */
    fun mergeWarnings(
        existingWarnings: List<String>,
        matches: List<AllergenMatch>,
        language: String,
    ): List<String> {
        val result = mutableListOf<String>()
        val seenNormalized = mutableSetOf<String>()
        val normalizedExisting = mutableListOf<String>()

        for (warning in existingWarnings) {
            val trimmed = warning.trim()
            if (trimmed.isEmpty()) continue
            val normalized = normalize(trimmed)
            if (seenNormalized.add(normalized)) {
                result += trimmed
                normalizedExisting += normalized
            }
        }

        val seenDedupKeys = mutableSetOf<String>()
        for (match in matches) {
            val normalizedAllergen = normalize(match.userAllergen)
            if (normalizedAllergen.isEmpty()) continue
            val groupId = match.groupId ?: resolveGroup(normalizedAllergen)?.id
            val dedupKey = if (groupId != null) "group:$groupId" else "custom:$normalizedAllergen"
            if (!seenDedupKeys.add(dedupKey)) continue

            // Mevcut uyarılar aynı alerjen grubunu zaten olumlu biçimde bildiriyorsa
            // (ör. model "Süt ürünü içerir" yazdıysa) yinelenen satır eklenmez.
            if (normalizedExisting.any { warningCoversAllergen(it, normalizedAllergen) }) continue

            val deterministic = formatDeterministicWarning(match.userAllergen, language)
            val normalizedDeterministic = normalize(deterministic)
            if (seenNormalized.add(normalizedDeterministic)) {
                result += deterministic
                normalizedExisting += normalizedDeterministic
            }
        }

        return result
    }

    private fun warningCoversAllergen(normalizedWarning: String, normalizedAllergen: String): Boolean {
        if (NEGATIVE_WARNING_REGEX.containsMatchIn(normalizedWarning)) return false
        val group = resolveGroup(normalizedAllergen)
        if (group != null) {
            val sanitized = maskExclusions(normalizedWarning, group.exclusions)
            if (sanitized.isEmpty()) return false
            return group.patterns.any { it.containsMatchIn(sanitized) } ||
                group.aliasPatterns.any { it.containsMatchIn(sanitized) }
        }
        val patterns = buildCustomPatterns(normalizedAllergen)
        val exclusions = exclusion(
            "${Regex.escape(normalizedAllergen)}siz",
            "${Regex.escape(normalizedAllergen)}suz",
            "${Regex.escape(normalizedAllergen)} free",
        )
        val sanitized = maskExclusions(normalizedWarning, exclusions)
        return sanitized.isNotEmpty() && patterns.any { it.containsMatchIn(sanitized) }
    }

    private fun resolveGroup(normalizedAllergen: String): AllergenGroup? {
        ALIAS_TO_GROUP[normalizedAllergen]?.let { return it }
        var stripped = normalizedAllergen
        for (suffix in USER_ALLERGEN_NOISE_SUFFIXES) {
            if (stripped.endsWith(suffix)) {
                stripped = stripped.removeSuffix(suffix).trim()
            }
        }
        return ALIAS_TO_GROUP[stripped]
    }

    private fun buildCustomPatterns(normalizedAllergen: String): List<Regex> {
        if (' ' in normalizedAllergen || normalizedAllergen.length < 4) {
            return exact(normalizedAllergen)
        }
        val softened = when (normalizedAllergen.last()) {
            'k' -> normalizedAllergen.dropLast(1) + 'g'
            'p' -> normalizedAllergen.dropLast(1) + 'b'
            't' -> normalizedAllergen.dropLast(1) + 'd'
            'c' -> normalizedAllergen.dropLast(1) + 'c'
            else -> null
        }
        return listOf(trWord(normalizedAllergen, softened)) + enWord(normalizedAllergen)
    }

    private fun findFirstMatch(
        normalizedFields: List<String>,
        patterns: List<Regex>,
        exclusions: List<Regex>,
    ): String? {
        for (field in normalizedFields) {
            val sanitized = maskExclusions(field, exclusions)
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

    private fun maskExclusions(normalizedField: String, exclusions: List<Regex>): String {
        if (exclusions.isEmpty()) return normalizedField
        var current = normalizedField
        for (exclusion in exclusions) {
            current = exclusion.replace(current, " ")
        }
        return NON_ALNUM_REGEX.replace(current, " ").trim()
    }
}
