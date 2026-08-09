package com.fridgewizard.app.presentation.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween

/**
 * Buton etiketinin durum değişimi (issue #25): "Kaydet" → "Kaydedildi".
 *
 * Yeni etiket alttan yükselir, eskisi yukarı çıkar — işlemin tamamlandığını
 * ayrı bir onay mesajı olmadan söyler. Buton genişliği de sürülür, iki kelime
 * arasında sıçramaz.
 */
@Composable
fun <T> AnimatedButtonLabel(
    targetState: T,
    label: String,
    content: @Composable (T) -> Unit,
) {
    val enterSpec = motionTween<Float>(MotionTokens.DURATION_SHORT_MILLIS)
    val exitSpec = motionTween<Float>(MotionTokens.DURATION_SHORT_MILLIS)
    val offsetSpec = motionTween<IntOffset>(MotionTokens.DURATION_SHORT_MILLIS)
    val sizeSpec = motionTween<IntSize>(MotionTokens.DURATION_SHORT_MILLIS)

    AnimatedContent(
        targetState = targetState,
        transitionSpec = {
            val enter = fadeIn(animationSpec = enterSpec) +
                slideInVertically(animationSpec = offsetSpec) { height -> height / 2 }
            val exit = fadeOut(animationSpec = exitSpec) +
                slideOutVertically(animationSpec = offsetSpec) { height -> -height / 2 }
            (enter togetherWith exit).using(SizeTransform(clip = false) { _, _ -> sizeSpec })
        },
        label = label,
    ) { current -> content(current) }
}
