package com.fridgewizard.app.store

import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Play "öne çıkan görsel"ini (1024×500) TR ve EN olarak üretir (issue #8).
 *
 * **Metinler uydurulmuyor, okunuyor.** Başlık ve kısa açıklama
 * `docs/store-listing.md`'deki bloklardan geliyor — mağaza kaydına
 * kopyalanacak metinlerin kendisi. Buraya elle yazılsaydı iki kopya olur ve
 * biri sessizce eskirdi; `StoreListingTest` de yalnız belgedekini denetlediği
 * için eskiyen kopya görselin üstünde kalırdı.
 *
 * **Alfa kanalı yok ve bu bir tercih değil, kural.** Play öne çıkan görselde
 * JPEG ya da **24-bit** PNG istiyor; saydamlık kabul edilmiyor. Görsel bu
 * yüzden [BufferedImage.TYPE_INT_RGB] ile çiziliyor — sonradan alfa "silmek"
 * yerine baştan hiç var olmuyor. Üretici yazdığı dosyayı geri okuyup bunu
 * denetliyor.
 *
 * **Zemin neden marka yeşili.** Mağaza ikonunun zemini beyaz (launcher'la aynı
 * marka). Öne çıkan görsel de beyaz olsaydı Play'in açık temalı arayüzünde
 * kenarı kaybolurdu; koyu yeşil zemin hem kontrast veriyor hem ikonu beyaz bir
 * karo içinde öne çıkarıyor.
 *
 * **Kenar boşluğu.** Play bu görseli bazı yerleşimlerde kırpıyor; içerik
 * [SAFE_MARGIN_PX] içine alınmadı, **onun dışına taşmıyor**. Kırpma kenardan
 * yediğinde metin değil boşluk gidiyor.
 *
 * **Bu bir test değil, bir üreticidir** — [StoreIconGenerator] ile aynı
 * sözleşme ve aynı komut:
 *
 * ```
 * gradlew.bat :app:recordRoborazziDebug --tests "com.fridgewizard.app.store.*"
 * ```
 *
 * Tipografi uygulamanınkiyle **birebir aynı değil**: burada JVM'in mantıksal
 * `SansSerif` ailesi kullanılıyor. Uygulamada özel font yok (`res/font` boş),
 * yani ikisi de platformun varsayılan sans'ı — ama render eden motorlar farklı.
 * Bu görsel bir ekran görüntüsü değil, bir afiş; birebir eşleşme aranmıyor.
 */
class StoreFeatureGraphicGenerator {

    private val listing: String by lazy {
        val file = File(StoreLogoSource.REPO_ROOT, "docs/store-listing.md")
        assertTrue("mağaza metinleri bulunamadı: ${file.absolutePath}", file.isFile)
        file.readText()
    }

    @Test
    fun featureGraphic() {
        assumeTrue(System.getProperty("roborazzi.test.record") == "true")

        // Kırpılmış logo: ham hâli kullanıldığında logo, beyaz karonun
        // ortasında karonun üçte biri kadar kalıyordu (ilk üretimde görüldü).
        val logo = StoreLogoSource.croppedLogo()

        LANGUAGES.forEach { language ->
            val image = render(
                title = block("store:title-${language.tag}"),
                tagline = block("store:short-${language.tag}"),
                logo = logo,
            )

            val output = File(
                StoreLogoSource.REPO_ROOT,
                "app/${StoreLogoSource.OUTPUT_DIR}/feature_graphic_${language.tag}.png",
            )
            output.parentFile?.mkdirs()
            ImageIO.write(image, "png", output)

            val written = ImageIO.read(output)
            assertEquals(
                "${language.tag} öne çıkan görsel genişliği",
                StoreAssetSpec.FEATURE_GRAPHIC_WIDTH_PX,
                written.width,
            )
            assertEquals(
                "${language.tag} öne çıkan görsel yüksekliği",
                StoreAssetSpec.FEATURE_GRAPHIC_HEIGHT_PX,
                written.height,
            )
            assertTrue(
                "${language.tag}: öne çıkan görselde alfa kanalı var; Play saydamlık kabul etmiyor",
                !written.colorModel.hasAlpha(),
            )
        }
    }

    private fun render(title: String, tagline: String, logo: BufferedImage): BufferedImage {
        val width = StoreAssetSpec.FEATURE_GRAPHIC_WIDTH_PX
        val height = StoreAssetSpec.FEATURE_GRAPHIC_HEIGHT_PX
        val canvas = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = canvas.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(
                RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON,
            )
            g.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC,
            )

            g.color = BRAND_PRIMARY
            g.fillRect(0, 0, width, height)

            drawLogoTile(g, logo)
            drawText(g, title, tagline)
        } finally {
            g.dispose()
        }
        return canvas
    }

    /** İkon, beyaz yuvarlatılmış bir karo içinde — mağaza ikonuyla aynı zemin. */
    private fun drawLogoTile(g: Graphics2D, logo: BufferedImage) {
        val tileY = (StoreAssetSpec.FEATURE_GRAPHIC_HEIGHT_PX - TILE_PX) / 2
        g.color = Color.WHITE
        g.fill(
            RoundRectangle2D.Float(
                SAFE_MARGIN_PX.toFloat(),
                tileY.toFloat(),
                TILE_PX.toFloat(),
                TILE_PX.toFloat(),
                TILE_CORNER_PX.toFloat(),
                TILE_CORNER_PX.toFloat(),
            ),
        )

        // Logo karonun içinde, kendi kenar boşluğuyla; karonun köşeleri yuvarlak
        // olduğu için tam kenara dayanmak köşelerde kırpılma riski demek.
        val inset = (TILE_PX * LOGO_INSET_RATIO).toInt()
        val box = TILE_PX - 2 * inset
        val scale = box.toDouble() / maxOf(logo.width, logo.height)
        val drawWidth = (logo.width * scale).toInt()
        val drawHeight = (logo.height * scale).toInt()
        g.drawImage(
            logo,
            SAFE_MARGIN_PX + inset + (box - drawWidth) / 2,
            tileY + inset + (box - drawHeight) / 2,
            drawWidth,
            drawHeight,
            null,
        )
    }

    private fun drawText(g: Graphics2D, title: String, tagline: String) {
        val left = SAFE_MARGIN_PX + TILE_PX + TEXT_GAP_PX
        val available = StoreAssetSpec.FEATURE_GRAPHIC_WIDTH_PX - SAFE_MARGIN_PX - left

        val titleFont = g.fitTitle(title, available)
        val titleMetrics = g.getFontMetrics(titleFont)

        val taglineFont = Font(Font.SANS_SERIF, Font.PLAIN, TAGLINE_SIZE_PX)
        val taglineLines = g.getFontMetrics(taglineFont).wrap(tagline, available)
        val taglineLeading = (TAGLINE_SIZE_PX * LINE_HEIGHT_RATIO).toInt()

        // Blok dikeyde ortalanıyor: başlık + boşluk + satırlar tek bir kütle.
        val blockHeight = titleMetrics.height + TITLE_GAP_PX + taglineLines.size * taglineLeading
        var baseline = (StoreAssetSpec.FEATURE_GRAPHIC_HEIGHT_PX - blockHeight) / 2 +
            titleMetrics.ascent

        g.color = Color.WHITE
        g.font = titleFont
        g.drawString(title, left, baseline)
        baseline += titleMetrics.descent + TITLE_GAP_PX

        g.color = TAGLINE_COLOR
        g.font = taglineFont
        taglineLines.forEach { line ->
            baseline += taglineLeading
            g.drawString(line, left, baseline)
        }
    }

    /**
     * Başlığı **tek satırda** tutan en büyük punto.
     *
     * İlk üretimde punto sabitti ve "Buzdolabı Sihirbazı" görselin sağ
     * kenarından taştı — son harf kesilmişti. Başlık sarılamaz (iki satıra
     * bölünmüş bir uygulama adı afişte kötü durur), o yüzden **küçültülüyor**.
     *
     * Alt sınır var: [MIN_TITLE_SIZE_PX]'in altına inmek, başlığı açıklama
     * metniyle aynı ağırlığa düşürürdü. Oraya kadar inen bir başlık zaten
     * mağaza kaydına sığmayacak kadar uzundur ve düzeltilmesi gereken yer
     * `docs/store-listing.md`'dir — `StoreListingTest` de 30 karakterde
     * durduruyor.
     */
    private fun Graphics2D.fitTitle(title: String, maxWidth: Int): Font {
        var size = TITLE_SIZE_PX
        while (size > MIN_TITLE_SIZE_PX) {
            val candidate = Font(Font.SANS_SERIF, Font.BOLD, size)
            if (getFontMetrics(candidate).stringWidth(title) <= maxWidth) return candidate
            size -= 2
        }
        return Font(Font.SANS_SERIF, Font.BOLD, MIN_TITLE_SIZE_PX)
    }

    /** Basit sözcük sarma; ölçü fontun kendi metriklerinden geliyor. */
    private fun java.awt.FontMetrics.wrap(text: String, maxWidth: Int): List<String> {
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        text.split(' ').forEach { word ->
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (stringWidth(candidate) <= maxWidth || current.isEmpty()) {
                current = StringBuilder(candidate)
            } else {
                lines += current.toString()
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        return lines
    }

    /** [StoreListingTest] ile aynı blok biçimi; metnin tek kaynağı belge. */
    private fun block(id: String): String {
        val opening = "```$id"
        val start = listing.indexOf(opening)
        assertTrue("blok bulunamadı: $opening (docs/store-listing.md)", start >= 0)
        val bodyStart = listing.indexOf('\n', start) + 1
        val end = listing.indexOf("\n```", bodyStart)
        assertTrue("blok kapatılmamış: $opening", end > bodyStart)
        return listing.substring(bodyStart, end).trim()
    }

    private data class StoreLanguage(val tag: String)

    private companion object {
        /** Mağaza kaydı iki dilde açılıyor (issue #27). */
        val LANGUAGES = listOf(StoreLanguage("tr"), StoreLanguage("en"))

        /** `BrandLightPrimary` (`ui/theme/Color.kt`) — aynı yeşil. */
        val BRAND_PRIMARY = Color(0x2A, 0x6E, 0x2E)

        /** Beyazın biraz altı: başlıkla açıklama arasında hiyerarşi kurar. */
        val TAGLINE_COLOR = Color(0xDC, 0xEF, 0xDC)

        const val SAFE_MARGIN_PX = 56
        const val TILE_PX = 300
        const val TILE_CORNER_PX = 64
        const val LOGO_INSET_RATIO = 0.06
        const val TEXT_GAP_PX = 56
        const val TITLE_SIZE_PX = 68
        const val MIN_TITLE_SIZE_PX = 40
        const val TITLE_GAP_PX = 20
        const val TAGLINE_SIZE_PX = 32
        const val LINE_HEIGHT_RATIO = 1.35
    }
}
