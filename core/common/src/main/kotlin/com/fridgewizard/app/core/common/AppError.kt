package com.fridgewizard.app.core.common

import com.fridgewizard.shared.contract.ValidationCode

/**
 * Uygulama genelindeki ortak hata modeli (ROADMAP 8 / 2.1).
 * Katmanlar arasında istisna fırlatmak yerine bu tip taşınır;
 * kullanıcıya gösterilecek metin eşlemesi sunum katmanında yapılır.
 */
sealed interface AppError {

    /** Alan doğrulama hatası; [code] API kontratındaki hata kodlarıyla birebir eşleşir. */
    data class Validation(val code: ValidationCode) : AppError

    data object Network : AppError

    /**
     * TLS oturumu doğrulanamadı: sertifika pini tutmadı, konak adı eşleşmedi
     * ya da el sıkışma tamamlanamadı (issue #37, ADR-0016).
     *
     * [Network]'ten ayrı tutulur çünkü sebebi de çözümü de farklıdır:
     * "internet yok" değil, "bu bağlantıya güvenilmiyor". Ayrım ayrıca
     * gözlemlenebilirlik için gerekli — MITM girişimi ile sertifika rotasyon
     * kazasını çevrimdışılık gürültüsünün içinde ayırt etmek mümkün olmazdı.
     */
    data object InsecureConnection : AppError

    data object Timeout : AppError

    /** Sunucu 429 döndürdü; [retryAfterSeconds] varsa kullanıcıya geri sayım gösterilebilir. */
    data class RateLimited(val retryAfterSeconds: Int?) : AppError

    data object Unauthorized : AppError

    /** Şemaya uymayan/bozuk sunucu yanıtı (ROADMAP 10.4). */
    data object InvalidResponse : AppError

    /**
     * Sunucu isteği içerik güvenliği nedeniyle reddetti (422 CONTENT_BLOCKED —
     * issue #10): gıda dışı/zararlı istek veya model safety reddi. Kullanıcıya
     * kontrollü, yerelleştirilmiş metin gösterilir; ham sunucu/model metni
     * hiçbir zaman UI'a taşınmaz.
     */
    data object ContentBlocked : AppError

    /** Cihazdaki görsel açılamadı/çözümlenemedi; kullanıcı farklı görsel seçmeli. */
    data object ImageUnreadable : AppError

    /**
     * Tanıma çalıştı ama görselde yiyecek yok (issue #3, sunucu `outcome`
     * alanı `no-food`).
     *
     * [ImageUnreadable]'dan ayrı: görsel gayet okunabilir, içinde yiyecek yok.
     * Kullanıcıya "farklı bir fotoğraf seç" demek yerine "bu fotoğrafta yiyecek
     * göremedim" demek gerekiyor; ikisi farklı eylem öneriyor.
     */
    data object NoFoodInImage : AppError

    /**
     * Görselde yiyecek var ama ayırt edilemedi: bulanık, karanlık ya da çok
     * uzak (sunucu `outcome` alanı `unclear`).
     *
     * Boş bir listeyi hata göstermeden sunmak, kullanıcıya "buzdolabın boş"
     * demek olurdu; oysa sorun fotoğrafta.
     */
    data object RecognitionUnclear : AppError

    /** Cihazda kamera donanımı yok veya erişilemiyor (issue #4). */
    data object CameraUnavailable : AppError

    data class Unknown(val cause: Throwable? = null) : AppError
}
