package com.fridgewizard.backend.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ayrıştırıcının **düşmanca** girdideki davranışı (denetim bulgusu K4,
 * 17 Kas 2026).
 *
 * `JsonLdRecipeParserTest` gerçek sitelerin biçimlerini ölçüyor. Buradaki
 * girdiler hiçbir gerçek sitede yok; sayfa saldırganın kendi sunucusundan
 * geldiği için yine de gelebilirler ve kota içinde kalan tek bir istekle
 * sunucuyu kilitleyebiliyorlardı.
 */
class JsonLdRecipeParserHardeningTest {

    private val recipe = """
        {"@type":"Recipe","name":"Mercimek çorbası",
         "recipeIngredient":["1 su bardağı mercimek"],
         "recipeInstructions":[{"@type":"HowToStep","text":"Kaynatın."}]}
    """.trimIndent()

    private fun repeatToSize(unit: String, bytes: Int): String = buildString(bytes + unit.length) {
        while (length < bytes) append(unit)
    }

    /**
     * Eski desen bu girdide karesel çalışıyordu: 400 KB'ta 64 saniye
     * (ölçüldü), 2 MB'ta ~25 dakika. Zaman sınırı bilerek geniş — ölçülen şey
     * milisaniyeler değil, **sınıf**: doğrusal bir tarama bu girdiyi saniyenin
     * altında bitirir, karesel olan bitiremez.
     */
    @Test(timeout = 20_000)
    fun `kapanmayan script etiketi tekrari dogrusal surede biter`() {
        val html = repeatToSize("<script ", RecipeImporter.MAX_PAGE_BYTES)

        assertNull(JsonLdRecipeParser.parse(html))
    }

    /** Aynı kusurun ikinci yüzü: açılış var, `</script>` hiç yok. */
    @Test(timeout = 20_000)
    fun `kapanisi olmayan ld+json etiketi tekrari dogrusal surede biter`() {
        val html = repeatToSize("""<script type="application/ld+json">""", RecipeImporter.MAX_PAGE_BYTES)

        assertNull(JsonLdRecipeParser.parse(html))
    }

    /** Açılış etiketi sınırı aşan (ama sonunda kapanan) tekrar da karesel olmamalı. */
    @Test(timeout = 20_000)
    fun `cok uzun acilis etiketi tekrari dogrusal surede biter`() {
        val html = repeatToSize("<script ", RecipeImporter.MAX_PAGE_BYTES) + ">" + "</script>"

        assertNull(JsonLdRecipeParser.parse(html))
    }

    /**
     * Çöp, ardından gelen gerçek bloğu **gizlememeli**: kapanmış sıradan
     * script'ler atlanır ve tarama devam eder.
     */
    @Test
    fun `siradan scriptlerden sonra gelen tarif bulunur`() {
        val noise = "<script>var a = 1;</script>\n".repeat(5_000)
        val html = """$noise<script type="application/ld+json">$recipe</script>"""

        assertEquals("Mercimek çorbası", JsonLdRecipeParser.parse(html)?.title)
    }

    /**
     * Bir script'in **içeriğinde** geçen etiket metni blok değildir: HTML'de
     * script içeriği ilk `</script`'e kadar sürer ve tarayıcı da içteki metni
     * etiket olarak görmez. Eski desen dıştaki `<script>`'i atlayıp içteki
     * metni blok sanıyordu ve bu sayfadan "tarif" okuyordu.
     */
    @Test
    fun `javascript dizesi icindeki etiket metni blok sayilmaz`() {
        val html = """<script>var s = '<script type="application/ld+json">$recipe</script>';</script>"""

        assertNull(JsonLdRecipeParser.parse(html))
    }

    @Test
    fun `kapanis etiketinin yazimi ayristirmayi bozmaz`() {
        val html = """<SCRIPT type="application/ld+json">$recipe</SCRIPT >"""

        assertEquals("Mercimek çorbası", JsonLdRecipeParser.parse(html)?.title)
    }

    /**
     * Binlerce seviye iç içe dizi `StackOverflowError`'a götürürdü. O bir
     * `Exception` değil `Error`'dır; ayrıştırıcının "hiçbir zaman istisna
     * fırlatmaz" sözü onu kapsamıyordu.
     */
    @Test
    fun `asiri ic ice veri yigini tasirmaz`() {
        val depth = 50_000
        val nested = "[".repeat(depth) + "]".repeat(depth)
        val html = """<script type="application/ld+json">$nested</script>"""

        assertNull(JsonLdRecipeParser.parse(html))
    }

    /**
     * Asıl saldırı yüzeyi iç içe **nesneler**. Derin dizileri kotlinx'in kendi
     * ayrıştırıcısı reddediyor ve blok sessizce atlanıyor (yukarıdaki test);
     * derin nesneleri ise yığın dışı okuyabiliyor ve ağacı bize sağlam
     * veriyor. Özyinelemeli okuyucularımız (`@value`, `itemListElement`,
     * `url`, `@graph`) o ağaçta sınırsız inseydi `StackOverflowError`
     * ayrıştırıcının `runCatching`'inin **dışında** fırlardı.
     */
    private fun nestedObject(key: String, depth: Int, leaf: String): String =
        """{"$key":""".repeat(depth) + leaf + "}".repeat(depth)

    @Test
    fun `tarifin alanlarindaki asiri ic ice nesne yigini tasirmaz`() {
        val depth = 50_000
        val ingredient = nestedObject("@value", depth, "\"un\"")
        val steps = nestedObject("itemListElement", depth, "\"karıştır\"")
        val image = nestedObject("url", depth, "\"https://ornek.test/a.jpg\"")
        val html = """<script type="application/ld+json">""" +
            """{"@type":"Recipe","name":"Derin","recipeIngredient":[$ingredient],""" +
            """"recipeInstructions":$steps,"image":$image}""" +
            "</script>"

        val parsed = JsonLdRecipeParser.parse(html)

        // Tarif bulunur ama okunamayan alanlar boş kalır; kullanılabilir değildir.
        assertEquals("Derin", parsed?.title)
        assertEquals(emptyList<String>(), parsed?.ingredients)
        assertEquals(emptyList<String>(), parsed?.steps)
        assertNull(parsed?.imageUrl)
        assertTrue(parsed?.isUsable == false)
    }

    @Test
    fun `asiri ic ice graph yigini tasirmaz`() {
        val graph = nestedObject("@graph", 50_000, """{"@type":"Recipe","name":"Gizli"}""")
        val html = """<script type="application/ld+json">$graph</script>"""

        assertNull(JsonLdRecipeParser.parse(html))
    }

    /**
     * Çıktı, indirme sınırından bağımsız olarak tavanlıdır: 2 MB'lık bir sayfa
     * on binlerce satır taşıyabilir ve hepsi istemcinin veritabanına giderdi.
     */
    @Test
    fun `liste ve metin uzunluklari tavanlanir`() {
        val ingredients = (1..1_000).joinToString(",") { "\"malzeme $it\"" }
        val longStep = "a".repeat(10_000)
        val html = """
            <script type="application/ld+json">
            {"@type":"Recipe","name":"${"b".repeat(1_000)}",
             "recipeIngredient":[$ingredients],
             "recipeInstructions":["$longStep"]}
            </script>
        """.trimIndent()

        val parsed = JsonLdRecipeParser.parse(html)!!

        assertEquals(200, parsed.ingredients.size)
        assertEquals("malzeme 1", parsed.ingredients.first())
        assertEquals(300, parsed.title.length)
        assertEquals(4_000, parsed.steps.single().length)
    }
}
