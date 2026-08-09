package com.fridgewizard.app.presentation.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Alt gezinme sekmelerinin büyük başlığı (Faz 5b): emoji + başlık,
 * isteğe bağlı açıklama satırı. TopAppBar yerine kullanılır.
 */
@Composable
fun TabHeader(
    emoji: String,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    // Genişlik bilinçli olarak çağırana bırakıldı: başlık bir `FlowRow` içinde
    // bir eylem düğmesiyle yan yana durduğunda kendi doğal genişliğinde kalmalı
    // ki düğme sığdığı sürece aynı satırda kalabilsin. `fillMaxWidth` içeride
    // olsaydı düğme her zaman alt satıra düşerdi (issue #14).
    Column(
        modifier = modifier
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = emoji, fontSize = 26.sp)
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        subtitle?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
