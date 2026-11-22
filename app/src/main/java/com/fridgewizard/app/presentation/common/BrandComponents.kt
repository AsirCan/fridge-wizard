package com.fridgewizard.app.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Marka kartının temel yüzeyi (issue #241, Faz 3).
 *
 * "B · Yeşil" düzeninde kartlar açık temada beyaz (`surfaceContainerLow`),
 * koyu temada tonal olarak ayrışan yüzeylerdir. Hafif gölge yalnız açık
 * temada görünür; koyu temada ton farkı yeterlidir. Renkler doğrudan
 * yazılmaz, tema rollerinden okunur.
 *
 * @param containerColor kart zeminini değiştirmek gerektiğinde (ör. hata
 *   kartında `errorContainer`) kullanılır; varsayılan marka kartı rengidir.
 * @param contentPadding kartın iç dolgusu; satır bazlı kartlarda daraltılabilir.
 */
@Composable
fun BrandCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape: Shape = RoundedCornerShape(20.dp),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = containerColor,
        shadowElevation = brandCardShadowElevation(),
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/**
 * Tıklanabilir [BrandCard]. Semantik rolü [Role.Button]'dur ve dokunma
 * alanı en az 48dp'dir; kartın tamamı tek bir eylem olarak okunur.
 */
@Composable
fun BrandCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape: Shape = RoundedCornerShape(20.dp),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shadowElevation = brandCardShadowElevation()
    if (onClickLabel == null) {
        // Tıklamayı Surface'in kendi aşırı yüklemesi verir: ripple ve odak
        // göstergesi kartın köşe yarıçapına göre kırpılır. Rolü Material3
        // kendisi koymadığı için burada açıkça bildiriyoruz.
        Surface(
            onClick = onClick,
            modifier = modifier.semantics { role = Role.Button },
            shape = shape,
            color = containerColor,
            shadowElevation = shadowElevation,
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        // Material3 Surface(onClick) `onClickLabel` parametresi açmadığı için
        // aynı görsel ve erişilebilirlik katmanını (tema gölgesi, 48dp minimum
        // dokunma alanı, köşe kırpma, LocalContentColor) doğrudan
        // `clickable(onClickLabel = ...)` ile kurarız.
        Box(
            modifier = modifier
                .minimumInteractiveComponentSize()
                .shadow(elevation = shadowElevation, shape = shape, clip = false)
                .background(color = containerColor, shape = shape)
                .clip(shape)
                .clickable(
                    onClickLabel = onClickLabel,
                    role = Role.Button,
                    onClick = onClick,
                ),
            propagateMinConstraints = true,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColorFor(containerColor)) {
                Column(modifier = Modifier.padding(contentPadding), content = content)
            }
        }
    }
}

/**
 * Koyu temada gölge yerine tonal yüzey ayrımı kullanılır; açık temada
 * kartlar hafif 1dp gölge taşır. Sistem teması yerine etkin tema şemasının
 * yüzey parlaklığına bakılır ki uygulama içi tema tercihi de doğru yansısın.
 */
@Composable
private fun brandCardShadowElevation(): Dp =
    if (MaterialTheme.colorScheme.surface.luminance() < DARK_SURFACE_LUMINANCE_THRESHOLD) {
        0.dp
    } else {
        LIGHT_CARD_SHADOW_ELEVATION
    }

private const val DARK_SURFACE_LUMINANCE_THRESHOLD = 0.5f
private val LIGHT_CARD_SHADOW_ELEVATION = 1.dp

/**
 * Tam genişlikte, 56dp yüksekliğinde hap biçimli birincil eylem (issue #241).
 *
 * Mevcut Material [Button] bileşenini sarar: `enabled` ve olası yükleme
 * durumu çağıran tarafça yönetilir, bileşenin kendi durumu yoktur.
 */
@Composable
fun BrandPrimaryCta(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = text, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * Tek harfli rozet (issue #241): `primaryContainer` zemin, `onPrimaryContainer`
 * içerik; malzeme satırlarında ilk harf yerine kullanılır. Harf yalnız görsel
 * ipucudur, semantikten çıkarılır.
 */
@Composable
fun BrandIconBadge(
    letter: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clearAndSetSemantics { }
            .size(44.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = letter,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}
