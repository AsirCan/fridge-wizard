package com.fridgewizard.app.presentation.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.ui.theme.shimmerPlaceholder
import kotlinx.coroutines.delay

/**
 * İskeletin görünürlüğünü [SkeletonTiming] politikasına göre sürer (issue #36).
 *
 * Zaman kaynağı kare saatidir (`withFrameMillis`): Compose test saati bunu
 * deterministik ilerletir, gerçek cihazda da tek doğruluk kaynağıdır.
 *
 * @return iskelet çizilmeli mi
 */
@Composable
fun rememberSkeletonVisible(isLoading: Boolean): Boolean {
    var isVisible by remember { mutableStateOf(false) }
    var visibleSinceMillis by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isLoading) {
        if (isLoading) {
            // Yükleme eşikten önce biterse bu bekleme iptal olur ve iskelet
            // hiç görünmez — istenen davranış budur.
            delay(SkeletonTiming.APPEAR_DELAY_MILLIS)
            visibleSinceMillis = withFrameMillis { it }
            isVisible = true
        } else if (isVisible) {
            val remaining = SkeletonTiming.remainingVisibleMillis(
                visibleSinceMillis = visibleSinceMillis,
                nowMillis = withFrameMillis { it },
            )
            if (remaining > 0) delay(remaining)
            isVisible = false
        }
    }

    return isVisible
}

/**
 * Tarif ekranının yükleme iskeleti: başlık, meta çipleri, malzeme satırları ve
 * adım blokları gerçek tarif düzenini taklit eder — içerik gelince düzen
 * sıçraması olmaz.
 *
 * Bloklara `contentDescription` verilmez: TalkBack için gürültü olurdu,
 * durumu ekrandaki yerelleştirilmiş yükleme metni zaten anlatıyor.
 */
@Composable
fun RecipeSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SkeletonBlock(widthFraction = 0.7f, height = 28.dp)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(width = 72.dp, height = 24.dp)
                        .shimmerPlaceholder(CircleShape),
                )
            }
        }

        SkeletonBlock(widthFraction = 0.4f, height = 20.dp, topPadding = 8.dp)
        repeat(3) { SkeletonBlock(widthFraction = 0.9f, height = 16.dp) }

        SkeletonBlock(widthFraction = 0.35f, height = 20.dp, topPadding = 8.dp)
        repeat(3) { SkeletonBlock(widthFraction = 1f, height = 40.dp) }
    }
}

/**
 * Liste ekranlarının (kayıtlı tarifler, alışveriş listesi, tanıma adayları)
 * kart satırı iskeleti.
 */
@Composable
fun ListSkeleton(
    modifier: Modifier = Modifier,
    rowCount: Int = 4,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(rowCount) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .shimmerPlaceholder(),
            )
        }
    }
}

@Composable
private fun SkeletonBlock(
    widthFraction: Float,
    height: androidx.compose.ui.unit.Dp,
    topPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    Box(
        modifier = Modifier
            .padding(top = topPadding)
            .fillMaxWidth(widthFraction)
            .height(height)
            .shimmerPlaceholder(),
    )
}
