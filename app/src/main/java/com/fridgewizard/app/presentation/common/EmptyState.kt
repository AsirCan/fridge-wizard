package com.fridgewizard.app.presentation.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
 * [EmptyState] içinde gösterilen isteğe bağlı çıkış eylemi (issue #239).
 *
 * Etiket ve tıklama geri çağrısı birlikte taşınır; böylece etiketi olup
 * eylemi olmayan yarım bir durum kurulamaz.
 */
@Immutable
data class EmptyStateAction(
    val label: String,
    val onClick: () -> Unit,
    val testTag: String? = null,
)

/**
 * Boş durum: emoji illüstrasyonu + açıklama + isteğe bağlı eylem düğmesi
 * (Faz 5b D1–D2 tasarım dili, issue #239).
 *
 * Hareket katmanı (issue #25): boş ekran hazır çizilmiş gibi değil, yerine
 * yerleşiyormuş gibi gelir — emoji hafifçe büyür, metin ve varsa eylem bir tık
 * aşağıdan yükselir. Giriş **bir kez** oynar; liste boşaldığında yeniden
 * kurulduğu için doğal olarak tekrar görünür.
 *
 * [messageTestTag] mevcut testlerin dayandığı etiketi taşır; ekranlar bunu
 * kendi değeriyle geçer. [action] verildiğinde en az 48dp dokunma hedefiyle
 * çıkış düğmesi çizilir; verilmezse mevcut çağrılarla birebir aynı kalır.
 */
@Composable
fun EmptyState(
    emoji: String,
    message: String,
    messageTestTag: String,
    modifier: Modifier = Modifier,
    action: EmptyStateAction? = null,
) {
    // `MutableTransitionState(false)` + `targetState = true`: ilk bileşimde
    // görünmezden görünüre geçer, yani animasyon açılışta da oynar.
    val visibility = remember { MutableTransitionState(false).apply { targetState = true } }

    ScrollableViewportColumn(
        modifier = modifier,
        contentPadding = PaddingValues(32.dp),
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
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .testTag(messageTestTag),
                )
                if (action != null) {
                    FilledTonalButton(
                        onClick = action.onClick,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .padding(top = 16.dp)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .let { base ->
                                if (action.testTag != null) base.testTag(action.testTag) else base
                            },
                    ) {
                        Text(text = action.label)
                    }
                }
            }
        }
    }
}
