package com.fridgewizard.backend.importer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Bir HTML sayfasındaki `schema.org/Recipe` JSON-LD verisini okur (issue #150,
 * ADR-0023).
 *
 * ## Neden HTML ayrıştırıcısı yok
 *
 * JSON-LD `<script type="application/ld+json">` bloklarının **içinde** durur;
 * blokları metinden çıkarmak için DOM gerekmiyor, içerik zaten JSON.
 * Microdata ise HTML ağacına dağılmış niteliklerdir ve gerçek bir ayrıştırıcı
 * ister — o yüzden ertelendi (ADR-0023 Karar 3). Bu, bağımlılık eklememenin
 * yan ürünü değil, kararın kendisi.
 *
 * ## Gerçek dünyanın biçimleri
 *
 * Siteler aynı veriyi üç ayrı sarmalla yayımlıyor ve üçü de yaygın:
 *
 * - Doğrudan `{"@type":"Recipe", ...}`
 * - Dizi: `[{"@type":"WebSite"}, {"@type":"Recipe"}]`
 * - `@graph`: `{"@graph":[{"@type":"WebSite"}, {"@type":"Recipe"}]}`
 *
 * `@type` de dizi olabiliyor (`["Recipe","NewsArticle"]`). Üçü de destekleniyor;
 * biri atlanırsa o siteler sessizce "tarif bulunamadı" derdi.
 *
 * ## Ayrıştırıcı hiçbir zaman istisna fırlatmaz
 *
 * Girdi tümüyle denetim dışı: bozuk JSON, eksik alan, beklenmedik tip.
 * Bulunamayan tarif `null` döner ve uç nokta bunu yerelleştirilmiş bir hataya
 * çevirir (issue #150 kabul ölçütü: *"desteklenmeyen sayfalarda uygulama
 * çökmez"*).
 */
object JsonLdRecipeParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * `<script type="application/ld+json">` blokları.
     *
     * Nitelik sırası ve tırnak biçimi siteden siteye değişiyor; desen bu yüzden
     * `type` niteliğini nerede olursa olsun arıyor ve tırnağı serbest bırakıyor.
     */
    private val LD_JSON_BLOCK = Regex(
        """<script[^>]*type\s*=\s*["']?application/ld\+json["']?[^>]*>(.*?)</script\s*>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    /** ISO-8601 süre (`PT1H30M`); schema.org süreleri bu biçimde verir. */
    private val ISO_DURATION = Regex(
        """^P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?)?$""",
        RegexOption.IGNORE_CASE,
    )

    /** Porsiyon alanı "4", "4 servings", "Yields 4" gibi gelebiliyor. */
    private val FIRST_NUMBER = Regex("""\d+""")

    /**
     * Sayının ardından gelirse o sayı **porsiyon değil verim ağırlığıdır**.
     *
     * `\b` sonda şart: `"12 gozleme"` ya da `"4 large cookies"` gibi satırlarda
     * `g` ve `l` baş harfleri eşleşip porsiyonu sessizce düşürürdü.
     */
    private val YIELD_UNIT = Regex(
        """^(g|gr|gram|gramme|grams|kg|kilo|kilogram|mg|ml|cl|dl|l|lt|litre|liter|oz|ounce|lb|pound)\b""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Kabul edilen en yüksek porsiyon. Gerçek sayfalar *"makes 24 muffins"*,
     * *"48 cookies"* yazabiliyor; yüzün üstü bir tarif sayfası için pratikte
     * yok ve neredeyse her zaman ayrıştırma artığı.
     */
    private const val MAX_SERVINGS = 100

    /**
     * Kabul edilen en uzun süre: 30 gün.
     *
     * Cömert bilinçli — ekşi maya, turşu ve terbiye tarifleri günlerce sürüyor.
     * Bunun üstü bir pişirme süresi değil; tamsayı taşmasını da burada
     * kapatıyor.
     */
    private const val MAX_DURATION_MINUTES = 30L * 24 * 60

    /** `&ad;`, `&#231;`, `&#xE7;` — gövde ayrı yakalanır. */
    private val ENTITY = Regex("""&(#[xX]?[0-9a-fA-F]+|[a-zA-Z][a-zA-Z0-9]{1,31});""")

    /**
     * Adlı varlıklar: XML'in beşlisi + HTML Latin-1 kümesi + tarif metinlerinde
     * yaygın tipografik işaretler ve kesirler.
     *
     * Tam HTML5 kümesi (2000+ ad) bilinçli olarak alınmadı: gerçek tarif
     * sayfalarında görülenler bunlar ve tanınmayan varlık zaten ham kalıyor,
     * yani liste eksikse kusur sessiz değil **görünür** oluyor.
     */
    private val NAMED_ENTITIES: Map<String, String> = buildMap {
        putAll(mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'"))
        // Latin-1 (160-255): adlar kod noktasından türetilemez, sırayla yazılı.
        val latin1 = listOf(
            "nbsp", "iexcl", "cent", "pound", "curren", "yen", "brvbar", "sect",
            "uml", "copy", "ordf", "laquo", "not", "shy", "reg", "macr",
            "deg", "plusmn", "sup2", "sup3", "acute", "micro", "para", "middot",
            "cedil", "sup1", "ordm", "raquo", "frac14", "frac12", "frac34", "iquest",
            "Agrave", "Aacute", "Acirc", "Atilde", "Auml", "Aring", "AElig", "Ccedil",
            "Egrave", "Eacute", "Ecirc", "Euml", "Igrave", "Iacute", "Icirc", "Iuml",
            "ETH", "Ntilde", "Ograve", "Oacute", "Ocirc", "Otilde", "Ouml", "times",
            "Oslash", "Ugrave", "Uacute", "Ucirc", "Uuml", "Yacute", "THORN", "szlig",
            "agrave", "aacute", "acirc", "atilde", "auml", "aring", "aelig", "ccedil",
            "egrave", "eacute", "ecirc", "euml", "igrave", "iacute", "icirc", "iuml",
            "eth", "ntilde", "ograve", "oacute", "ocirc", "otilde", "ouml", "divide",
            "oslash", "ugrave", "uacute", "ucirc", "uuml", "yacute", "thorn", "yuml",
        )
        latin1.forEachIndexed { index, name -> put(name, (160 + index).toChar().toString()) }
        // `&nbsp;` sıradan boşluğa çevriliyor: kırılmaz boşluk bir tipografi
        // tercihi ve malzeme adının içinde görünmez bir fark üretirdi.
        put("nbsp", " ")
        putAll(
            mapOf(
                "ndash" to "–", "mdash" to "—", "hellip" to "…",
                "lsquo" to "‘", "rsquo" to "’",
                "ldquo" to "“", "rdquo" to "”",
                "bull" to "•", "trade" to "™", "euro" to "€",
                "frac13" to "⅓", "frac23" to "⅔",
                "frac18" to "⅛", "frac38" to "⅜",
                "frac58" to "⅝", "frac78" to "⅞",
            ),
        )
    }

    fun parse(html: String): ParsedRecipe? = LD_JSON_BLOCK.findAll(html)
        .mapNotNull { match -> runCatching { json.parseToJsonElement(match.groupValues[1].trim()) }.getOrNull() }
        .flatMap { element -> element.flatten() }
        .firstOrNull { it.isRecipe() }
        ?.toParsedRecipe()

    /** Sarmalları düzleştirir: tekil nesne, dizi ve `@graph`. */
    private fun JsonElement.flatten(): Sequence<JsonObject> = when (this) {
        is JsonArray -> asSequence().flatMap { it.flatten() }
        is JsonObject -> {
            val graph = this["@graph"]
            if (graph != null) sequenceOf(this) + graph.flatten() else sequenceOf(this)
        }
        else -> emptySequence()
    }

    private fun JsonObject.isRecipe(): Boolean =
        this["@type"].typeNames().any { it.equals("Recipe", ignoreCase = true) }

    /** `@type` hem dize hem dizi olabilir. */
    private fun JsonElement?.typeNames(): List<String> = when (this) {
        is JsonPrimitive -> listOfNotNull(contentOrNull)
        is JsonArray -> mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        else -> emptyList()
    }

    /**
     * HTML varlıklarını (`&ccedil;`, `&#39;`, `&frac12;`) çözer.
     *
     * ## Neden gerekli
     *
     * JSON-LD bir `<script>` bloğunun içinde ve HTML ayrıştırıcıları script
     * gövdesinde varlık çözmez — yani sitenin oraya yazdığı `&ccedil;` düz
     * metin olarak kalır. Buna rağmen siteler bunu **yapıyor**; içerik yönetim
     * sistemi metni HTML için kaçırıp aynı dizeyi JSON-LD'ye de basıyor.
     *
     * Canlı sitelere karşı ölçüldü (8 Eyl 2026):
     *
     * | Sayfa | Ham değer | Olması gereken |
     * |---|---|---|
     * | lezzet.com.tr | `2.5 kg havu&ccedil;&nbsp;` | `2.5 kg havuç` |
     * | lezzet.com.tr | `yemek kaşığı sal&ccedil;a` | `yemek kaşığı salça` |
     * | allrecipes.com | `that&#39;s been made` | `that's been made` |
     *
     * Türkçe için bu kozmetik bir kusur değil: `ç`, `ö`, `ü` harfleri
     * varlıklaşınca malzeme adları **okunamaz** hâle geliyor ve ürünün birincil
     * pazarı Türkçe.
     *
     * ## Kapsam
     *
     * Sayısal biçimlerin ikisi de (`&#231;`, `&#xE7;`) ve Latin-1 adlı varlık
     * kümesi. Latin-1 seçildi çünkü Türkçe'nin varlık karşılığı **olan**
     * harfleri (ç, ö, ü) orada; `ğ`, `ı`, `ş` için standart bir ad yok ve
     * siteler onları ya ham UTF-8 ya da sayısal olarak yazıyor — ikisi de
     * kapsanıyor.
     *
     * Kesirler (`&frac12;`) bilinçli olarak listede: tarif metinlerinde çok
     * yaygın ve ayrıştırıcının miktar okumasını doğrudan etkiliyor.
     *
     * Tanınmayan varlık **olduğu gibi bırakılıyor**: uydurmaktansa ham
     * bırakmak: kullanıcı önizlemede görür ve düzeltebilir.
     */
    private fun String.decodeHtmlEntities(): String {
        if ('&' !in this) return this
        return ENTITY.replace(this) { match ->
            val body = match.groupValues[1]
            when {
                body.startsWith("#x", ignoreCase = true) ->
                    body.drop(2).toIntOrNull(16)?.toCharsOrNull()
                body.startsWith("#") ->
                    body.drop(1).toIntOrNull()?.toCharsOrNull()
                else -> NAMED_ENTITIES[body]
            } ?: match.value
        }
    }

    /** Geçerli bir kod noktası mı; değilse varlık ham bırakılır. */
    private fun Int.toCharsOrNull(): String? =
        if (this in 1..0x10FFFF) String(Character.toChars(this)) else null

    private fun JsonObject.toParsedRecipe(): ParsedRecipe? {
        val title = this["name"].asText()?.takeIf { it.isNotBlank() } ?: return null
        return ParsedRecipe(
            title = title,
            description = this["description"].asText(),
            imageUrl = this["image"].firstImageUrl(),
            servings = this["recipeYield"].asServings(),
            prepTimeMinutes = this["prepTime"].asMinutes(),
            cookTimeMinutes = this["cookTime"].asMinutes(),
            totalTimeMinutes = this["totalTime"].asMinutes(),
            ingredients = this["recipeIngredient"].asTextList(),
            steps = this["recipeInstructions"].asInstructions(),
        )
    }

    private fun JsonElement?.asText(): String? = when (this) {
        is JsonPrimitive -> contentOrNull?.decodeHtmlEntities()?.trim()?.takeIf { it.isNotEmpty() }
        // Bazı siteler dil haritası veriyor: {"@value": "..."} ya da tek elemanlı dizi.
        is JsonObject -> this["@value"].asText() ?: this["text"].asText() ?: this["name"].asText()
        is JsonArray -> firstNotNullOfOrNull { it.asText() }
        else -> null
    }

    private fun JsonElement?.asTextList(): List<String> = when (this) {
        is JsonArray -> mapNotNull { it.asText() }
        else -> listOfNotNull(asText())
    }

    /**
     * `image` alanı dize, dizi ya da `ImageObject` olabiliyor. Yalnız `https`
     * kabul ediliyor: cihazda gösterilecek bir adres ve release'te cleartext
     * kapalı (ADR-0016) — `http` bir adres orada sessizce yüklenmezdi.
     */
    private fun JsonElement?.firstImageUrl(): String? = when (this) {
        is JsonArray -> firstNotNullOfOrNull { it.firstImageUrl() }
        is JsonObject -> this["url"].firstImageUrl() ?: this["contentUrl"].firstImageUrl()
        else -> asText()?.takeIf { it.startsWith("https://", ignoreCase = true) }
    }

    /**
     * `recipeYield` alanından porsiyon sayısını okur — **okuyabiliyorsa**.
     *
     * Alan schema.org'da serbest metin ve siteler onu iki ayrı anlamda
     * kullanıyor: *kaç kişilik* ("4 servings", "Serves 6") ve *ne kadar
     * çıkıyor* ("250 g", "1 loaf (900g)"). İlk sayıyı koşulsuz almak, ikinci
     * gruptaki her sayfada **ağırlığı porsiyon sanmak** demek.
     *
     * Ölçüldü (8 Eyl 2026): `"250 g"` → 250 porsiyon, `"500 gram"` → 500.
     * Kaydedilen tarifte porsiyon ölçekleyici her malzemeyi 250'ye bölerdi.
     * Bu hostile bir girdi değil, sıradan tarif sayfalarının yaygın biçimi.
     *
     * İki kural:
     *
     * 1. Sayının hemen ardından bir **ölçü birimi** geliyorsa bu bir verim
     *    ağırlığıdır, porsiyon değil → `null`.
     * 2. Kalanlar makul bir tavana kadar kabul edilir. Tavan, tamsayı
     *    taşmasını da kapatıyor.
     *
     * `null` dönmek uydurmaktan iyi: istemci porsiyonu bilmediğinde tabana
     * düşüyor ve bunu bir tahmin olarak değil taban olarak yazıyor.
     */
    private fun JsonElement?.asServings(): Int? {
        val raw = when (this) {
            is JsonArray -> firstNotNullOfOrNull { it.asText() }
            else -> asText()
        } ?: return null

        val match = FIRST_NUMBER.find(raw) ?: return null
        val rest = raw.substring(match.range.last + 1).trimStart()
        if (YIELD_UNIT.containsMatchIn(rest)) return null

        return match.value.toIntOrNull()?.takeIf { it in 1..MAX_SERVINGS }
    }

    /**
     * ISO-8601 süreyi dakikaya çevirir; gün bileşeni de sayılır.
     *
     * Sonuç **makul bir tavana** vurulmuş `Long` üzerinden dönüyor, doğrudan
     * `toInt()` ile değil. Fark ölçülebilir bir kusurdu: `"PT71582789H"`
     * (~8000 yıl) `toInt()` ile sarıyor ve **44 dakika** üretiyordu — yani
     * saçma bir girdiden tamamen makul görünen bir sayı.
     *
     * Böyle bir değerin görünür bir hatası yok: kullanıcı 44 dakikayı
     * sorgulamaz. Sessizce yanlış bir sayı, hiç sayı olmamasından kötüdür ve
     * ADR-0023'ün *"yabancı sayfadan gelene uydurulmuş kesinlik yükleme"*
     * çizgisinin aynısı.
     *
     * Tavanın üstü ve altı `null`: süre **bilinmiyor** demek, uydurmaktan
     * dürüst.
     */
    private fun JsonElement?.asMinutes(): Int? {
        val raw = asText() ?: return null
        val match = ISO_DURATION.find(raw.trim()) ?: return null
        val (days, hours, minutes, seconds) = match.destructured
        val total = (days.toLongOrNull() ?: 0L) * 24 * 60 +
            (hours.toLongOrNull() ?: 0L) * 60 +
            (minutes.toLongOrNull() ?: 0L) +
            // Saniye alanı nadir ama var; dakikaya yukarı yuvarlanıyor —
            // "45 saniye" adımı sıfır dakika göstermemeli.
            if ((seconds.toDoubleOrNull() ?: 0.0) > 0.0) 1L else 0L
        return total.takeIf { it in 1..MAX_DURATION_MINUTES }?.toInt()
    }

    /**
     * `recipeInstructions` üç biçimde geliyor:
     * düz metin, `HowToStep` dizisi ve `HowToSection` (içinde `itemListElement`).
     * Bölümler düzleştiriliyor: kullanıcı için adım adım tek bir sıra var.
     */
    private fun JsonElement?.asInstructions(): List<String> = when (this) {
        is JsonArray -> flatMap { it.asInstructions() }
        is JsonObject -> {
            val nested = this["itemListElement"]
            if (nested != null) {
                nested.asInstructions()
            } else {
                listOfNotNull(this["text"].asText() ?: this["name"].asText())
            }
        }
        // Tek bir metin bloğu: siteler adımları satır sonuyla ayırıyor.
        else -> asText()?.splitToSequence('\n')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toList()
            .orEmpty()
    }

    private operator fun JsonObject.get(key: String): JsonElement? = (this as Map<String, JsonElement>)[key]
}

/**
 * Ayrıştırmanın ham sonucu.
 *
 * Malzemeler **dize** olarak duruyor ("2 su bardağı un"); kanonik birim ve
 * malzeme sözlüğünden geçirme ayrı bir adım (issue #150 kapsam maddesi) ve
 * ayrıştırıcının işi değil — karıştırılsaydı bir site biçim değiştirdiğinde
 * normalizasyon testleri de kırmızıya dönerdi.
 */
data class ParsedRecipe(
    val title: String,
    val description: String? = null,
    val imageUrl: String? = null,
    val servings: Int? = null,
    val prepTimeMinutes: Int? = null,
    val cookTimeMinutes: Int? = null,
    val totalTimeMinutes: Int? = null,
    val ingredients: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
) {
    /**
     * İçe aktarmaya değer mi. Adımsız ya da malzemesiz bir "tarif", kullanıcıya
     * boş bir kart göstermek olurdu; uç nokta bunu desteklenmeyen sayfa sayar.
     */
    val isUsable: Boolean get() = ingredients.isNotEmpty() && steps.isNotEmpty()
}
