package com.fridgewizard.backend.importer

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

/**
 * JSON-LD tarif ayrıştırıcısının kapısı (issue #150, ADR-0023).
 *
 * Fikstürler gerçek dünyanın **biçim çeşitliliğini** taklit ediyor: aynı veriyi
 * siteler tekil nesne, dizi ve `@graph` olarak yayımlıyor, `@type` dizi
 * olabiliyor, adımlar düz metin / `HowToStep` / `HowToSection` gelebiliyor.
 * Biri atlanırsa o siteler sessizce "tarif bulunamadı" der — ve bu, ayrıştırma
 * işinin en pahalı hata biçimi: kullanıcı sayfanın desteklenmediğini sanır.
 */
class JsonLdRecipeParserTest {

    private fun page(ldJson: String): String = """
        <!doctype html><html><head>
        <title>Bir tarif sitesi</title>
        <script type="application/ld+json">$ldJson</script>
        </head><body><p>Gövde</p></body></html>
    """.trimIndent()

    private val fullRecipe = """
        {
          "@context": "https://schema.org",
          "@type": "Recipe",
          "name": "Fırında sebzeli güveç",
          "description": "Tek kapta pişen doyurucu bir güveç.",
          "image": "https://ornek.test/guvec.jpg",
          "recipeYield": "4 porsiyon",
          "prepTime": "PT15M",
          "cookTime": "PT35M",
          "totalTime": "PT50M",
          "recipeIngredient": ["3 adet domates", "200 g kaşar peyniri"],
          "recipeInstructions": [
            {"@type": "HowToStep", "text": "Sebzeleri doğrayın."},
            {"@type": "HowToStep", "text": "Fırında 35 dakika pişirin."}
          ]
        }
    """.trimIndent()

    @Test
    fun `tam bir tarif tum alanlariyla okunur`() {
        val recipe = JsonLdRecipeParser.parse(page(fullRecipe))!!

        assertEquals("Fırında sebzeli güveç", recipe.title)
        assertEquals("Tek kapta pişen doyurucu bir güveç.", recipe.description)
        assertEquals("https://ornek.test/guvec.jpg", recipe.imageUrl)
        assertEquals(4, recipe.servings)
        assertEquals(15, recipe.prepTimeMinutes)
        assertEquals(35, recipe.cookTimeMinutes)
        assertEquals(50, recipe.totalTimeMinutes)
        assertEquals(listOf("3 adet domates", "200 g kaşar peyniri"), recipe.ingredients)
        assertEquals(listOf("Sebzeleri doğrayın.", "Fırında 35 dakika pişirin."), recipe.steps)
        assertTrue(recipe.isUsable)
    }

    // ── Sarmal biçimleri ────────────────────────────────────────────────────

    @Test
    fun `dizi icindeki tarif bulunur`() {
        val html = page("""[{"@type":"WebSite","name":"Site"}, $fullRecipe]""")

        assertEquals("Fırında sebzeli güveç", JsonLdRecipeParser.parse(html)?.title)
    }

    @Test
    fun `graph icindeki tarif bulunur`() {
        val html = page("""{"@context":"https://schema.org","@graph":[{"@type":"WebSite"}, $fullRecipe]}""")

        assertEquals("Fırında sebzeli güveç", JsonLdRecipeParser.parse(html)?.title)
    }

    @Test
    fun `tip dizisi icindeki Recipe taninir`() {
        val html = page(fullRecipe.replace("\"@type\": \"Recipe\"", "\"@type\": [\"Recipe\",\"NewsArticle\"]"))

        assertEquals("Fırında sebzeli güveç", JsonLdRecipeParser.parse(html)?.title)
    }

    @Test
    fun `birden fazla ld+json blogundan tarif olani secilir`() {
        val html = """
            <html><head>
            <script type="application/ld+json">{"@type":"Organization","name":"Yayıncı"}</script>
            <script type="application/ld+json">$fullRecipe</script>
            </head><body></body></html>
        """.trimIndent()

        assertEquals("Fırında sebzeli güveç", JsonLdRecipeParser.parse(html)?.title)
    }

    /** Nitelik sırası ve tırnak biçimi siteden siteye değişiyor. */
    @Test
    fun `script niteliklerinin bicimi ayristirmayi bozmaz`() {
        val html = """<script data-x="1" TYPE='application/ld+json' async>$fullRecipe</script>"""

        assertEquals("Fırında sebzeli güveç", JsonLdRecipeParser.parse(html)?.title)
    }

    // ── Adım biçimleri ──────────────────────────────────────────────────────

    @Test
    fun `duz metin adimlar satirlara bolunur`() {
        val html = page(
            fullRecipe.replace(
                Regex(""""recipeInstructions": \[[\s\S]*?\]"""),
                // Lambda'lı aşırı yükleme şart: dize alan `replace`, değiştirme
                // metnindeki `\` ve `$` karakterlerini kaçış olarak yorumluyor ve
                // JSON'daki `\n` sessizce düz bir "n" harfine dönüşüyordu.
                // Fikstürün kendi tuzağıydı; ayrıştırıcı doğruydu.
                { """"recipeInstructions": "Sebzeleri doğrayın.\nFırında pişirin."""" },
            ),
        )

        assertEquals(listOf("Sebzeleri doğrayın.", "Fırında pişirin."), JsonLdRecipeParser.parse(html)?.steps)
    }

    /** Bölümlü tarifler ("Sos için", "Hamur için") tek bir sıraya düzleşir. */
    @Test
    fun `HowToSection icindeki adimlar duzlestirilir`() {
        val sections = """
            "recipeInstructions": [
              {"@type":"HowToSection","name":"Hamur","itemListElement":[
                {"@type":"HowToStep","text":"Unu eleyin."},
                {"@type":"HowToStep","text":"Suyu ekleyin."}
              ]},
              {"@type":"HowToSection","name":"Pişirme","itemListElement":[
                {"@type":"HowToStep","text":"Fırına verin."}
              ]}
            ]
        """.trimIndent()
        val html = page(fullRecipe.replace(Regex(""""recipeInstructions": \[[\s\S]*?\]"""), sections))

        assertEquals(
            listOf("Unu eleyin.", "Suyu ekleyin.", "Fırına verin."),
            JsonLdRecipeParser.parse(html)?.steps,
        )
    }

    @Test
    fun `metni olmayan adimda ad kullanilir`() {
        val html = page(
            fullRecipe.replace(
                Regex(""""recipeInstructions": \[[\s\S]*?\]"""),
                """"recipeInstructions": [{"@type":"HowToStep","name":"Fırını ısıtın"}]""",
            ),
        )

        assertEquals(listOf("Fırını ısıtın"), JsonLdRecipeParser.parse(html)?.steps)
    }

    // ── Alan biçimleri ──────────────────────────────────────────────────────

    @Test
    fun `porsiyon metin icinden okunur`() {
        listOf("4" to 4, "4 servings" to 4, "Yields 6 portions" to 6).forEach { (raw, expected) ->
            val html = page(fullRecipe.replace("\"4 porsiyon\"", "\"$raw\""))
            assertEquals("girdi: $raw", expected, JsonLdRecipeParser.parse(html)?.servings)
        }
    }

    @Test
    fun `porsiyon dizi olarak da gelebilir`() {
        val html = page(fullRecipe.replace("\"4 porsiyon\"", """["4 porsiyon","4"]"""))

        assertEquals(4, JsonLdRecipeParser.parse(html)?.servings)
    }

    @Test
    fun `ISO sure gun ve saat bilesenlerini de sayar`() {
        val html = page(fullRecipe.replace("\"PT15M\"", "\"P1DT2H30M\""))

        assertEquals(24 * 60 + 150, JsonLdRecipeParser.parse(html)?.prepTimeMinutes)
    }

    /** "45 saniye" bir adım süresi; sıfır dakika göstermek yanlış olurdu. */
    @Test
    fun `bir dakikanin altindaki sure yukari yuvarlanir`() {
        val html = page(fullRecipe.replace("\"PT15M\"", "\"PT45S\""))

        assertEquals(1, JsonLdRecipeParser.parse(html)?.prepTimeMinutes)
    }

    @Test
    fun `bicimsiz sure null doner`() {
        val html = page(fullRecipe.replace("\"PT15M\"", "\"15 dakika\""))

        assertNull(JsonLdRecipeParser.parse(html)?.prepTimeMinutes)
    }

    @Test
    fun `ImageObject icindeki adres okunur`() {
        val html = page(
            fullRecipe.replace(
                "\"https://ornek.test/guvec.jpg\"",
                """{"@type":"ImageObject","url":"https://ornek.test/a.jpg"}""",
            ),
        )

        assertEquals("https://ornek.test/a.jpg", JsonLdRecipeParser.parse(html)?.imageUrl)
    }

    /** Release'te cleartext kapalı (ADR-0016): `http` bir görsel sessizce yüklenmezdi. */
    @Test
    fun `cleartext gorsel adresi alinmaz`() {
        val html = page(fullRecipe.replace("https://ornek.test/guvec.jpg", "http://ornek.test/guvec.jpg"))

        assertNull(JsonLdRecipeParser.parse(html)?.imageUrl)
    }

    // ── Bozuk ve desteklenmeyen girdiler: hiçbiri istisna fırlatmamalı ──────

    @Test
    fun `ld+json icermeyen sayfa null doner`() {
        assertNull(JsonLdRecipeParser.parse("<html><body>Tarif yok</body></html>"))
    }

    @Test
    fun `bozuk JSON diger bloklari engellemez`() {
        val html = """
            <script type="application/ld+json">{ bu json değil }</script>
            <script type="application/ld+json">$fullRecipe</script>
        """.trimIndent()

        assertEquals("Fırında sebzeli güveç", JsonLdRecipeParser.parse(html)?.title)
    }

    @Test
    fun `tarif olmayan yapilandirilmis veri null doner`() {
        assertNull(JsonLdRecipeParser.parse(page("""{"@type":"NewsArticle","name":"Haber"}""")))
    }

    @Test
    fun `adsiz tarif kabul edilmez`() {
        assertNull(JsonLdRecipeParser.parse(page("""{"@type":"Recipe","recipeIngredient":["un"]}""")))
    }

    @Test
    fun `bos sayfa ve bos dize null doner`() {
        assertNull(JsonLdRecipeParser.parse(""))
        assertNull(JsonLdRecipeParser.parse(page("")))
    }

    /**
     * Adımsız ya da malzemesiz bir "tarif" kullanıcıya boş bir kart
     * göstermek olurdu; uç nokta bunu desteklenmeyen sayfa sayar.
     */
    @Test
    fun `adimsiz tarif kullanilabilir sayilmaz`() {
        val html = page("""{"@type":"Recipe","name":"Bir şey","recipeIngredient":["un"]}""")

        val recipe = JsonLdRecipeParser.parse(html)!!
        assertEquals("Bir şey", recipe.title)
        assertFalse(recipe.isUsable)
    }
}
