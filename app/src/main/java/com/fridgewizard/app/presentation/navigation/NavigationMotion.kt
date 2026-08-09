package com.fridgewizard.app.presentation.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.navigation.NavBackStackEntry
import com.fridgewizard.app.ui.theme.MotionTokens

/**
 * Ekran geçişlerinin dili (issue #25, ROADMAP §11a D3).
 *
 * İki hareket vardır ve ayrım kullanıcının zihnindeki modele karşılık gelir:
 *
 * | Hareket | Ne zaman | Anlamı |
 * |---|---|---|
 * | **Fade-through** | Sekme ↔ sekme | "Yan yana duran iki yerden diğerine geçtim" |
 * | **Paralaks itme** | Sekme → akış ekranı, detay, geri | "Üstüne yeni bir ekran açtım / kapattım" |
 *
 * Sekmeler arasında kaydırma kullanılmaz: sekmelerin sabit bir soldan-sağa
 * sırası olduğu izlenimi verirdi, oysa alt çubuktan herhangi birine
 * atlanabiliyor.
 */
internal object NavigationMotion {
    /**
     * İki uç da alt gezinme sekmesi mi? Sekme değişimi "yanal" bir harekettir;
     * yığına ekleme/çıkarma değildir.
     *
     * Saf tutuldu: NavHost kurmadan, cihaz olmadan test edilir.
     */
    fun isLateral(topLevelRoutes: Set<String>, fromRoute: String?, toRoute: String?): Boolean =
        fromRoute != null &&
            toRoute != null &&
            fromRoute != toRoute &&
            fromRoute in topLevelRoutes &&
            toRoute in topLevelRoutes
}

/**
 * Ekrana giren hedefin animasyonu.
 *
 * @param pop geri gidiliyorsa true — itme yönü tersine döner.
 */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.appEnterTransition(
    topLevelRoutes: Set<String>,
    reduceMotion: Boolean,
    pop: Boolean = false,
): EnterTransition {
    // Azaltılmış hareket: ekran anında yerini alır. Geçiş "hızlandırılmaz",
    // tamamen kaldırılır — yarı hızlı bir kayma da rahatsız edici olurdu.
    if (reduceMotion) return EnterTransition.None

    if (NavigationMotion.isLateral(topLevelRoutes, initialState.routeName(), targetState.routeName())) {
        // Gelen içerik, gidenin kaybolmasını bekler; iki ekran üst üste binmez.
        val spec = tween<Float>(
            durationMillis = MotionTokens.DURATION_SCREEN_MILLIS - MotionTokens.DURATION_SCREEN_FADE_OUT_MILLIS,
            delayMillis = MotionTokens.DURATION_SCREEN_FADE_OUT_MILLIS,
            easing = MotionTokens.EmphasizedDecelerate,
        )
        return fadeIn(animationSpec = spec) +
            scaleIn(initialScale = MotionTokens.FADE_THROUGH_INITIAL_SCALE, animationSpec = spec)
    }

    return slideIntoContainer(
        towards = if (pop) SlideDirection.End else SlideDirection.Start,
        animationSpec = tween(
            durationMillis = MotionTokens.DURATION_SCREEN_MILLIS,
            easing = MotionTokens.EmphasizedDecelerate,
        ),
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = MotionTokens.DURATION_SCREEN_FADE_OUT_MILLIS,
            easing = LinearEasing,
        ),
    )
}

/** Ekrandan çıkan hedefin animasyonu. Bkz. [appEnterTransition]. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.appExitTransition(
    topLevelRoutes: Set<String>,
    reduceMotion: Boolean,
    pop: Boolean = false,
): ExitTransition {
    if (reduceMotion) return ExitTransition.None

    if (NavigationMotion.isLateral(topLevelRoutes, initialState.routeName(), targetState.routeName())) {
        return fadeOut(
            animationSpec = tween(
                durationMillis = MotionTokens.DURATION_SCREEN_FADE_OUT_MILLIS,
                easing = LinearEasing,
            ),
        )
    }

    // Alttaki ekran tam genişlik değil, yalnız bir payı kadar kayar: üstteki
    // ekranın önde olduğu hissi buradan doğar.
    return slideOutOfContainer(
        towards = if (pop) SlideDirection.End else SlideDirection.Start,
        animationSpec = tween(
            durationMillis = MotionTokens.DURATION_SCREEN_MILLIS,
            easing = MotionTokens.EmphasizedAccelerate,
        ),
        targetOffset = { fullSlide -> fullSlide / MotionTokens.PUSH_PARALLAX_DIVISOR },
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = MotionTokens.DURATION_SCREEN_MILLIS,
            easing = LinearEasing,
        ),
    )
}

/**
 * Navigation'ın hedefe verdiği ad. Tip güvenli rotalarda bu, rota sınıfının
 * tam nitelikli adıdır (argümanlı rotalarda sonuna kalıp eklenir) — sekme
 * karşılaştırması bu yüzden tam eşleşmeyle yapılır.
 */
private fun NavBackStackEntry.routeName(): String? = destination.route
