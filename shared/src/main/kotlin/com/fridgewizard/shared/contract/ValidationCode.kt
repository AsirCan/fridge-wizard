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

    /**
     * Sayfa **okundu** ama içinde `schema.org/Recipe` yapılandırılmış verisi
     * yok.
     *
     * Aşağıdaki üç koddan farkı burada: bu kod sayfayı gerçekten aldığımızı
     * söyler. Sayfa hiç alınamadıysa bunu söylemek **yalan** olurdu — ölçüldü
     * (8 Eyl 2026): 403, 404, 500, 429 ve gerçekten ölü bir bağlantı, beşi de
     * kullanıcıya *"bu sayfa tarifini okunabilir biçimde yayımlamıyor"*
     * diyordu. Beşinde de sayfa hiç okunmamıştı.
     */
    NO_RECIPE_FOUND,

    /**
     * Site isteği **reddetti** (401/403/429/451).
     *
     * Sayfa büyük olasılıkla tarifini yayımlıyor; bize vermiyor. Bazı siteler
     * tarayıcı olmayan istemcileri engelliyor.
     *
     * Bu engeli tarayıcı taklidiyle aşmak **bilinçli olarak yapılmıyor**: site
     * bir erişim tercihi bildiriyor ve onu taklitle aşmak, ADR-0023'ün
     * dayandığı *"yalnız kamuya açık veri, toplu kazıma yok"* duruşuyla
     * çelişir. Doğru davranış kullanıcıya olanı söylemek.
     */
    IMPORT_REFUSED_BY_SITE,

    /** Adres çalışıyor ama sayfa yok (404/410): bağlantı ölü ya da yanlış. */
    IMPORT_PAGE_NOT_FOUND,

    /**
     * Site hata döndürdü (5xx ve diğer 2xx olmayan yanıtlar).
     *
     * Geçici olma ihtimali yüksek; kullanıcıya *"sonra tekrar dene"* demek
     * doğru olan. Kalıcı bir kusur gibi sunmak, çalışan bir bağlantıyı
     * kullanıcının gözünde bozuk gösterirdi.
     */
    IMPORT_SITE_ERROR,

    /** AI içerik bildirimi nedeni eksik veya [ReportReason] dışında (issue #235). */
    INVALID_REPORT_REASON,

    /** AI içerik bildirimi gövdesi eksik veya boyut sınırlarını aşıyor (issue #235). */
    INVALID_REPORT_PAYLOAD,
}
