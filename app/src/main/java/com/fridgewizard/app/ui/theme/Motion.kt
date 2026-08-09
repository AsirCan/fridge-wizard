package com.fridgewizard.app.ui.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * Uygulamanın hareket sözlüğü (issue #25, ROADMAP §11a D3).
 *
 * Süre ve easing değerleri tek yerde tanımlanır; ekranlar kendi sayılarını
 * uydurmaz. Böylece geçişler tutarlı hızlanır/yavaşlar ve tek bir dosyadan
 * ayarlanabilir.
 *
 * Bu nesne bilinçli olarak **saf**tır (Compose'a bağlı tek şey `Easing`):
 * azaltılmış hareket kuralı cihaz olmadan unit testle sabitlenir — deponun
 * `SkeletonTiming` ile kurduğu düzenin aynısı.
 */
object MotionTokens {
    /**
     * Anlık geri bildirim: işaretleme, renk vurgusu, etiket değişimi.
     * Kullanıcı bunu "animasyon" olarak değil, arayüzün canlılığı olarak algılar.
     */
    const val DURATION_SHORT_MILLIS = 150

    /** Liste kaleminin girişi/çıkışı, boş durum belirmesi. */
    const val DURATION_MEDIUM_MILLIS = 250

    /** Ekran geçişinin toplam süresi. */
    const val DURATION_SCREEN_MILLIS = 300

    /**
     * Fade-through'da giden içeriğin kaybolma payı. Gelen içerik ancak bu süre
     * dolduktan sonra belirir; iki içerik üst üste binmez.
     */
    const val DURATION_SCREEN_FADE_OUT_MILLIS = 90

    /** Fade-through'da gelen içeriğin başlangıç ölçeği (Material 3 hareket dili). */
    const val FADE_THROUGH_INITIAL_SCALE = 0.92f

    /**
     * Ekran itilirken alttaki ekranın kayma payı (tam genişliğin böleni).
     * Paralaks: alttaki ekran daha az yol alır, derinlik hissi doğar.
     */
    const val PUSH_PARALLAX_DIVISOR = 4

    /** Favori kalbinin "bas–geri sıçra" hareketinde ezilme ölçeği. */
    const val TOGGLE_SQUASH_SCALE = 0.75f

    /** Material 3 standart easing: hızlı başlar, yumuşak durur. */
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Ekrana giren içerik: belirgin yavaşlayarak yerleşir. */
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Ekrandan çıkan içerik: hızlanarak uzaklaşır. */
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /**
     * Azaltılmış hareket tercihinde süre sıfırlanır.
     *
     * Animasyon **kaldırılır, iptal edilmez**: durum değişimi (kalem eklendi,
     * ekran değişti, favori işaretlendi) aynen gerçekleşir, yalnız aradaki
     * hareket görünmez. Bu ayrım issue #25'in kabul ölçütüdür — "azaltılmış
     * hareket tercihinde deneyim bozulmaz".
     */
    fun durationMillis(base: Int, reduceMotion: Boolean): Int = if (reduceMotion) 0 else base
}

/**
 * Kullanıcının sistemdeki "animasyonları kaldır" tercihi.
 *
 * Varsayılan `false`'tır; gerçek değeri [FridgeWizardTheme] sağlar. Test ve
 * önizlemeler bunu doğrudan sağlayarak azaltılmış hareket dünyasını kurabilir —
 * sistem ayarını değiştirmek `WRITE_SECURE_SETTINGS` isterdi.
 */
val LocalReduceMotion = staticCompositionLocalOf { false }

/**
 * Token süresini azaltılmış hareket tercihine göre uygulayan `tween`.
 *
 * Çağıran taraf `LocalReduceMotion`'ı elle okumaz; kural tek yerde kalır.
 */
@Composable
fun <T> motionTween(
    durationMillis: Int,
    easing: Easing = MotionTokens.Standard,
    delayMillis: Int = 0,
): TweenSpec<T> {
    val reduceMotion = LocalReduceMotion.current
    return tween(
        durationMillis = MotionTokens.durationMillis(durationMillis, reduceMotion),
        delayMillis = MotionTokens.durationMillis(delayMillis, reduceMotion),
        easing = easing,
    )
}

/**
 * Yerleşim kaymaları için yay: mesafe değiştiğinde süre de değişsin diye
 * `tween` yerine `spring` kullanılır (liste kalemlerinin yer değiştirmesi).
 * Azaltılmış harekette anlık `tween(0)`'a düşer.
 */
@Composable
fun <T> motionSpring(
    dampingRatio: Float = Spring.DampingRatioNoBouncy,
    stiffness: Float = Spring.StiffnessMediumLow,
    visibilityThreshold: T? = null,
): FiniteAnimationSpec<T> = if (LocalReduceMotion.current) {
    tween(durationMillis = 0)
} else {
    spring(dampingRatio = dampingRatio, stiffness = stiffness, visibilityThreshold = visibilityThreshold)
}

/**
 * Sistemin animasyon ölçeğini **canlı** izler.
 *
 * `Settings.Global.getFloat` tek seferlik okunsaydı kullanıcı erişilebilirlik
 * ayarını değiştirdiğinde uygulamayı yeniden başlatana kadar eski davranış
 * sürerdi. `ContentObserver` bunu aynı oturumda uygular.
 */
@Composable
internal fun rememberSystemReduceMotion(): State<Boolean> {
    val context = LocalContext.current
    return produceState(initialValue = context.isReduceMotionEnabled(), context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                value = context.isReduceMotionEnabled()
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        // İlk okuma ile kayıt arasında ayar değişmiş olabilir.
        value = context.isReduceMotionEnabled()
        awaitDispose { resolver.unregisterContentObserver(observer) }
    }
}

/**
 * Animatör ölçeği 0 ise kullanıcı animasyonları kapatmıştır
 * (Ayarlar → Erişilebilirlik → Animasyonları kaldır).
 */
private fun Context.isReduceMotionEnabled(): Boolean =
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
