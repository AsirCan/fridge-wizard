package com.fridgewizard.app.domain.model

/**
 * Kullanıcının tarif üretim kotasının anlık durumu (issue #204).
 *
 * [resetsAtEpochMillis] yenilenme anıdır ve **sunucudaki gerçek kota
 * penceresinden** gelir (#107); istemci bu anı tahmin etmez. Yenilenme anını
 * cihaz saatinden türetmek, sunucu ile istemci arasındaki saat farkında kotayı
 * erken ya da geç sıfırlanmış gibi gösterirdi.
 */
data class RecipeQuota(
    val used: Int,
    val limit: Int,
    val resetsAtEpochMillis: Long,
) {
    init {
        require(limit > 0) { "Kota limiti sıfırdan büyük olmalı: $limit" }
        require(used >= 0) { "Kullanılan kota negatif olamaz: $used" }
    }

    /** Kalan kullanım; kullanım limiti aşsa bile eksiye düşmez. */
    val remaining: Int = (limit - used).coerceAtLeast(0)

    /** Kota doldu mu; doluysa yeni üretim sunucuda reddedilir. */
    val isExhausted: Boolean = used >= limit

    /** Gösterge çubuğu için 0..1 aralığına sıkıştırılmış oran. */
    val progress: Float = (used.toFloat() / limit).coerceIn(0f, 1f)
}
