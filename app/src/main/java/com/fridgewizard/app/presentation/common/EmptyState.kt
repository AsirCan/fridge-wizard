package com.fridgewizard.app.presentation.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween

/**
 * Boş durum: emoji illüstrasyonu + açıklama (Faz 5b D1–D2 tasarım dili).
 *
 * Hareket katmanı (issue #25): boş ekran hazır çizilmiş gibi değil, yerine
 * yerleşiyormuş gibi gelir — emoji hafifçe büyür, metin bir tık aşağıdan
 * yükselir. Giriş **bir kez** oynar; liste boşaldığında yeniden kurulduğu için
 * doğal olarak tekrar görünür.
 *
 * [messageTestTag] mevcut testlerin dayandığı etiketi taşır; ekranlar bunu
 * kendi değeriyle geçer.
 */
@Composable
fun EmptyState(
    emoji: String,
    message: String,
    messageTestTag: String,
    modifier: Modifier = Modifier,
) {
    // `MutableTransitionState(false)` + `targetState = true`: ilk bileşimde
    // görünmezden görünüre geçer, yani animasyon açılışta da oynar.
    val visibility = remember { MutableTransitionState(false).apply { targetState = true } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AnimatedVisibility(
            visibleState = visibility,
            enter = fadeIn(animationSpec = motionTween(MotionTokens.DURATION_MEDIUM_MILLIS)) +
                scaleIn(
                    initialScale = MotionTokens.FADE_THROUGH_INITIAL_SCALE,
                    animationSpec = motionTween(
                        durationMillis = MotionTokens.DURATION_MEDIUM_MILLIS,
                        easing = MotionTokens.EmphasizedDecelerate,
                    ),
                ),
        ) {
            Text(text = emoji, fontSize = 44.sp)
        }
        AnimatedVisibility(
            visibleState = visibility,
            enter = fadeIn(
                animationSpec = motionTween(
                    durationMillis = MotionTokens.DURATION_MEDIUM_MILLIS,
                    delayMillis = MotionTokens.DURATION_SCREEN_FADE_OUT_MILLIS,
                ),
            ) + slideInVertically(
                animationSpec = motionTween(
                    durationMillis = MotionTokens.DURATION_MEDIUM_MILLIS,
                    easing = MotionTokens.EmphasizedDecelerate,
                    delayMillis = MotionTokens.DURATION_SCREEN_FADE_OUT_MILLIS,
                ),
                initialOffsetY = { height -> height / 2 },
            ),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag(messageTestTag),
            )
        }
    }
}
