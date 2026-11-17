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
     * Açılış etiketinde `type=application/ld+json` var mı.
     *
     * Nitelik sırası ve tırnak biçimi siteden siteye değişiyor; desen bu yüzden
     * `type` niteliğini nerede olursa olsun arıyor ve tırnağı serbest bırakıyor.
     *
     * Desen **yalnız tek bir açılış etiketinin metninde** çalışır ve o metin
     * [MAX_OPEN_TAG_CHARS] ile sınırlıdır; sayfanın tamamında değil. Gerekçesi
     * [ldJsonBlocks]'ta.
     */
    private val LD_JSON_TYPE = Regex(
        """type\s*=\s*["']?application/ld\+json""",
        RegexOption.IGNORE_CASE,
    )

    private const val SCRIPT_OPEN = "<script"
    private const val SCRIPT_CLOSE = "</script"

    /**
     * Bir `<script …>` açılış etiketinin kabul edilen en uzun hâli. Gerçek
     * sayfalarda birkaç yüz karakteri geçmiyor; sınır, kapanmayan bir etiketin
     * sayfanın geri kalanını her seferinde yeniden taratmasını önlüyor.
     */
    private const val MAX_OPEN_TAG_CHARS = 512

    /**
     * Çıktı sınırları. Yabancı bir sayfadan gelen veri istemciye ve oradan
     * cihazdaki veritabanına gidiyor; sınırsız bir liste ya da megabaytlık tek
     * bir "adım", indirme sınırını aşmadan da istemciyi şişirebilirdi. Değerler
     * gerçek tariflerin çok üstünde: amaç biçimlendirmek değil, tavan koymak.
     */
    private const val MAX_LIST_ITEMS = 200
    private const val MAX_TITLE_CHARS = 300
    private const val MAX_DESCRIPTION_CHARS = 2_000
    private const val MAX_LINE_CHARS = 500
    private const val MAX_STEP_CHARS = 4_000
    private const val MAX_URL_CHARS = 2_048

    /**
     * Özyinelemeli okuyucuların ineceği en büyük derinlik. Gerçek JSON-LD
     * üç-dört seviyeyi geçmiyor; `[[[[…]]]]` gibi binlerce seviye iç içe bir
     * girdi ise yığın taşmasına (`StackOverflowError`) götürürdü.
     */
    private const val MAX_NESTING = 32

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

    fun parse(html: String): ParsedRecipe? = ldJsonBlocks(html)
        .mapNotNull { block -> runCatching { json.parseToJsonElement(block.trim()) }.getOrNull() }
        .flatMap { element -> element.flatten() }
        .firstOrNull { it.isRecipe() }
        ?.toParsedRecipe()

    /**
     * `<script type="application/ld+json">` bloklarının içeriği, sayfadaki
     * sırayla.
     *
     * ## Neden düzenli ifade değil
     *
     * İlk hâli tek bir desendi:
     * `<script[^>]*type…[^>]*>(.*?)</script\s*>`. Geri izlemeli bir motor bu
     * deseni düşmanca bir girdide **karesel** sürede işler: `>` içermeyen
     * `<script ` tekrarında her başlangıç konumu için `[^>]*` sayfanın sonuna
     * kadar gidip geri döner. Ölçüldü (17 Kas 2026, aynı desen, JDK 17):
     *
     * | Girdi | Süre |
     * |---|---|
     * | 100 KB | 2,5 sn |
     * | 200 KB | 15 sn |
     * | 400 KB | 64 sn |
     *
     * İndirme sınırı 2 MB; oradaki karşılığı ~25 dakika tek çekirdek. Sayfa
     * saldırganın kendi sunucusundan geldiği için bu, kota içinde kalan **tek
     * bir** istekle 1 vCPU'luk örneği kilitlemek demekti (denetim bulgusu K4).
     *
     * ## Nasıl doğrusal
     *
     * Her adım `from`'u ileri taşır ve hiçbir adım sayfanın geri kalanını
     * birden çok kez taramaz:
     *
     * - açılış etiketinin sonu yalnız [MAX_OPEN_TAG_CHARS] içinde aranır;
     *   bulunamazsa o `<script` atlanır,
     * - kapanış bulunursa `from` onun ötesine geçer,
     * - kapanış **yoksa** aranacak başka blok da yoktur — HTML'de script
     *   içeriği `</script`'e kadar sürer — ve döngü biter.
     *
     * Bir script etiketinin içeriği, türü ne olursa olsun atlanır. Bu, eski
     * desenden daha doğru: JavaScript dizesinin içinde geçen bir
     * `<script type="application/ld+json">` metni artık blok sanılmıyor.
     */
    internal fun ldJsonBlocks(html: String): Sequence<String> = sequence {
        var from = 0
        while (from < html.length) {
            val open = html.indexOf(SCRIPT_OPEN, from, ignoreCase = true)
            if (open < 0) break

            val tagEnd = html.indexOfWithin('>', open + SCRIPT_OPEN.length, MAX_OPEN_TAG_CHARS)
            if (tagEnd < 0) {
                from = open + SCRIPT_OPEN.length
                continue
            }

            val close = html.indexOf(SCRIPT_CLOSE, tagEnd + 1, ignoreCase = true)
            if (close < 0) break

            if (LD_JSON_TYPE.containsMatchIn(html.substring(open, tagEnd))) {
                yield(html.substring(tagEnd + 1, close))
            }
            from = close + SCRIPT_CLOSE.length
        }
    }

    /** [start]'tan itibaren en çok [maxDistance] karakter içinde [char]'ı arar. */
    private fun String.indexOfWithin(char: Char, start: Int, maxDistance: Int): Int {
        val end = minOf(length, start + maxDistance)
        for (index in start until end) {
            if (this[index] == char) return index
        }
        return -1
    }

    /** Sarmalları düzleştirir: tekil nesne, dizi ve `@graph`. */
    private fun JsonElement.flatten(depth: Int = 0): Sequence<JsonObject> = when {
        depth > MAX_NESTING -> emptySequence()
        this is JsonArray -> asSequence().flatMap { it.flatten(depth + 1) }
        this is JsonObject -> {
            val graph = this["@graph"]
            if (graph != null) sequenceOf(this) + graph.flatten(depth + 1) else sequenceOf(this)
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
        // Sınırlar burada, tek yerde uygulanıyor: okuyucular ham değeri
        // döndürür, sözleşmeye giren her alan tavanından geçer.
        return ParsedRecipe(
            title = title.take(MAX_TITLE_CHARS),
            description = this["description"].asText()?.take(MAX_DESCRIPTION_CHARS),
            // Adres kısaltılmaz: yarım bir adres çalışmayan bir bağlantıdır.
            imageUrl = this["image"].firstImageUrl()?.takeIf { it.length <= MAX_URL_CHARS },
            servings = this["recipeYield"].asServings(),
            prepTimeMinutes = this["prepTime"].asMinutes(),
            cookTimeMinutes = this["cookTime"].asMinutes(),
            totalTimeMinutes = this["totalTime"].asMinutes(),
            ingredients = this["recipeIngredient"].asTextList()
                .take(MAX_LIST_ITEMS)
                .map { it.take(MAX_LINE_CHARS) },
            steps = this["recipeInstructions"].asInstructions()
                .take(MAX_LIST_ITEMS)
                .map { it.take(MAX_STEP_CHARS) },
        )
    }

    private fun JsonElement?.asText(depth: Int = 0): String? = when {
        depth > MAX_NESTING -> null
        this is JsonPrimitive -> contentOrNull?.decodeHtmlEntities()?.trim()?.takeIf { it.isNotEmpty() }
        // Bazı siteler dil haritası veriyor: {"@value": "..."} ya da tek elemanlı dizi.
        this is JsonObject ->
            this["@value"].asText(depth + 1) ?: this["text"].asText(depth + 1) ?: this["name"].asText(depth + 1)
        this is JsonArray -> firstNotNullOfOrNull { it.asText(depth + 1) }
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
    private fun JsonElement?.firstImageUrl(depth: Int = 0): String? = when {
        depth > MAX_NESTING -> null
        this is JsonArray -> firstNotNullOfOrNull { it.firstImageUrl(depth + 1) }
        this is JsonObject -> this["url"].firstImageUrl(depth + 1) ?: this["contentUrl"].firstImageUrl(depth + 1)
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
    private fun JsonElement?.asInstructions(depth: Int = 0): List<String> = when {
        depth > MAX_NESTING -> emptyList()
        this is JsonArray -> flatMap { it.asInstructions(depth + 1) }
        this is JsonObject -> {
            val nested = this["itemListElement"]
            if (nested != null) {
                nested.asInstructions(depth + 1)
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
