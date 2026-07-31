package com.fridgewizard.app.domain.model

import com.fridgewizard.shared.measurement.MeasurementUnit

/**
 * Kiler kalemi: "evde hep var" sayılan malzeme (ROADMAP §12a F6, issue #21).
 *
 * Alışveriş listesinden farkı kalıcı olmasıdır — tüketilip bitmez, kullanıcı
 * silene kadar durur ve her tarif isteğinde doğrulanmış malzeme listesine
 * otomatik katılır.
 *
 * [expiryEpochDay] isteğe bağlıdır ve **gün** çözünürlüğündedir: son kullanma
 * tarihinde saat/dakika anlamsızdır, ayrıca gün olarak tutmak saat dilimi
 * kaymalarında "bir gün önce/sonra" hatalarını önler.
 */
data class PantryItem(
    val id: String,
    val name: String,
    val quantity: Double? = null,
    val unit: MeasurementUnit? = null,
    /** Epoch gün sayısı (`LocalDate.toEpochDay`); null = SKT takip edilmiyor. */
    val expiryEpochDay: Long? = null,
    val addedAtEpochMillis: Long,
)

/** SKT'ye göre liste içi görsel vurgu durumu. */
enum class PantryExpiryStatus {
    /** SKT girilmemiş; vurgu yok. */
    NONE,

    /** SKT geçmiş. */
    EXPIRED,

    /** SKT [PantryExpiry.SOON_THRESHOLD_DAYS] gün içinde. */
    SOON,

    /** SKT uzak. */
    OK,
}

object PantryExpiry {
    /**
     * "Yaklaşıyor" eşiği. 3 gün, kullanıcının alışverişe çıkmadan önce fark
     * edebileceği en dar makul pencere olarak seçildi; daha uzunu listeyi
     * sürekli uyarı gösterir hale getirip vurguyu değersizleştirir.
     */
    const val SOON_THRESHOLD_DAYS = 3L

    /**
     * [expiryEpochDay] ile bugünü karşılaştırır.
     *
     * Bugün bilerek parametredir: cihaz saatine doğrudan bağlanan bir kural
     * test edilemez ve gece yarısı sınırında kırılgan olur.
     */
    fun statusOf(expiryEpochDay: Long?, todayEpochDay: Long): PantryExpiryStatus = when {
        expiryEpochDay == null -> PantryExpiryStatus.NONE
        expiryEpochDay < todayEpochDay -> PantryExpiryStatus.EXPIRED
        expiryEpochDay - todayEpochDay <= SOON_THRESHOLD_DAYS -> PantryExpiryStatus.SOON
        else -> PantryExpiryStatus.OK
    }
}
