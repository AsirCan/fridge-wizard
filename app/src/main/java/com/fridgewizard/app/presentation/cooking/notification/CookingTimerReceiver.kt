package com.fridgewizard.app.presentation.cooking.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Süre sonu alarmının vardığı yer (issue #164).
 *
 * Manifeste `<intent-filter>` **olmadan** kayıtlı ve `exported="false"`:
 * alarm açık bir `PendingIntent` ile bu sınıfı adıyla hedefliyor. Filtre
 * eklenseydi hem başka uygulamalar bildirimi tetikleyebilirdi hem de
 * `NavigationManifestTest`'in "başlatıcı dışında intent-filter yok" kuralı
 * (ADR-0014 Karar 6, deep link ertelemesi) kırmızıya dönerdi — o kural
 * derin bağlantı kararını koruyor ve bu iş onu açmıyor.
 *
 * Alıcı, uygulama süreci ölüyken de yaratılır; bu yüzden hiçbir uygulama
 * durumuna bakmaz, tarif başlığını niyetin kendisinden okur.
 */
class CookingTimerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        CookingTimerNotifications.notifyFinished(
            context = context,
            recipeTitle = intent.getStringExtra(CookingTimerNotifications.EXTRA_RECIPE_TITLE),
        )
    }
}
