package com.fridgewizard.app

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Geri davranışının manifest tarafındaki guard'ı (issue #16, ADR-0014).
 *
 * `enableOnBackInvokedCallback` tek satırlık bir onaydır ve kaybolduğunda
 * hiçbir test kırılmaz: uygulama çalışmaya devam eder, yalnız Android 13+
 * cihazlarda geri hareketinin önizleme animasyonu sessizce kaybolur. Bu tür
 * "sessizce geri alınabilen" kararlar metin düzeyinde sabitlenir.
 */
class NavigationManifestTest {

    private val manifest: String by lazy {
        val file = File("src/main/AndroidManifest.xml")
        assertTrue("manifest bulunamadı: ${file.absolutePath}", file.exists())
        file.readText()
    }

    /**
     * Yorumları atılmış manifest.
     *
     * Kapı ham metin sayıyor ve bu, **yorumun içinde geçen** bir etiketi de
     * beyan sanıyordu. Ölçüldü (issue #164): manifeste eklenen bir alıcının
     * yorumunda `<intent-filter>` kelimesi geçtiği için kapı kırmızıya döndü —
     * oysa alıcının filtresi yoktu, hatta yorumun söylediği şey tam olarak
     * "filtre yok"tu.
     *
     * Yön güvenliydi (kapı gevşemedi, gereksiz sıkıldı) ama zararı gerçek:
     * yanlış yere kırmızıya dönen bir kapı, bir dahaki sefere "yine yanlış
     * alarmdır" diye geçiştirilir. Yorumlar ayıklanınca kapı yalnız gerçek
     * beyanları sayıyor; yorumdaki metin zaten hiçbir davranış üretmiyor.
     */
    private val declarations: String by lazy {
        manifest.replace(XML_COMMENT, "")
    }

    @Test
    fun `predictive back opt-in manifestte acik`() {
        assertTrue(
            "Uygulama predictive back'e katılmalı (ADR-0014 Karar 5).",
            manifest.contains("""android:enableOnBackInvokedCallback="true""""),
        )
    }

    /**
     * Opt-in'in ön koşulu: geri davranışının tamamı `OnBackPressedDispatcher`
     * üzerinden akmalı. `onBackPressed()` ezmesi bayrakla birlikte **hiç
     * çağrılmaz** hâle gelir; ezme geri gelirse davranış sessizce ölür.
     */
    @Test
    fun `onBackPressed ezmesi yok`() {
        val overrides = File("src/main/java")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("override fun onBackPressed(") }
            .map { it.name }
            .toList()

        assertTrue(
            "onBackPressed() ezmesi bulundu: $overrides. enableOnBackInvokedCallback " +
                "açıkken bu metot çağrılmaz; geri davranışı OnBackPressedCallback'e taşınmalı.",
            overrides.isEmpty(),
        )
    }

    /** Bir hedefin niyet filtresi yok: deep link MVP'de bilinçli olarak dışarıda (ADR-0014 Karar 6). */
    @Test
    fun `launcher disinda intent filter yok`() {
        val filterCount = Regex("<intent-filter").findAll(declarations).count()
        assertTrue(
            "Manifeste yeni bir intent-filter eklenmiş. Deep link kararı ADR-0014 " +
                "Karar 6'da ertelendi; açılacaksa o karar güncellenmeli ve geri yığını " +
                "sentezleme davranışı test edilmeli.",
            filterCount == 1,
        )
        assertFalse(
            "Manifeste <data> (deep link) girdisi eklenmiş; ADR-0014 Karar 6 güncellenmeli.",
            declarations.contains("<data "),
        )
    }

    /**
     * Yorum ayıklayıcısının kendi kör noktası: bozulursa yukarıdaki test
     * ham metni sayan eski hâline döner ve **bunu hiç söylemez**. Aynı kalıp
     * deponun `ScreenGateCoverageTest` ve `CiTestCoverageTest` kapılarında da
     * var — ayrıştırıcı sessizce bozulduğunda kapı yeşil ya da yanlış yerde
     * kırmızı kalır.
     */
    @Test
    fun `yorum ayiklayici calisiyor`() {
        assertTrue(
            "Manifestte hiç XML yorumu yok; ayıklayıcı ölçülemiyor.",
            manifest.contains("<!--"),
        )
        assertFalse(
            "Yorumlar ayıklanmamış; XML_COMMENT deseni bozulmuş olabilir.",
            declarations.contains("<!--"),
        )
        assertTrue(
            "Ayıklama gerçek beyanları da silmiş; desen fazla açgözlü olabilir.",
            declarations.contains("<activity") && declarations.contains("<receiver"),
        )
    }

    private companion object {
        /**
         * XML yorumu. `.*?` isteksiz: açgözlü olsaydı ilk `<!--` ile son
         * `-->` arasındaki **her şeyi** — aradaki gerçek beyanlarla birlikte —
         * silerdi ve kapı hiçbir şey sayamaz hâle gelirdi. Üstteki
         * "beyanlar duruyor" iddiası tam olarak bunu ölçüyor.
         */
        val XML_COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    }
}
