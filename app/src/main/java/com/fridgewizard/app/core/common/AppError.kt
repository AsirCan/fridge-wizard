package com.fridgewizard.app.core.common

/**
 * Uygulama genelindeki ortak hata modeli (ROADMAP 8 / 2.1).
 * Katmanlar arasında istisna fırlatmak yerine bu tip taşınır;
 * kullanıcıya gösterilecek metin eşlemesi sunum katmanında yapılır.
 */
sealed interface AppError {

    /** Alan doğrulama hatası; [code] API kontratındaki hata kodlarıyla birebir eşleşir. */
    data class Validation(val code: ValidationCode) : AppError

    data object Network : AppError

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

    data class Unknown(val cause: Throwable? = null) : AppError
}

/** API kontratındaki 400 doğrulama kodlarının domain karşılığı. */
enum class ValidationCode {
    EMPTY_INGREDIENTS,
    TOO_MANY_INGREDIENTS,
    INVALID_INGREDIENT_NAME,

    /** Talimat benzeri/yapısal içerikli malzeme adı; injection guardrail'i (issue #10). */
    SUSPICIOUS_INGREDIENT_NAME,
    NEGATIVE_QUANTITY,
    UNKNOWN_UNIT,
    UNSUPPORTED_LANGUAGE,
    INVALID_SERVINGS,
    INVALID_MAX_TIME,
    TOO_MANY_ALLERGENS,
    INVALID_ALLERGEN,
    INVALID_DIET_TAG,

    /** Geçersiz mutfak (cuisine) tercihi: boş/aşırı uzun/şüpheli metin (issue #23). */
    INVALID_CUISINE,
    MISSING_IMAGE,
    INVALID_BASE64,
}
