package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult

/**
 * Cihazdaki görseli servis limitlerine uygun, EXIF rotasyonu düzeltilmiş
 * ve sıkıştırılmış bir base64 JPEG'e çevirir (ROADMAP 9.3.2 ön işleme).
 * Uri, sunum katmanından string olarak taşınır; domain Android tipine bağlanmaz.
 */
fun interface ImageEncoder {
    /** Galeriden seçilen content URI'sini bellekte okuyup base64 JPEG'e çevirir. */
    suspend fun encodeForUpload(uriString: String): AppResult<String>

    /**
     * Kameradan diske yazılmadan bellekte alınan ham JPEG bayt dizisini
     * küçültüp rotasyonunu düzelterek base64 JPEG'e çevirir (issue #234).
     */
    suspend fun encodeBytesForUpload(
        jpegBytes: ByteArray,
        rotationDegrees: Int = 0,
    ): AppResult<String> = AppResult.failure(AppError.ImageUnreadable)
}
