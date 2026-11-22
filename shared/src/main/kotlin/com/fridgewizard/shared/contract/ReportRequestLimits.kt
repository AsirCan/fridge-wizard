package com.fridgewizard.shared.contract

/**
 * AI içerik bildirimi (`POST /api/v1/reports`) sınır değerleri (issue #235,
 * ADR-0025).
 *
 * ADR-0006 Karar 3: istemci ve sunucu aynı sınırları paylaşır; gizlilik
 * politikası metinlerindeki saklama süresi ve yorum uzunluğu da bu tek
 * kaynaktan denetlenir (`PrivacyPolicyClaimsTest`).
 */
object ReportRequestLimits {
    /** İsteğe bağlı kullanıcı açıklaması üst sınırı; aşan metin kırpılır. */
    const val MAX_COMMENT_LENGTH = 500

    /** `promptVersion` ve `schemaVersion` alanlarının uzunluk üst sınırı. */
    const val MAX_VERSION_LENGTH = 64

    /** Bildirilen tarif başlığının uzunluk üst sınırı. */
    const val MAX_RECIPE_TITLE_LENGTH = 200

    /** Bildirilen tarif açıklamasının uzunluk üst sınırı. */
    const val MAX_RECIPE_DESCRIPTION_LENGTH = 1_000

    /** Bildirilen tarifteki malzeme satırı üst sınırı. */
    const val MAX_RECIPE_INGREDIENTS = 60

    /** Bildirilen tarifteki tek malzeme adının uzunluk üst sınırı. */
    const val MAX_RECIPE_INGREDIENT_NAME_LENGTH = 120

    /** Bildirilen tarifteki birim alanının uzunluk üst sınırı. */
    const val MAX_RECIPE_UNIT_LENGTH = 40

    /** Bildirilen tarifteki adım sayısı üst sınırı. */
    const val MAX_RECIPE_STEPS = 40

    /** Bildirilen tarifteki tek adım metninin uzunluk üst sınırı. */
    const val MAX_RECIPE_STEP_LENGTH = 1_000

    /** Bildirilen tarifteki alerjen uyarısı satırı üst sınırı. */
    const val MAX_ALLERGEN_WARNINGS = 30

    /** Tek bir alerjen uyarısı metninin uzunluk üst sınırı. */
    const val MAX_ALLERGEN_WARNING_LENGTH = 300

    /** Kurulum başına saatlik bildirim hız sınırı. */
    const val MAX_REPORTS_PER_HOUR = 10

    /**
     * IP adresi başına saatlik ek bildirim hız sınırı (issue #235).
     *
     * Oturumsuz istemciler her `/api/v1/auth/token` çağrısında yeni bir cihaz
     * kimliği alabildiği için [MAX_REPORTS_PER_HOUR] sınırına ek olarak
     * uygulanır; operatör NAT'ı arkasındaki meşru kullanıcıları engellemeyecek
     * kadar geniş tutulur. IP yalnız istek anında HMAC'li sayaç anahtarı
     * olarak kullanılır, bildirim kaydına yazılmaz.
     */
    const val MAX_REPORTS_PER_HOUR_PER_IP = 30

    /** Sunucuda (Redis) anonim bildirim kaydının azami saklama süresi (gün). */
    const val RETENTION_DAYS = 90

    /**
     * Yeni satır (`\n`) ve sekme (`\t`) dışındaki ASCII kontrol karakterlerini
     * temizler. İstemci ve sunucu aynı temizliği paylaşır ki yalnız kontrol
     * karakterlerinden oluşan bir satır istemci tarafından gönderilip 400'e
     * düşmesin (issue #235).
     */
    fun stripControlChars(value: String): String =
        value.filter { ch -> ch == '\n' || ch == '\t' || (ch.code >= 0x20 && ch.code != 0x7F) }
}
