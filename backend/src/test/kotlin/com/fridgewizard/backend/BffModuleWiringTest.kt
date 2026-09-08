package com.fridgewizard.backend

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [bffModule]'ün her yeteneğinin `main()` içinde **gerçekten bağlandığını**
 * denetler (issue #150).
 *
 * ## Kapının doğduğu kusur
 *
 * `bffModule`'ün isteğe bağlı parametreleri `null` varsayılanlı ve gerekçesi
 * iyi: uç noktayı umursamayan bir test onu kurmak zorunda kalmasın. Ama o
 * varsayılan **üretimde de** geçerli ve `main()` bir parametreyi geçmeyi
 * unutursa yetenek sessizce yayımlanmıyor — hiçbir şey kırılmadan.
 *
 * Bu tam olarak oldu. `recipeImporter` hiç geçilmemişti, yani
 * `/api/v1/recipes/import` üretimde **hiç var olmadı**. Zincirin dört halkası
 * ayrı ayrı yazıldı ve her birinin testleri yeşildi:
 *
 * | Halka | Issue | Testleri |
 * |---|---|---|
 * | Sunucu rotası | #174 | ✅ `RecipeImportRouteTest` — `bffModule`'ü kendisi kuruyor, importer'ı **elle** geçiyor |
 * | İstemci veri katmanı | #182 | ✅ `RemoteRecipeImportRepositoryTest` — MockEngine'e karşı |
 * | Ayrıştırıcı | #183 | ✅ `ImportedIngredientParserTest` |
 * | Önizleme ekranı | #184 | ✅ `ImportPreviewViewModelTest` |
 *
 * Dördü de yeşil, uçtan uca **404**. Rota testinin importer'ı elle geçmesi
 * kusuru görünmez kılan şeyin ta kendisiydi: test, üretimin kurmadığı bir
 * dünyayı kuruyordu.
 *
 * Aile benzerliği açık — `CLAUDE.md` § *"skipped ≠ success"* bir katman
 * yukarıda aynı şeyi anlatıyor: `Backend Deploy` 39 koşu yeşildi ve
 * `backend-deploy` işi hepsinde atlanmıştı. Burada da her parça yeşil, bütün
 * çalışmıyor.
 *
 * ## Kapının ölçmediği
 *
 * Bağlantının **doğru** olduğunu değil, **var** olduğunu ölçüyor: `main()`
 * parametreye adıyla bir değer geçiyor mu. Metin düzeyinde çalışıyor çünkü
 * `main()` bir sunucu başlatıyor ve testte çağrılamaz.
 */
class BffModuleWiringTest {

    /**
     * Satır sonları normalize ediliyor: depo Windows'ta CRLF, CI'da LF ile
     * checkout ediliyor. Normalize edilmeseydi çapalar yalnız bir platformda
     * eşleşir, kapı diğerinde **yanlış yere** kırmızıya dönerdi.
     */
    private val source: String by lazy {
        val file = File("src/main/kotlin/com/fridgewizard/backend/Application.kt")
        assertTrue("Application.kt bulunamadı: ${file.absolutePath}", file.isFile)
        file.readText().replace("\r\n", "\n")
    }

    /** `bffModule` tanımının parametre listesi. */
    private val moduleParameters: List<String> by lazy {
        val start = source.indexOf(MODULE_ANCHOR)
        assertTrue(
            "'$MODULE_ANCHOR' bulunamadı. İmza değiştiyse bu kapı boş bir listeyi " +
                "tarar ve her şeyi bağlı sayardı.",
            start >= 0,
        )
        val body = source.substring(start, source.indexOf("\n) {", start).takeIf { it > start } ?: source.length)
        PARAMETER.findAll(body).map { it.groupValues[1] }.toList()
    }

    /** `main()` içindeki `bffModule(...)` çağrısında adıyla geçilen argümanlar. */
    private val wiredArguments: Set<String> by lazy {
        val start = source.indexOf(CALL_ANCHOR)
        assertTrue(
            "'$CALL_ANCHOR' çağrısı bulunamadı. `main()` artık bffModule'ü başka " +
                "türlü kuruyorsa bu kapı güncellenmeli.",
            start >= 0,
        )
        val end = source.indexOf("\n    }.start(", start).takeIf { it > start } ?: source.length
        ARGUMENT.findAll(source.substring(start, end)).map { it.groupValues[1] }.toSet()
    }

    @Test
    fun `tarayici bozulmadi`() {
        // Ayrıştırıcı bozulursa aşağıdaki test boş listelerle yeşil kalırdı.
        assertTrue(
            "bffModule parametreleri okunamadı: $moduleParameters",
            moduleParameters.size >= 6,
        )
        assertTrue(
            "Beklenen bir parametre yok: $moduleParameters",
            "recipeGenerator" in moduleParameters,
        )
        assertTrue(
            "main() çağrısında hiç argüman okunamadı: $wiredArguments",
            wiredArguments.size >= 6,
        )
    }

    @Test
    fun `bffModule parametrelerinin hepsi mainde baglaniyor`() {
        val unwired = (moduleParameters - wiredArguments - DELIBERATELY_UNWIRED.keys).sorted()

        assertEquals(
            "Şu yetenekler bffModule'de tanımlı ama main() onları geçmiyor: $unwired.\n" +
                "Varsayılanları null olduğu için uç noktaları üretimde sessizce " +
                "yayımlanmaz — hiçbir test kırılmadan. Ya main()'de bağlanmalı ya da " +
                "bu testteki DELIBERATELY_UNWIRED listesine gerekçesiyle yazılmalı " +
                "(issue #150).",
            emptyList<String>(),
            unwired,
        )
    }

    /**
     * Liste **daralmalı, genişlememeli**: bağlanmış bir yetenek listede
     * kalırsa satır hem işlevsiz olur hem de okuyana *"bu üretimde kapalı"*
     * der — oysa açık.
     */
    @Test
    fun `bilerek baglanmayan listesinde gereksiz satir yok`() {
        val redundant = DELIBERATELY_UNWIRED.keys.filter { it in wiredArguments }.sorted()

        assertEquals(
            "Şu yetenekler main()'de bağlanıyor ama 'bilerek bağlanmadı' listesinde: " +
                "$redundant. Satır hem işlevsiz hem yanıltıcı; silinmeli.",
            emptyList<String>(),
            redundant,
        )
    }

    private companion object {
        const val MODULE_ANCHOR = "fun Application.bffModule("
        const val CALL_ANCHOR = "        bffModule("

        /** `ad: Tip` biçimindeki parametre adları (varsayılanlı olanlar dahil). */
        val PARAMETER = Regex("""^\s{4}(\w+):\s""", RegexOption.MULTILINE)

        /** `ad = deger,` biçiminde adıyla geçilen argümanlar. */
        val ARGUMENT = Regex("""^\s{12}(\w+)\s*=""", RegexOption.MULTILINE)

        /**
         * Üretimde **bilerek** bağlanmayan yetenekler.
         *
         * Bugün boş ve bu iyi haber: her yetenek bağlı. Liste yine de var,
         * çünkü "bağlamamak" da yazılabilir bir karar olmalı — alternatif,
         * kapıyı esnetmek için sessizce parametre silmek olurdu.
         */
        val DELIBERATELY_UNWIRED = emptyMap<String, String>()
    }
}
