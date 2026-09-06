package com.fridgewizard.app.presentation.cooking.notification

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.domain.repository.CookingTimerSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Sayacın uygulama **dışındaki** yüzünün kapısı (issue #164).
 *
 * `CookingModeViewModelTest` yalnız *ne zaman* haber verildiğini ölçüyor
 * (sahte bir `CookingTimerNotifier` ile). Burada ölçülen şey gerçekten
 * bildirim gönderilip alarm kurulup kurulmadığı — ikisi ayrı sorular ve
 * ikincisi tam olarak elle denenmesi zor olan.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR")
class AndroidCookingTimerNotifierTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val notifier = AndroidCookingTimerNotifier(context)

    private val notificationManager: NotificationManager =
        context.getSystemService(NotificationManager::class.java)
    private val alarmManager: AlarmManager =
        context.getSystemService(AlarmManager::class.java)

    private val session = CookingTimerSession(
        recipeTitle = "Fırında sebzeli kaşarlı güveç",
        stepNumber = 3,
        stepCount = 3,
        deadlineEpochMillis = 1_772_366_400_000L,
    )

    private fun runningNotification(): Notification? =
        shadowOf(notificationManager).getNotification(CookingTimerNotifications.NOTIFICATION_RUNNING)

    private fun alertNotification(): Notification? =
        shadowOf(notificationManager).getNotification(CookingTimerNotifications.NOTIFICATION_ALERT)

    @Test
    fun `sayac kurulunca bildirim ve alarm birlikte olusur`() {
        notifier.start(session)

        assertNotNull("Geri sayım bildirimi gönderilmedi", runningNotification())

        val alarm = shadowOf(alarmManager).peekNextScheduledAlarm()
        assertNotNull("Süre sonu alarmı kurulmadı", alarm)
        assertEquals(session.deadlineEpochMillis, alarm!!.triggerAtTime)
        assertEquals(AlarmManager.RTC_WAKEUP, alarm.type)
    }

    /**
     * Geri sayımı **sistem** çiziyor: bildirim bitiş anını ve "geri say"
     * bayrağını taşımalı. Taşımasaydı kronometre ileri sayar ve kullanıcıya
     * geçen süreyi kalan süre diye gösterirdi — uygulama arka planda hiçbir
     * iş yapmadığı için düzeltecek kimse de olmazdı.
     */
    @Test
    fun `geri sayim bildirimi bitis anini ve yonu tasiyor`() {
        notifier.start(session)

        val notification = requireNotNull(runningNotification())
        assertEquals(session.deadlineEpochMillis, notification.`when`)
        assertTrue(
            "Kronometre açık değil",
            notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER),
        )
        assertTrue(
            "Kronometre geri saymıyor",
            notification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN),
        )
    }

    @Test
    fun `iptal bildirimi ve alarmi birlikte kaldirir`() {
        notifier.start(session)

        notifier.cancel()

        assertNull("Geri sayım bildirimi kalmış", runningNotification())
        assertNull("Alarm iptal edilmemiş", shadowOf(alarmManager).peekNextScheduledAlarm())
    }

    /**
     * Duraklatılıp sürdürülen sayaçta eski bitiş anı hâlâ planlı kalsaydı
     * uyarı iki kez çalardı — ve ilki **erken** çalardı, yanlış olan da odur.
     *
     * Bunu sağlayan şey uygulamanın kendi iptali değil, `AlarmManager`'ın
     * sözleşmesi: aynı `PendingIntent` ile kurulan alarm öncekini değiştirir.
     * Sabit istek kodu (`ALARM_REQUEST_CODE`) ve ekstraları yok sayan
     * `Intent.filterEquals` bunu garanti ediyor. Test o **davranışı**
     * sabitliyor; sabit istek kodu bir gün değişkene çevrilirse burası
     * kırmızıya döner.
     */
    @Test
    fun `yeniden kurmak tek alarm birakir`() {
        notifier.start(session)
        notifier.start(session.copy(deadlineEpochMillis = session.deadlineEpochMillis + 600_000L))

        val alarms = shadowOf(alarmManager).scheduledAlarms
        assertEquals("Birden çok alarm planlanmış: $alarms", 1, alarms.size)
        assertEquals(session.deadlineEpochMillis + 600_000L, alarms.single().triggerAtTime)
    }

    /**
     * Bildirim izni yoksa sayaç **uygulama içinde** çalışmaya devam eder;
     * burada ölçülen şey dışarıya hiçbir şey sızmaması. Alarm da kurulmaz:
     * tetiklendiğinde gösterebileceği bir şey olmayacaktı.
     */
    @Test
    fun `bildirim izni yokken hicbir sey kurulmaz`() {
        shadowOf(notificationManager).setNotificationsEnabled(false)

        notifier.start(session)

        assertNull(runningNotification())
        assertNull(shadowOf(alarmManager).peekNextScheduledAlarm())
    }

    /**
     * Alarm vardığında alıcı, uygulama süreci ölüyken de doğru bildirimi
     * gönderebilmeli ve geri sayım bildirimini kaldırmalı — yoksa ekranda
     * "0:00"da donmuş bir kronometre kalırdı.
     */
    @Test
    fun `alici uyariyi gonderir ve geri sayimi kaldirir`() {
        notifier.start(session)
        assertNotNull(runningNotification())

        CookingTimerReceiver().onReceive(
            context,
            Intent().putExtra(
                CookingTimerNotifications.EXTRA_RECIPE_TITLE,
                session.recipeTitle,
            ),
        )

        assertNull("Geri sayım bildirimi kaldırılmadı", runningNotification())
        val alert = requireNotNull(alertNotification())
        assertEquals(
            session.recipeTitle,
            alert.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
    }

    /** Başlık gelmezse (eski bir alarm, kırpılmış ekstra) uyarı yine anlamlı olmalı. */
    @Test
    fun `basliksiz uyari yedek metinle gonderilir`() {
        CookingTimerReceiver().onReceive(context, Intent())

        val alert = requireNotNull(alertNotification())
        assertEquals(
            context.getString(com.fridgewizard.app.R.string.cooking_notification_finished_fallback),
            alert.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
    }

    /**
     * İki kanal ayrı: geri sayım dakikalarca ekranda durduğu için sessiz
     * olmalı, uyarı ise çalmalı. Tek kanalda toplansaydı kullanıcı geri
     * sayımı susturmak için kanalı kapattığında uyarıyı da susturmuş olurdu.
     */
    @Test
    fun `kanallar ayri ve onem duzeyleri farkli`() {
        CookingTimerNotifications.ensureChannels(context)

        val running = notificationManager
            .getNotificationChannel(CookingTimerNotifications.CHANNEL_RUNNING)
        val alert = notificationManager
            .getNotificationChannel(CookingTimerNotifications.CHANNEL_ALERT)

        assertEquals(NotificationManager.IMPORTANCE_LOW, running.importance)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, alert.importance)
    }
}
