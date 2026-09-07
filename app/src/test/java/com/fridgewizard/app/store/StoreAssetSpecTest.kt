package com.fridgewizard.app.store

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

/**
 * Play mağaza varlıklarının **boyut kurallarını** denetler (issue #8).
 *
 * `StoreScreenshotGenerator` bir üreticidir ve bilinçli olarak hiçbir şeyi
 * doğrulamaz. Bu, üretilen dosyanın kurallara uyduğunu kimsenin kontrol
 * etmediği anlamına geliyordu — ve gerçekten uymuyordu: `tablet7` profili
 * hdpi'de 900 piksel üretiyordu, Play'in tablet alt sınırı 1080. Dosya
 * sorunsuz oluşuyor, **yükleme reddediliyordu**. Kusurun görüldüğü tek yer
 * Play Console'du; yani en geç fark edilen yer.
 *
 * Kural sayıları [StoreAssetSpec]'te, kaynağıyla birlikte. Bu test onları
 * üreticinin cihaz matrisine uyguluyor: yeni bir profil eklendiğinde ya da bir
 * yoğunluk değiştiğinde build burada durur, mağaza kaydında değil.
 *
 * **Kapsamadığı şey:** üretilen PNG'nin gerçekten bu boyutta çıktığını
 * doğrulamaz — o, görüntülerin fiilen üretilmesini gerektirir ve üretim
 * `-Proborazzi.test.record=true` ile elle tetiklenir. Test ettiği şey
 * **matrisin kendisiyle tutarlı ve kurallara uygun olduğu**: `dp × yoğunluk`
 * çarpımı beyan edilen piksel değerini vermeli. Beyan ile niteleyici
 * ayrışırsa bu da bir kusurdur ve burada görünür.
 */
class StoreAssetSpecTest {

    @Test
    fun `her profil Play'in piksel araliginda`() {
        STORE_DEVICES.forEach { device ->
            val smallest = min(device.widthPx, device.heightPx)
            val largest = max(device.widthPx, device.heightPx)

            assertTrue(
                "${device.tag}: en küçük kenar $smallest px, Play alt sınırı " +
                    "${StoreAssetSpec.MIN_SCREENSHOT_PX} px. " +
                    "Yoğunluk niteleyicisini yükseltin (${device.qualifiers}).",
                smallest >= StoreAssetSpec.MIN_SCREENSHOT_PX,
            )
            assertTrue(
                "${device.tag}: en büyük kenar $largest px, Play üst sınırı " +
                    "${StoreAssetSpec.MAX_SCREENSHOT_PX} px.",
                largest <= StoreAssetSpec.MAX_SCREENSHOT_PX,
            )
        }
    }

    /**
     * Play'in kendi cümlesi: *"ekran görüntüsünün en büyük boyutu, en küçük
     * boyutunun iki katından fazla olamaz."* Aşırı uzun bir telefon profili
     * (ör. 411×891dp) bu kuralı sessizce çiğner: 2,17 kat.
     */
    @Test
    fun `en-boy orani ikiyi asmiyor`() {
        STORE_DEVICES.forEach { device ->
            val ratio = max(device.widthPx, device.heightPx).toDouble() /
                min(device.widthPx, device.heightPx)
            assertTrue(
                "${device.tag}: en-boy oranı %.2f, Play sınırı %.1f. Profil çok uzun/geniş."
                    .format(ratio, StoreAssetSpec.MAX_ASPECT_RATIO),
                ratio <= StoreAssetSpec.MAX_ASPECT_RATIO,
            )
        }
    }

    /**
     * Beyan edilen piksel değeri niteleyiciden türemeli. Ayrışırlarsa tablo
     * doğru görünür ama üretilen dosya başka boyutta çıkar — ve kural denetimi
     * gerçek dosyayı değil, tabloyu denetlemiş olur.
     */
    @Test
    fun `beyan edilen piksel niteleyiciden turuyor`() {
        STORE_DEVICES.forEach { device ->
            val (widthDp, heightDp, density) = device.qualifiers.parseQualifiers()
            assertTrue(
                "${device.tag}: ${device.qualifiers} → " +
                    "${(widthDp * density).toInt()}×${(heightDp * density).toInt()} px, " +
                    "beyan ${device.widthPx}×${device.heightPx} px.",
                (widthDp * density).toInt() == device.widthPx &&
                    (heightDp * density).toInt() == device.heightPx,
            )
        }
    }

    /**
     * Mağaza ikonunun kaynağı **büyütülmeden** 512'ye inebilmeli.
     *
     * Bu kapı ölçülmüş bir kusurdan doğdu: ilk plan ikonu
     * `ic_launcher_foreground`'dan dışa aktarmaktı, ama o katman vektör değil ve
     * en büyük hâli `xxxhdpi`'de **432×432** — Play'in istediği 512'nin altında.
     * Fark hiçbir derlemede görünmezdi; yalnız mağaza ikonu bulanık çıkardı ve
     * bunu ilk gören de kullanıcı olurdu.
     *
     * Kaynak bugün 1024×1024. Daha küçük bir dosyayla değiştirilirse burada
     * durur.
     *
     * PNG başlığı elle okunuyor: `ImageIO` bütün görseli belleğe açardı ve bu
     * kapının tek ihtiyacı iki sayı.
     */
    @Test
    fun `magaza ikonu kaynagi 512'den kucuk degil`() {
        val logo = File(StoreLogoSource.REPO_ROOT, StoreLogoSource.SOURCE_LOGO)
        assertTrue("mağaza ikonu kaynağı bulunamadı: ${logo.absolutePath}", logo.isFile)

        val (width, height) = logo.readPngSize()
        assertTrue(
            "${StoreLogoSource.SOURCE_LOGO} → ${width}×$height px. Mağaza ikonu " +
                "${StoreAssetSpec.ICON_PX} px isteniyor; bu kaynaktan üretmek " +
                "büyütme (upscale) olurdu.",
            min(width, height) >= StoreAssetSpec.ICON_PX,
        )
    }

    /** PNG `IHDR` bloğu: 8 baytlık imzadan sonra uzunluk+tip, sonra genişlik ve yükseklik. */
    private fun File.readPngSize(): Pair<Int, Int> = inputStream().use { stream ->
        val header = ByteArray(24)
        assertEquals("PNG başlığı okunamadı: $name", 24, stream.read(header))
        fun intAt(offset: Int): Int = (0..3).fold(0) { acc, i ->
            (acc shl 8) or (header[offset + i].toInt() and 0xFF)
        }
        intAt(16) to intAt(20)
    }

    /** Play yayın için farklı cihaz türlerinden en az iki görüntü istiyor. */
    @Test
    fun `telefon ve tablet profilleri birlikte var`() {
        val tags = STORE_DEVICES.map { it.tag }
        assertTrue("Telefon profili yok: $tags", tags.any { it.startsWith("phone") })
        assertTrue("Tablet profili yok: $tags", tags.any { it.startsWith("tablet") })
    }

    private fun String.parseQualifiers(): Triple<Int, Int, Float> {
        val width = Regex("""w(\d+)dp""").find(this)?.groupValues?.get(1)?.toInt()
        val height = Regex("""h(\d+)dp""").find(this)?.groupValues?.get(1)?.toInt()
        requireNotNull(width) { "genişlik niteleyicisi okunamadı: $this" }
        requireNotNull(height) { "yükseklik niteleyicisi okunamadı: $this" }
        val density = DENSITIES.entries.firstOrNull { endsWith(it.key) }?.value
        requireNotNull(density) { "yoğunluk niteleyicisi tanınmadı: $this" }
        return Triple(width, height, density)
    }

    private companion object {
        /** Android'in yoğunluk niteleyicileri ve ölçek çarpanları. */
        val DENSITIES = linkedMapOf(
            "xxxhdpi" to 4f,
            "xxhdpi" to 3f,
            "xhdpi" to 2f,
            "hdpi" to 1.5f,
            "mdpi" to 1f,
        )
    }
}

/**
 * Play Console'un yayımlanmış varlık kuralları.
 *
 * Kaynak: [Play Console yardım — mağaza kaydı varlıkları](https://support.google.com/googleplay/android-developer/answer/9866151)
 * (3 Eylül 2026'da okundu).
 *
 * Sayılar buraya **kaynağıyla** yazıldı çünkü Play bunları zaman zaman
 * değiştiriyor; değiştiğinde tek yer güncellenir ve kapı yeni sınıra göre
 * koşar.
 */
internal object StoreAssetSpec {
    const val MIN_SCREENSHOT_PX = 1080
    const val MAX_SCREENSHOT_PX = 7680
    const val MAX_ASPECT_RATIO = 2.0

    /** İkon: 32-bit PNG (alfa kanallı), en fazla 1024 KB. */
    const val ICON_PX = 512

    /** İkon dosyası üst sınırı: 1024 KB. */
    const val MAX_ICON_BYTES = 1024L * 1024L

    /** Öne çıkan görsel: JPEG ya da 24-bit PNG, alfa **yok**. */
    const val FEATURE_GRAPHIC_WIDTH_PX = 1024
    const val FEATURE_GRAPHIC_HEIGHT_PX = 500
}
