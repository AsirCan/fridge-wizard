package com.fridgewizard.app.presentation.cooking.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fridgewizard.app.R

/**
 * Pişirme sayacı bildirimlerinin ortak yeri (issue #164).
 *
 * Hem uygulama içinden (`AndroidCookingTimerNotifier`) hem alarm tetiklendiğinde
 * süreç ölüyken yeniden doğan `CookingTimerReceiver` buradan geçer. İkisi ayrı
 * yazılsaydı kanal kimliği, bildirim kimliği ve içerik niyeti iki yerde
 * tanımlanırdı; kanal kimliğinin ayrışması, alarmın sessiz bir kanala
 * düşmesi demek olurdu — ve bu yalnız süre dolduğunda, kullanıcının fark
 * edemeyeceği biçimde görünürdü.
 */
internal object CookingTimerNotifications {

    /**
     * Geri sayım ile süre sonu **ayrı kanallarda**: biri sessiz durmalı
     * (dakikalarca ekranda duruyor), diğeri çalmalı. Tek kanalda toplansaydı
     * kullanıcı geri sayımı susturmak için kanalı kapattığında süre sonu
     * uyarısını da susturmuş olurdu.
     */
    const val CHANNEL_RUNNING = "cooking_timer_running"
    const val CHANNEL_ALERT = "cooking_timer_alert"

    const val NOTIFICATION_RUNNING = 1149
    const val NOTIFICATION_ALERT = 1150

    /** Alarmın `PendingIntent`'ini tekilleştiren istek kodu. */
    const val ALARM_REQUEST_CODE = 1149

    const val EXTRA_RECIPE_TITLE = "cooking_timer_recipe_title"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_RUNNING,
                context.getString(R.string.cooking_channel_running_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.cooking_channel_running_desc)
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALERT,
                context.getString(R.string.cooking_channel_alert_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.cooking_channel_alert_desc)
            },
        )
    }

    /**
     * Uygulamayı açan niyet.
     *
     * `MainActivity` **adıyla** referanslanmıyor: katman kapısı
     * (`LayerDependencyTest`, ADR-0017) `data`nın kök paketi görmesine izin
     * vermiyor ve haklı — bildirim katmanının hangi aktivitenin başlatıcı
     * olduğunu bilmesi gerekmez. Başlatıcı niyet paket yöneticisinden
     * isteniyor.
     */
    fun contentIntent(context: Context): PendingIntent? {
        val launch = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP) }
            ?: return null

        return PendingIntent.getActivity(
            context,
            0,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /**
     * Süre sonu uyarısı. `CookingTimerReceiver` çağırır; uygulama o an hiç
     * çalışmıyor olabilir.
     */
    fun notifyFinished(context: Context, recipeTitle: String?) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        ensureChannels(context)
        manager.cancel(NOTIFICATION_RUNNING)

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_notification_timer)
            .setContentTitle(context.getString(R.string.cooking_notification_finished_title))
            .setContentText(
                recipeTitle?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.cooking_notification_finished_fallback),
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .apply { contentIntent(context)?.let(::setContentIntent) }
            .build()

        // İzin API 33+'ta çalışma zamanında geri alınabiliyor ve kontrol ile
        // gönderim arasında değişebilir. Açık yakalama: `runCatching` lint'in
        // `MissingPermission` kuralını susturmaz ve gerçek bir programlama
        // hatasını da yutardı.
        try {
            manager.notify(NOTIFICATION_ALERT, notification)
        } catch (denied: SecurityException) {
            // Alarm zaten tetiklendi; gösterilecek bir yüzey yoksa
            // yapılabilecek başka bir şey yok.
        }
    }
}
