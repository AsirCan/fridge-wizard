package com.fridgewizard.app.presentation.common

import java.io.File

/**
 * Uygulama açılışında önbellek dizinindeki geçici görsel artıklarını temizler (issue #234).
 *
 * İki ayrı kural uygular:
 * 1. Eski sürümlerden kalmış `cacheDir/capture_*.jpg` kamera fotoğrafları yaşına
 *    bakılmaksızın silinir (yeni sürümler kamera fotoğrafını diske hiç yazmaz).
 * 2. `cacheDir/share_images/` altındaki tarif paylaşım görsellerinden
 *    [shareImageMaxAgeMillis] (varsayılan 24 saat) veya daha eski olanlar silinir;
 *    yeni oluşturulanlar, sistem paylaşım niyetinin alıcı uygulamaya dosyayı
 *    okutabilmesi için korunur.
 */
object StartupCacheCleaner {

    const val CAPTURE_FILE_PREFIX = "capture_"
    const val CAPTURE_FILE_SUFFIX = ".jpg"
    const val SHARE_IMAGES_DIR = "share_images"

    /** Paylaşım görsellerinin açılışta temizlenmeden önce korunacağı azami süre: 24 saat. */
    const val SHARE_IMAGE_MAX_AGE_MILLIS = 24L * 60L * 60L * 1000L

    fun clean(
        cacheDir: File,
        nowMillis: Long = System.currentTimeMillis(),
        shareImageMaxAgeMillis: Long = SHARE_IMAGE_MAX_AGE_MILLIS,
    ) {
        if (!cacheDir.isDirectory) return

        // Eski sürümlerden kalmış tüm kamera önbellek dosyalarını kaldır.
        cacheDir.listFiles().orEmpty()
            .filter { file ->
                file.isFile &&
                    file.name.startsWith(CAPTURE_FILE_PREFIX) &&
                    file.name.endsWith(CAPTURE_FILE_SUFFIX)
            }
            .forEach { file -> runCatching { file.delete() } }

        // Paylaşım görsellerinden yalnız eşikten eski olanları sil; yeni paylaşım niyetini bozma.
        val shareDir = File(cacheDir, SHARE_IMAGES_DIR)
        if (!shareDir.isDirectory) return
        shareDir.listFiles().orEmpty()
            .filter { file ->
                file.isFile && (nowMillis - file.lastModified()) >= shareImageMaxAgeMillis
            }
            .forEach { file -> runCatching { file.delete() } }
    }
}
