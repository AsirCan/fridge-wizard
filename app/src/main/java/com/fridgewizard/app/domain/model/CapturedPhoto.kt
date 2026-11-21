package com.fridgewizard.app.domain.model

/**
 * Kameradan diske hiç yazılmadan bellekte alınan JPEG fotoğrafı (issue #234).
 *
 * `data class` bilinçli olarak tercih edilmedi: `toString()` ham bayt içeriği
 * sızdırmaz ve [wipe] ile analiz bittiğinde veya iptal edildiğinde bayt tamponu
 * GC beklenmeden sıfırlanabilir.
 */
class CapturedPhoto(
    val jpegBytes: ByteArray,
    val rotationDegrees: Int = 0,
) {
    /** Analiz bitince veya iptal edilince fotoğraf baytlarını bellekten temizler. */
    fun wipe() {
        jpegBytes.fill(0)
    }
}
