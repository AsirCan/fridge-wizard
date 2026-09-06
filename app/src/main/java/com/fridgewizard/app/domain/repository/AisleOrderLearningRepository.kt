package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.model.ShoppingTrip
import kotlinx.coroutines.flow.Flow

/**
 * Öğrenilen alışveriş sırasının deposu (issue #155).
 *
 * **Veri cihazdan çıkmaz.** Saklanan şey kullanıcının alışkanlığından çıkarım
 * yapan davranışsal veridir; senkron (#104) kapsamına alınacaksa ayrıca
 * değerlendirilmeli ve gizlilik politikasına (#9) yazılmalıdır.
 *
 * Tur sınırı **çağıranın değil deponun** işi: bir işaretleme geldiğinde son
 * işaretlemenin üstünden [TRIP_GAP_MILLIS]'den fazla geçtiyse yeni tur açılır.
 * Kararı çağırana bıraksaydık her çağıranın aynı eşiği bilmesi gerekirdi.
 */
interface AisleOrderLearningRepository {

    /** Kaydedilmiş turlar, eskiden yeniye. */
    fun observeTrips(): Flow<List<ShoppingTrip>>

    /** Bir kalem işaretlendi: reyonu açık tura eklenir. */
    suspend fun recordCheck(aisleId: String, atEpochMillis: Long)

    /** Öğrenileni siler; sıra kullanıcının elle düzenine döner. */
    suspend fun reset()

    companion object {
        /**
         * İki işaretleme arası bu süreyi aşarsa yeni alışveriş turu sayılır.
         *
         * Dört saat: tek bir market gezisi bundan uzun sürmez, ama aynı gün
         * içinde ikinci bir alışveriş ayrı tur olarak sayılabilsin. Sınırı
         * "işaretlileri temizle" eylemine bağlamak da denenebilirdi; o eylem
         * isteğe bağlı olduğu için hiç kullanmayan kullanıcıda tur hiç
         * kapanmazdı.
         */
        const val TRIP_GAP_MILLIS = 4L * 60 * 60 * 1000
    }
}
