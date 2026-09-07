package com.fridgewizard.app.store

import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Play mağaza ikonunu (512×512) üretir (issue #8).
 *
 * Kaynak ve kırpma gerekçesi [StoreLogoSource]'ta; kısaca: launcher ön planı
 * raster ve en büyük hâli 432 px, yani 512 için **büyütme** gerekirdi.
 *
 * **Zemin beyaz, saydam değil.** Launcher'ın kendi arka planı da beyaz
 * (`ic_launcher_background.xml`), yani mağaza ikonu ile cihazdaki ikon aynı
 * markayı gösteriyor. Saydam bırakmak, ikonun nasıl görüneceğini Play'in
 * zeminine bırakmak olurdu.
 *
 * **Bu bir test değil, bir üreticidir** — `StoreScreenshotGenerator` ile aynı
 * sözleşme. Aynı komutla koşar:
 *
 * ```
 * gradlew.bat :app:recordRoborazziDebug --tests "com.fridgewizard.app.store.*"
 * ```
 *
 * Roborazzi kullanmıyor (saf JVM, `ImageIO`) ama aynı bayrağa bağlandı: mağaza
 * varlıklarının tamamı **tek komutla** üretilsin diye. Bayrak yoksa atlanır.
 *
 * Çıktı `build/` içine yazılır — sürüm kontrolü dışına, ekran görüntüleriyle
 * aynı gerekçeyle: bunlar altın görüntü değil, ihtiyaç oldukça yeniden
 * üretilen mağaza varlıklarıdır.
 *
 * Üretici, yazdığı dosyayı **kendi denetler** (boyut, saydamsızlık, dosya
 * büyüklüğü). Üretip doğrulamamak, `tablet7` profilinin 900 piksel üretip
 * Play'de reddedilmesiyle biten hatanın aynısı olurdu; kusur yine yalnız Play
 * Console'da görünürdü.
 */
class StoreIconGenerator {

    @Test
    fun storeIcon() {
        // Bayrak yoksa üretilecek bir şey yok; sessizce atlanır.
        assumeTrue(System.getProperty("roborazzi.test.record") == "true")

        val icon = StoreLogoSource.croppedLogo()
            .centerOnSquare(StoreAssetSpec.ICON_PX, MARGIN_RATIO)

        val output = File(
            StoreLogoSource.REPO_ROOT,
            "app/${StoreLogoSource.OUTPUT_DIR}/icon_512.png",
        )
        output.parentFile?.mkdirs()
        ImageIO.write(icon, "png", output)

        // Yazılan dosya okunup denetleniyor; bellekteki nesne değil. Aradaki
        // fark, kodlayıcının bir gün boyut ya da renk modeli değiştirmesi.
        val written = ImageIO.read(output)
        assertEquals("mağaza ikonu genişliği", StoreAssetSpec.ICON_PX, written.width)
        assertEquals("mağaza ikonu yüksekliği", StoreAssetSpec.ICON_PX, written.height)
        assertTrue(
            "mağaza ikonunda saydam piksel kaldı; zemin beyaz ve tam opak olmalı",
            written.isFullyOpaque(),
        )
        assertTrue(
            "mağaza ikonu ${output.length() / 1024} KB, Play sınırı " +
                "${StoreAssetSpec.MAX_ICON_BYTES / 1024} KB",
            output.length() <= StoreAssetSpec.MAX_ICON_BYTES,
        )
    }

    /**
     * Kırpılmış logoyu beyaz kare zemine, en-boy oranını koruyarak ortalar.
     *
     * Ölçek **uzun kenardan** hesaplanır; kısa kenardan hesaplansaydı
     * dikdörtgen bir logo kareye sığmaz, kenarlarından taşardı.
     */
    private fun BufferedImage.centerOnSquare(sizePx: Int, marginRatio: Double): BufferedImage {
        val canvas = BufferedImage(sizePx, sizePx, BufferedImage.TYPE_INT_ARGB)
        val g = canvas.createGraphics()
        try {
            g.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC,
            )
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

            g.color = Color.WHITE
            g.fillRect(0, 0, sizePx, sizePx)

            val available = sizePx * (1.0 - 2 * marginRatio)
            val scale = available / max(width, height)
            val drawWidth = (width * scale).roundToInt()
            val drawHeight = (height * scale).roundToInt()
            g.drawImage(
                this,
                (sizePx - drawWidth) / 2,
                (sizePx - drawHeight) / 2,
                drawWidth,
                drawHeight,
                null,
            )
        } finally {
            g.dispose()
        }
        return canvas
    }

    private fun BufferedImage.isFullyOpaque(): Boolean {
        for (y in 0 until height) {
            for (x in 0 until width) {
                if ((getRGB(x, y) ushr 24) and 0xFF != 0xFF) return false
            }
        }
        return true
    }

    private companion object {
        /**
         * Kenar boşluğu oranı (her kenarda). %8, logonun küçük boyutlarda
         * okunur kalmasıyla Play'in kendi köşe yuvarlaması arasında bir denge:
         * sıfır boşluk köşelerin kırpılması riskini doğurur.
         */
        const val MARGIN_RATIO = 0.08
    }
}
