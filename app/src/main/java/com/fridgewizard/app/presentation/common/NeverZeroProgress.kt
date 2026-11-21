package com.fridgewizard.app.presentation.common

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween

/**
 * Sıfırdan başlamayan doğrusal ilerleme çubuğu (issue #200, #201).
 *
 * Gösterilen değer her zaman `max(progress, startFloor).coerceIn(0f, 1f)`
 * olarak hesaplanır; böylece başlangıç adımında bile çubuk tamamen boş
 * görünmez (donatılmış ilerleme etkisi).
 *
 * Değer değişimleri [MotionTokens] ve [LocalReduceMotion] üzerinden yumuşatılır:
 * azaltılmış hareket açıkken süre sıfırlanır ve hedef değere anında oturur.
 * [emphasized] `true` iken çubuk kalınlaşır ve son düzlükte adımların daha
 * belirgin hissedilmesi için vurgulu hareket eğrisi ([MotionTokens.EmphasizedDecelerate])
 * kullanılır.
 *
 * @param progress Ham ilerleme oranı (`0f..1f`).
 * @param startFloor Taban oranı (`0f..1f`); [progress] bundan küçükse taban gösterilir.
 * @param modifier Çubuğa uygulanacak dış düzenleyici.
 * @param emphasized Son düzlük vurgusu: daha kalın çizgi ve vurgulu hareket eğrisi.
 * @param trackColor İz rengi; varsayılan `outlineVariant` her iki temada nötr kalır.
 */
@Composable
fun NeverZeroProgress(
    progress: Float,
    startFloor: Float,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    trackColor: Color = MaterialTheme.colorScheme.outlineVariant,
) {
    val safeProgress = if (progress.isNaN()) 0f else progress
    val safeFloor = if (startFloor.isNaN()) 0f else startFloor
    val targetProgress = maxOf(safeProgress, safeFloor).coerceIn(0f, 1f)

    val reduceMotion = LocalReduceMotion.current
    val durationMillis = if (emphasized) {
        MotionTokens.DURATION_SCREEN_MILLIS
    } else {
        MotionTokens.DURATION_MEDIUM_MILLIS
    }
    val easing = if (emphasized) {
        MotionTokens.EmphasizedDecelerate
    } else {
        MotionTokens.Standard
    }

    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = motionTween(
            durationMillis = durationMillis,
            easing = easing,
        ),
        label = "neverZeroProgress",
    )

    val targetHeight = if (emphasized) EMPHASIZED_TRACK_HEIGHT else DEFAULT_TRACK_HEIGHT
    val animatedHeight by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = motionTween(
            durationMillis = MotionTokens.DURATION_SHORT_MILLIS,
            easing = easing,
        ),
        label = "neverZeroProgressHeight",
    )

    // Azaltılmış harekette tween süresi zaten 0'dır; yine de ilk karede
    // ara coroutine gecikmesi kalmasın diye hedef değer doğrudan verilir.
    val displayedProgress = if (reduceMotion) targetProgress else animatedProgress
    val displayedHeight = if (reduceMotion) targetHeight else animatedHeight

    LinearProgressIndicator(
        progress = { displayedProgress },
        trackColor = trackColor,
        modifier = modifier.height(displayedHeight),
    )
}

private val DEFAULT_TRACK_HEIGHT = 4.dp
private val EMPHASIZED_TRACK_HEIGHT = 8.dp
