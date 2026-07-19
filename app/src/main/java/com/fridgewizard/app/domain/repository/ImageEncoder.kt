package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.common.AppResult

/**
 * Cihazdaki görseli servis limitlerine uygun, EXIF rotasyonu düzeltilmiş
 * ve sıkıştırılmış bir base64 JPEG'e çevirir (ROADMAP 9.3.2 ön işleme).
 * Uri, sunum katmanından string olarak taşınır; domain Android tipine bağlanmaz.
 */
fun interface ImageEncoder {
    suspend fun encodeForUpload(uriString: String): AppResult<String>
}
