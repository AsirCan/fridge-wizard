package com.fridgewizard.app.presentation.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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
        shadowElevation = 1.dp,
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
    content: @Composable ColumnScope.() -> Unit,
) {
    // Tıklamayı Surface'in kendi aşırı yüklemesi verir: ripple ve odak
    // göstergesi kartın köşe yarıçapına göre kırpılır. Rolü Material3
    // kendisi koymadığı için burada açıkça bildiriyoruz.
    Surface(
        onClick = onClick,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics { role = Role.Button },
        shape = shape,
        color = containerColor,
        shadowElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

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
 * Yuvarlatılmış kare rozet (issue #241): `primaryContainer` zemin,
 * `onPrimaryContainer` içerik. Dekoratif kullanımda [contentDescription]
 * `null` geçilir; TalkBack rozeti okumaz.
 */
@Composable
fun BrandIconBadge(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    BrandBadgeSurface(modifier) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * Tek harfli [BrandIconBadge] (issue #241); malzeme satırlarında ilk harf
 * yerine kullanılır. Harf yalnız görsel ipucudur, semantikten çıkarılır.
 */
@Composable
fun BrandIconBadge(
    letter: String,
    modifier: Modifier = Modifier,
) {
    BrandBadgeSurface(modifier.clearAndSetSemantics { }) {
        Text(
            text = letter,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun BrandBadgeSurface(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Surface(
        modifier = modifier.size(44.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center, content = content)
    }
}
