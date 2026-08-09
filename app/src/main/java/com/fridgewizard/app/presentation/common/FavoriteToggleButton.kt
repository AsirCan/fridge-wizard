package com.fridgewizard.app.presentation.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import com.fridgewizard.app.R
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween
import kotlinx.coroutines.flow.drop

/**
 * Favori kalbi (issue #25).
 *
 * Dokunuşta kalp önce ezilir, sonra yaylanarak yerine oturur — kaydedilen
 * şeyin "yakalandığı" hissi. Renk geçişi ayrı ve daha sakin sürer ki hareket
 * gürültüye dönüşmesin.
 *
 * Ölçek `graphicsLayer`'ın lambda biçiminde okunur: her karede yeniden
 * bileşim değil, yalnız katman güncellemesi olur.
 */
@Composable
fun FavoriteToggleButton(
    isFavorite: Boolean,
    recipeTitle: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = remember { Animatable(1f) }
    val currentFavorite by rememberUpdatedState(isFavorite)
    val reduceMotion by rememberUpdatedState(LocalReduceMotion.current)

    LaunchedEffect(Unit) {
        // `drop(1)`: ilk değer kartın mevcut durumudur. Atlanmazsa liste
        // kaydırılıp kartlar yeniden bileşildikçe duran kalpler sıçrardı —
        // animasyon yalnız kullanıcının değiştirdiği anda oynamalı.
        snapshotFlow { currentFavorite }
            .drop(1)
            .collect {
                if (reduceMotion) return@collect
                scale.snapTo(MotionTokens.TOGGLE_SQUASH_SCALE)
                scale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
    }

    val tint by animateColorAsState(
        targetValue = if (isFavorite) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = motionTween(MotionTokens.DURATION_SHORT_MILLIS),
        label = "favoriteTint",
    )

    IconButton(onClick = onToggle, modifier = modifier) {
        Icon(
            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = stringResource(
                if (isFavorite) R.string.saved_favorite_remove_desc else R.string.saved_favorite_add_desc,
                recipeTitle,
            ),
            tint = tint,
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
        )
    }
}
