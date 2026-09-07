package com.fridgewizard.backend.importer

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ADR-0023 Karar 4'ü **kapıya bağlar** (issue #150, #9).
 *
 * Karar şunu diyor: *"Gizlilik politikası bu iş yayına girmeden önce
 * güncellenir; § 3'e 'bağlantıdan tarif aktarırken' bölümü girer."*
 *
 * Bugün uç nokta üretimde **yayımlanmıyor**: `recipeImporter` varsayılanı
 * `null` ve üretim başlangıcı ona değer vermiyor. Yani politika henüz
 * güncellenmedi ve bu **doğru sıra** — politikanın var olmayan bir özelliği
 * anlatması da yalan olurdu.
 *
 * Tehlike, sıranın ikinci yarısının unutulması: biri üretim başlangıcına
 * `recipeImporter = ...` satırını eklediği gün, kullanıcının bağlantısı
 * sunucuya gitmeye başlar ve politika bundan hiç söz etmez. O satır tek
 * satırlıktır ve kod incelemesinde kolayca gözden kaçar — bu deponun
 * "yazıydı, kapı değildi" kalıbının aynısı.
 *
 * Bu yüzden kural tek yönlü: **uç nokta üretimde açıldıysa** politika (TR+EN)
 * bunu anlatmak zorunda. Kapanırsa kapı kendiliğinden gevşer.
 */
class ImportPrivacyDisclosureTest {

    private val repoRoot = File("..")

    private val applicationSource: String by lazy {
        val file = repoRoot.resolve(APPLICATION_PATH)
        assertTrue("kaynak bulunamadı: ${file.absolutePath}", file.isFile)
        file.readText()
    }

    /**
     * Üretim başlangıcındaki `bffModule(...)` çağrısı.
     *
     * Çapalar **doğrulanıyor**: `substringAfter` ayraç yoksa dizenin tamamını
     * döndürür ve kapı sessizce fonksiyon **tanımını** da tarayarak yanlış
     * cevap verirdi. Aynı tuzak `CiTestCoverageTest`'te bir kez gerçekleşti.
     */
    private val productionStartup: String by lazy {
        listOf(STARTUP_BEGIN, STARTUP_END).forEach { anchor ->
            assertTrue(
                "$APPLICATION_PATH içinde '$anchor' çapası yok. Başlangıç kodu " +
                    "değiştiyse bu kapıdaki çapalar da güncellenmeli; yoksa kapı " +
                    "yanlış bölümü tarar ve sessizce yeşil kalır.",
                applicationSource.contains(anchor),
            )
        }
        applicationSource.substringAfter(STARTUP_BEGIN).substringBefore(STARTUP_END)
    }

    @Test
    fun `capalar dogru bolumu ayiriyor`() {
        // Ayrıştırıcı bozulursa aşağıdaki kural her durumda yeşil kalırdı.
        assertTrue(
            "Üretim başlangıcında bffModule çağrısı okunamadı.",
            productionStartup.contains("bffModule("),
        )
        assertTrue(
            "Ayrılan bölüm fonksiyon tanımını da kapsıyor; çapa fazla geniş.",
            !productionStartup.contains("fun Application.bffModule"),
        )
    }

    @Test
    fun `ice aktarma uretimde acildiysa gizlilik politikasi bunu anlatiyor`() {
        if (!productionStartup.contains(IMPORTER_ARGUMENT)) return

        POLICIES.forEach { path ->
            val text = repoRoot.resolve(path).readText().lowercase()
            assertTrue(
                "$path bağlantıdan tarif aktarmadan söz etmiyor ama uç nokta " +
                    "üretimde açık. ADR-0023 Karar 4: kullanıcının gönderdiği " +
                    "adres sunucuya gidiyor ve politika bunu yazmak zorunda " +
                    "(issue #9, #150).",
                DISCLOSURE_MARKERS.any { text.contains(it) },
            )
        }
    }

    private companion object {
        const val APPLICATION_PATH = "backend/src/main/kotlin/com/fridgewizard/backend/Application.kt"

        const val STARTUP_BEGIN = "embeddedServer(Netty"
        const val STARTUP_END = ".start(wait = true)"

        const val IMPORTER_ARGUMENT = "recipeImporter ="

        val POLICIES = listOf("docs/gizlilik-politikasi.md", "docs/privacy-policy.md")

        /**
         * Politikanın bu özelliği anlattığına dair işaretler. Liste iki dilli
         * ve **gevşek**: kapının işi metni denetlemek değil, konunun hiç
         * geçmediği durumu yakalamak.
         */
        val DISCLOSURE_MARKERS = listOf("bağlantıdan tarif", "recipe from a link", "import a recipe")
    }
}
