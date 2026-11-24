package com.fridgewizard.app.domain.update

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Süreç genelinde zorunlu güncelleme (426 `UPGRADE_REQUIRED`) durumu (issue #237).
 *
 * **Yalnız bellek içidir; DataStore'a veya diske yazılmaz.** Konsey kararı:
 * sunucudaki `MIN_SUPPORTED_VERSION_CODE` tabanı yanlışlıkla yükseltilip geri
 * çekilirse kalıcı bir bayrak eski sürümlerdeki istemcileri süresiz kilitlerdi.
 * Soğuk açılışta durum daima `false` başlar ve sunucudan gelen yanıt gerçeğin
 * tek kaynağıdır.
 *
 * [isUpdateRequired] durum akışına ek olarak her 426 yanıtında [events]
 * üzerinden bir olay yayılır: kullanıcı güncelleme ekranından çevrimdışı bir
 * sekmeye geçip sonradan yeniden ağ isteği yaparsa, durum zaten `true` olsa
 * bile güncelleme ekranı tekrar açılabilir. Olaylar `Channel.CONFLATED` +
 * `receiveAsFlow()` ile tutulur; böylece soğuk açılışta veya Activity yeniden
 * oluşurken toplayıcı yokken gelen olay düşürülmez, ilk toplayıcıya **tek kez**
 * teslim edilir ve döndürmede tekrar oynatılmaz.
 */
@Singleton
class UpdateRequiredState @Inject constructor() {

    private val _isUpdateRequired = MutableStateFlow(false)

    /** Bu süreçte sunucudan 426 `UPGRADE_REQUIRED` alınıp alınmadığı. */
    val isUpdateRequired: StateFlow<Boolean> = _isUpdateRequired.asStateFlow()

    private val _events = Channel<Unit>(Channel.CONFLATED)

    /**
     * Her 426 `UPGRADE_REQUIRED` yanıtında tek seferlik teslim edilen gezinme
     * olayı (abone yokken en fazla bir olay bekletilir).
     */
    val events: Flow<Unit> = _events.receiveAsFlow()

    /** Sunucudan 426 `UPGRADE_REQUIRED` alındığında durumu işaretler ve olay yayar. */
    fun notifyUpdateRequired() {
        _isUpdateRequired.value = true
        _events.trySend(Unit)
    }

    /**
     * Bellek içi bayrağı ve bekleyen (henüz tüketilmemiş) olayı sıfırlar
     * ("Tekrar dene" eylemi).
     *
     * Bir sonraki ağ isteği sunucunun sürüm kapısını yeniden denetler.
     */
    fun clear() {
        _isUpdateRequired.value = false
        _events.tryReceive()
    }
}
