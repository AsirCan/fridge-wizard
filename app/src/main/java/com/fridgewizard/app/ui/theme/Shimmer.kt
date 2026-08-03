package com.fridgewizard.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Yükleme iskeletlerinin kayan parlaklık efekti (issue #36).
 *
 * Ek bağımlılık kullanılmaz: `rememberInfiniteTransition` + kayan
 * `Brush.linearGradient` yeterli. Animasyon değeri yalnız çizim aşamasında
 * okunur; böylece her karede yeniden kompozisyon değil, yalnız yeniden çizim
 * tetiklenir.
 *
 * Sistemde animasyonlar kapalıysa (animator ölçeği 0) shimmer durur ve düz bir
 * yer tutucu kalır — hareket duyarlılığı olan kullanıcı için erişilebilirlik
 * gereği; deneyimin geri kalanı bozulmaz.
 */
@Composable
fun Modifier.shimmerPlaceholder(
    shape: Shape = ShimmerDefaults.Shape,
    baseColor: Color = ShimmerDefaults.baseColor(),
    highlightColor: Color = ShimmerDefaults.highlightColor(),
): Modifier {
    if (rememberReduceMotionEnabled()) {
        return clip(shape).background(baseColor)
    }

    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = ShimmerDefaults.DURATION_MILLIS, easing = LinearEasing),
        ),
        label = "shimmerProgress",
    )

    return clip(shape).drawBehind {
        val bandWidth = size.width * ShimmerDefaults.BAND_WIDTH_RATIO
        // Şerit soldan tamamen dışarıdan başlar, sağdan tamamen dışarı çıkar.
        val startX = -bandWidth + progress.value * (size.width + 2 * bandWidth)
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(baseColor, highlightColor, baseColor),
                start = Offset(startX, 0f),
                end = Offset(startX + bandWidth, 0f),
            ),
        )
    }
}

/**
 * Shimmer görünüm ve süre sabitleri. Süre/easing token'ları hareket sözlüğünün
 * ilk girdisidir; #25 (geçiş ve liste animasyonları) buraya bağlanacak.
 */
object ShimmerDefaults {
    const val DURATION_MILLIS = 1_200
    const val BAND_WIDTH_RATIO = 0.6f
    val Shape: Shape = RoundedCornerShape(8.dp)

    @Composable
    fun baseColor(): Color = MaterialTheme.colorScheme.surfaceVariant

    @Composable
    fun highlightColor(): Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
}

/**
 * Sistem animasyon ölçeği 0 ise kullanıcı animasyonları kapatmıştır
 * (Ayarlar → Erişilebilirlik → Animasyonları kaldır).
 */
@Composable
fun rememberReduceMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}
