package com.fridgewizard.app.domain.repository

/**
 * Pişirme sayacının uygulama **dışındaki** yüzü (issue #164).
 *
 * #149'daki sayaç `CookingModeViewModel` içinde yaşıyor: dönmeden, arka plandan
 * ve süreç ölümünden sağ çıkıyor ama uygulama tamamen kapatıldığında hiçbir şey
 * çalmıyordu. Mutfak senaryosunda asıl iş bu: kullanıcı fırını kurup odadan
 * çıkıyor.
 *
 * Soyutlamanın sebebi test edilebilirlik değil yalnızca; ViewModel'in
 * `AlarmManager` ve `NotificationManager` tanımaması **katman kuralı**
 * (ADR-0017): `presentation` yalnız `domain`'i görür, Android servisleriyle
 * konuşan uygulama `data` katmanındadır.
 */
interface CookingTimerNotifier {

    /**
     * Geri sayım bildirimini kurar ve [CookingTimerSession.deadlineEpochMillis]
     * için süre sonu alarmını planlar. Aynı anda tek sayaç vardır: yeni çağrı
     * öncekinin yerini alır.
     *
     * Bildirim izni yoksa hiçbir şey yapmaz — uygulama içi sayaç bundan
     * etkilenmez.
     */
    fun start(session: CookingTimerSession)

    /**
     * Bildirimi kaldırır ve alarmı iptal eder.
     *
     * **Yalnız** kullanıcı sayacı durdurduğunda çağrılır (duraklat, sayacı
     * kapat, "Tamamla"). Ekrandan çıkmak, arka plana almak ve süreç ölümü
     * sayacı iptal **etmez** — fırın hâlâ çalışıyor.
     */
    fun cancel()
}

/**
 * Bildirimin gösterdiği sayaç. Alan seçimi bilinçli olarak dar: bildirim
 * cihazın kilit ekranında görünebiliyor ve tarifin tamamını oraya taşımanın
 * bir gerekçesi yok.
 */
data class CookingTimerSession(
    val recipeTitle: String,
    val stepNumber: Int,
    val stepCount: Int,
    val deadlineEpochMillis: Long,
)
