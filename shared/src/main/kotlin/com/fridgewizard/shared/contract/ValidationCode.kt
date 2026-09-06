package com.fridgewizard.shared.contract

/**
 * API kontratındaki 400 doğrulama kodları (ROADMAP §10.2).
 *
 * ADR-0006 Karar 3: bu vokabüler istemci ile sunucunun **birebir aynı olmak
 * zorunda olduğu** sözleşmedir — istemci sunucudan gelen kodu `name` üzerinden
 * eşleştirir (`ApiErrorMapper`), dolayısıyla tek harflik bir sapma hatayı
 * sessizce `InvalidResponse`'a düşürür. Tek kaynak burasıdır; sunucu da aynı
 * enum'u kullanır.
 */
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

    /**
     * Bağlantıdan tarif içe aktarma (issue #150, ADR-0023): adres biçimsiz,
     * `https` değil ya da özel/iç ağa işaret ediyor.
     *
     * **Tek kod bilinçli.** Reddin *hangi* kuraldan geldiğini istemciye
     * söylemek iç ağ hakkında bilgi sızdırırdı: "bu adres özel aralıkta"
     * cevabı saldırgana tarayıcı geri bildirimi verir. Kullanıcıya gösterilen
     * metin de tek: "bu bağlantı desteklenmiyor".
     */
    INVALID_IMPORT_URL,

    /** Sayfada `schema.org/Recipe` yapılandırılmış verisi bulunamadı. */
    NO_RECIPE_FOUND,
}
