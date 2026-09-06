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
        is JsonPrimitive -> contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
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

    private fun JsonElement?.asServings(): Int? {
        val raw = when (this) {
            is JsonArray -> firstNotNullOfOrNull { it.asText() }
            else -> asText()
        } ?: return null
        return FIRST_NUMBER.find(raw)?.value?.toIntOrNull()?.takeIf { it > 0 }
    }

    /** ISO-8601 süreyi dakikaya çevirir; gün bileşeni de sayılır. */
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
        return total.toInt().takeIf { it > 0 }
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
