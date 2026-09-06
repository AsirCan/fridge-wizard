package com.fridgewizard.app.presentation.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Bu bileşen bestede durduğu ve ekran **öndeyken** ekranın zaman aşımıyla
 * kararmasını engeller (issue #149).
 *
 * Mutfakta telefon tezgahtadır ve kullanıcının elleri doludur: ekran her
 * otuz saniyede kararırsa adımı okumak için ıslak elle dokunmak gerekir.
 *
 * ## Neden `View.keepScreenOn`, doğrudan pencere bayrağı değil
 *
 * `View.setKeepScreenOn` görünüm ağacında bir bayrak kurar; `ViewRootImpl` onu
 * pencereye `FLAG_KEEP_SCREEN_ON` olarak yansıtır. Aradaki fark güvenlik
 * payıdır: bayrak **görünüme** bağlı olduğu için görünüm ağaçtan koptuğunda
 * kendiliğinden düşer. Doğrudan `window.addFlags(...)` yazılsaydı bayrağı
 * temizlemeyi unutan tek bir kod yolu, uygulamanın geri kalanında ekranı
 * sonsuza dek açık tutardı — ve bu, kullanıcının pilinden başka hiçbir yerde
 * görünmezdi.
 *
 * `Activity`'ye de erişilmiyor: `LocalView` her bestede var, `LocalActivity`
 * ise (testlerde ve gömülü kullanımda) olmayabilir.
 *
 * ## Yaşam döngüsü
 *
 * Bayrak `ON_START`'ta kurulur, `ON_STOP`'ta ve besteden çıkışta **koşulsuz**
 * temizlenir. Arka plana alınan uygulamada bayrağın kendisi zaten etkisizdir
 * (pencere görünmüyor), ama açıkça temizlemek issue #149'un kabul ölçütünün
 * doğrudan karşılığı ve `KeepScreenOnTest` bunu ölçüyor.
 *
 * @param enabled `false` ise bayrak hiç kurulmaz. Ekranın yalnız belli bir
 *   durumunda (ör. tarif yüklendiğinde) açık tutulması için bayrak parametre;
 *   çağıranın bileşeni koşullu bestelemesi de aynı işi görürdü ama o zaman
 *   `onDispose` her durum değişiminde koşardı.
 */
@Composable
fun KeepScreenOn(enabled: Boolean = true) {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(view, lifecycleOwner, enabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.keepScreenOn = enabled
                Lifecycle.Event.ON_STOP -> view.keepScreenOn = false
                else -> Unit
            }
        }
        // Gözlemci eklendiğinde ON_START çoktan geçmiş olabilir; o durumda
        // hiçbir olay gelmez ve bayrak hiç kurulmazdı.
        if (enabled && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            view.keepScreenOn = true
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            view.keepScreenOn = false
        }
    }
}
