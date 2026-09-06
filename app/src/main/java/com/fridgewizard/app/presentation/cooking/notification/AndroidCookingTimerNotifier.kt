package com.fridgewizard.app.presentation.cooking.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fridgewizard.app.R
import com.fridgewizard.app.domain.repository.CookingTimerNotifier
import com.fridgewizard.app.domain.repository.CookingTimerSession

/**
 * Sayacı uygulama dışına taşıyan uygulama (issue #164).
 *
 * ## Neden foreground service değil
 *
 * API 34+ her foreground service'in bir tür beyan etmesini istiyor ve sayaca
 * uyan tür yok: `shortService` ~3 dakikayla sınırlı — 35 dakikalık bir fırın
 * sayacı için işe yaramaz — `specialUse` ise Play'e ayrı gerekçe sunmayı
 * gerektiriyor. Aşağıdaki ikili aynı işi servis olmadan yapıyor:
 *
 * 1. **Geri sayımı sistem çiziyor.** `setUsesChronometer` +
 *    `setChronometerCountDown` ile bildirimin kendisi saniye saniye
 *    güncelleniyor; uygulama arka planda hiçbir iş yapmıyor, hiç uyanmıyor.
 * 2. **Süre sonunu alarm haber veriyor.** Tek bir `AlarmManager` uyanması,
 *    uygulama süreci çoktan ölmüş olsa bile [CookingTimerReceiver]'ı doğuruyor.
 *
 * ## Neden `USE_EXACT_ALARM` beyan edilmiyor
 *
 * O izin kurulumda otomatik veriliyor ama Play politikası onu **çekirdek
 * işlevi alarm/takvim olan** uygulamalara kısıtlıyor; bir tarif uygulamasının
 * pişirme sayacı o tanıma girmiyor. Android'in kendi belgesi de bu kullanımı
 * açıkça `setAndAllowWhileIdle` tarafına yolluyor.
 *
 * Beyan edilen `SCHEDULE_EXACT_ALARM` ise kullanıcının Ayarlar'dan verdiği,
 * Play tarafında kısıtlı olmayan izin. Verilmişse alarm tam zamanında, aksi
 * hâlde Doze'a dayanıklı ama **kesin olmayan** biçimde kuruluyor. İkinci
 * durumda alarm derin Doze'da gecikebilir; bu bilinen sınır ve
 * `TEST_LOG.md`'de kayıtlı.
 */
internal class AndroidCookingTimerNotifier(
    private val context: Context,
) : CookingTimerNotifier {

    private val notificationManager = NotificationManagerCompat.from(context)

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(AlarmManager::class.java)

    override fun start(session: CookingTimerSession) {
        // Eski alarm burada **elle iptal edilmiyor**: `AlarmManager` aynı
        // `PendingIntent` ile kurulan alarmı zaten değiştiriyor ve bu
        // `PendingIntent` sabit bir istek koduyla üretiliyor, yani sürdürülen
        // bir sayaçta ikinci alarm oluşmuyor.
        //
        // Önce bir `cancelAlarm()` çağrısı vardı. Ölçüldü (TEST_LOG,
        // 6 Eylül 2026): satır kaldırıldığında "tek alarm kalır" testi yeşil
        // kaldı — yani hiçbir şey yapmıyordu. Duran ölü kod, okuyana platformun
        // vermediği bir garantiyi kodun verdiğini düşündürürdü.
        if (!notificationManager.areNotificationsEnabled()) return

        CookingTimerNotifications.ensureChannels(context)
        showRunning(session)
        scheduleAlarm(session)
    }

    override fun cancel() {
        cancelAlarm()
        notificationManager.cancel(CookingTimerNotifications.NOTIFICATION_RUNNING)
        notificationManager.cancel(CookingTimerNotifications.NOTIFICATION_ALERT)
    }

    /**
     * Geri sayım bildirimi.
     *
     * `setOngoing` **bilinçli olarak kurulmuyor**: kullanıcı bildirimi
     * kaydırıp kaldırabilmeli. Kaldırması alarmı iptal etmez — süre yine
     * dolar ve uyarı çalar. Alternatif, bildirime "Sayacı durdur" eylemi
     * koymaktı; o eylem ekranın durumunu bilmediği için pişirme modu hâlâ
     * "çalışıyor" gösterirdi ve iki doğruluk kaynağı çıkardı.
     */
    private fun showRunning(session: CookingTimerSession) {
        val notification = NotificationCompat.Builder(
            context,
            CookingTimerNotifications.CHANNEL_RUNNING,
        )
            .setSmallIcon(R.drawable.ic_notification_timer)
            .setContentTitle(session.recipeTitle)
            .setContentText(
                context.getString(
                    R.string.cooking_notification_running_text,
                    session.stepNumber,
                    session.stepCount,
                ),
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setShowWhen(true)
            .setWhen(session.deadlineEpochMillis)
            .setUsesChronometer(true)
            .apply {
                // Geri sayım yönü API 24'te geldi; altında kronometre ileri
                // sayar ve yanlış bilgi verirdi. minSdk 24 olduğu için bu
                // koşul bugün her zaman doğru, ama niyeti kayıt altına alıyor.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    setChronometerCountDown(true)
                }
                CookingTimerNotifications.contentIntent(context)?.let(::setContentIntent)
            }
            .build()

        // İzin çalışma zamanında geri alınabiliyor ve `areNotificationsEnabled`
        // ile bu çağrı arasında değişebilir. `runCatching` yerine açık
        // `SecurityException` yakalaması: lint `MissingPermission` kuralında
        // yalnız açık yakalamayı sayıyor ve haklı — `runCatching` her şeyi
        // yutar, gerçek bir programlama hatasını da.
        try {
            notificationManager.notify(
                CookingTimerNotifications.NOTIFICATION_RUNNING,
                notification,
            )
        } catch (denied: SecurityException) {
            // Sayaç uygulama içinde çalışmaya devam eder; yapılacak başka
            // bir şey yok.
        }
    }

    private fun scheduleAlarm(session: CookingTimerSession) {
        val manager = alarmManager ?: return
        val pendingIntent = alarmPendingIntent(session.recipeTitle) ?: return

        // `RTC_WAKEUP`: bitiş anı duvar saatinde saklanıyor (süreç ölümünden
        // sağ çıkması gerekiyor, bkz. CookingModeViewModel) ve cihazın
        // uyanması şart — uyumayan bir sayaç sayaç değildir.
        val type = AlarmManager.RTC_WAKEUP
        val triggerAt = session.deadlineEpochMillis

        if (!canScheduleExactAlarms(manager)) {
            manager.setAndAllowWhileIdle(type, triggerAt, pendingIntent)
            return
        }

        // "Alarmlar ve hatırlatıcılar" izni çalışma zamanında geri
        // alınabiliyor ve kullanıcı bunu tam da `canScheduleExactAlarms` ile
        // aşağıdaki çağrı arasında yapabilir. Yarışı kaybedince kesin olmayan
        // alarma düşülüyor: sayacın birkaç dakika geç çalması, sayaç yüzünden
        // çökmekten iyidir.
        try {
            manager.setExactAndAllowWhileIdle(type, triggerAt, pendingIntent)
        } catch (denied: SecurityException) {
            manager.setAndAllowWhileIdle(type, triggerAt, pendingIntent)
        }
    }

    private fun canScheduleExactAlarms(manager: AlarmManager): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()

    private fun cancelAlarm() {
        val manager = alarmManager ?: return
        // `FLAG_NO_CREATE`: iptal için var olan `PendingIntent` aranır. Yeni
        // bir tane üretilseydi iptal, hiç kurulmamış bir alarmı "iptal etmiş"
        // olurdu ve sessizce hiçbir şey yapmazdı.
        val existing = PendingIntent.getBroadcast(
            context,
            CookingTimerNotifications.ALARM_REQUEST_CODE,
            receiverIntent(recipeTitle = null),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        manager.cancel(existing)
        existing.cancel()
    }

    private fun alarmPendingIntent(recipeTitle: String): PendingIntent? = PendingIntent.getBroadcast(
        context,
        CookingTimerNotifications.ALARM_REQUEST_CODE,
        receiverIntent(recipeTitle),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * Açık niyet: alıcı **adıyla** hedefleniyor. Eylem tabanlı bir niyet
     * manifeste `<intent-filter>` eklemeyi gerektirirdi ve alıcıyı başka
     * uygulamalara açardı.
     *
     * Başlık `PendingIntent`'in eşleştirmesine girmez (`Intent.filterEquals`
     * ekstraları görmez); bu yüzden iptal ederken başlıksız niyet aynı
     * `PendingIntent`'i bulur.
     */
    private fun receiverIntent(recipeTitle: String?): Intent =
        Intent(context, CookingTimerReceiver::class.java).apply {
            recipeTitle?.let { putExtra(CookingTimerNotifications.EXTRA_RECIPE_TITLE, it) }
        }
}
