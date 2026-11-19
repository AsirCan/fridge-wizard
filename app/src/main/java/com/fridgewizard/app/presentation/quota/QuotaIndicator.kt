package com.fridgewizard.app.presentation.quota

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.R
import com.fridgewizard.app.domain.model.RecipeQuota

/**
 * Aylık tarif üretim kotasını gösteren kart (issue #204).
 *
 * Kullanıcı sınırına çarpmadan önce ilerlemeyi gösterir ("Bu ay 23/30 tarif").
 * Bilgi bloğu (etiket + ilerleme çubuğu) TalkBack'te çift okumayı önlemek için
 * [clearAndSetSemantics] ile tek bir semantik düğümde birleştirilir; kota
 * dolduğunda ve [onSeeOptions] verildiğinde yükseltme ekranına giden ikincil
 * eylem ayrıca odaklanabilir kalır.
 */
@Composable
fun QuotaIndicator(
    quota: RecipeQuota,
    onSeeOptions: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.quota_indicator_label, quota.used, quota.limit)
    val seeOptionsAction = onSeeOptions?.takeIf { quota.isExhausted }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("quota_indicator"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = if (seeOptionsAction != null) 4.dp else 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {
                        contentDescription = label
                    },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                LinearProgressIndicator(
                    progress = { quota.progress },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (seeOptionsAction != null) {
                TextButton(
                    onClick = seeOptionsAction,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("quota_indicator_see_options"),
                ) {
                    Text(text = stringResource(R.string.quota_indicator_see_options))
                }
            }
        }
    }
}
