package com.fridgewizard.app.store

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertTrue

/**
 * Mağaza varlıklarının ortak logo kaynağı (issue #8).
 *
 * **Neden launcher ikonu değil.** `ic_launcher_foreground` vektör değil,
 * yoğunluk kovalarına serpilmiş raster webp ve en büyük hâli `xxxhdpi`'de
 * **432×432**. Play mağaza ikonunda 512 istiyor; o kaynaktan üretmek büyütme
 * (upscale) demek. Ölçüldü, varsayılmadı — kaynağın yeterliliği
 * [StoreAssetSpecTest] tarafından ayrıca kapıya bağlandı.
 *
 * **Neden kırpılıyor.** Kaynak görselde logo kareye ortalanmış değil ve
 * çevresinde geniş saydam boşluk var. Kırpılmadan kullanıldığında görselin
 * içinde küçücük kalıyor — bu, öne çıkan görselin ilk üretiminde fiilen
 * görüldü: logo, beyaz karonun ortasında karonun üçte biri kadardı.
 *
 * Kırpma **tek yerde** duruyor çünkü iki üretici de aynı şeye ihtiyaç duyuyor.
 * Ayrı ayrı yazılsaydı biri düzeltilir, diğeri eski hâlinde kalırdı — ve fark
 * yalnız mağaza kaydında görünürdü.
 */
internal object StoreLogoSource {

    /**
     * Testler `:app` dizininden koşar; depo kökü bir üstte
     * (`ToolchainVersionConsistencyTest` ile aynı varsayım).
     */
    val REPO_ROOT = File("..")

    /** Mağaza varlıklarının kaynak logosu: 1024×1024, saydam zemin. */
    const val SOURCE_LOGO = "docs/images/fridge_wizard_logo_transparent.png"

    /** Ekran görüntüsü üreticisiyle aynı klasör: tek komut, tek çıktı yeri. */
    const val OUTPUT_DIR = "build/outputs/store-screenshots"

    /**
     * Kenar yumuşatma artığını kırpma kutusuna katmayan eşik.
     *
     * Sıfır olsaydı **neredeyse saydam** pikseller kutuyu görünmez biçimde
     * büyütür ve kırpma hiçbir işe yaramamış olurdu.
     */
    private const val ALPHA_THRESHOLD = 8

    /** Kaynağı okur ve opak piksellerin sınırlayıcı kutusuna kırpar. */
    fun croppedLogo(): BufferedImage {
        val file = File(REPO_ROOT, SOURCE_LOGO)
        assertTrue("mağaza logosu bulunamadı: ${file.absolutePath}", file.isFile)
        return ImageIO.read(file).cropToOpaqueBounds()
    }

    private fun BufferedImage.cropToOpaqueBounds(): BufferedImage {
        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1

        for (y in 0 until height) {
            for (x in 0 until width) {
                val alpha = (getRGB(x, y) ushr 24) and 0xFF
                if (alpha > ALPHA_THRESHOLD) {
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                }
            }
        }

        assertTrue(
            "kaynak görselde opak piksel bulunamadı: $SOURCE_LOGO",
            maxX >= minX && maxY >= minY,
        )
        return getSubimage(minX, minY, maxX - minX + 1, maxY - minY + 1)
    }
}
