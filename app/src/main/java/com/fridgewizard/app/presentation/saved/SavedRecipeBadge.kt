package com.fridgewizard.app.presentation.saved

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.R

/**
 * Kayıtlı tarifin sahiplenme ve pişirme sayacı rozetini tek noktadan çizer
 * (issue #202).
 *
 * Görsel ayrıcı (" · ") ekran okuyucuda noktalama gürültüsü üretmesin diye
 * tüm satır [clearAndSetSemantics] ile tek anlamlı cümleye çevrilir. Kural
 * üç durumda da tam cümle kaynaklarını kullanır; çalışma zamanında birleştirme
 * yapılmaz.
 */
@Composable
internal fun SavedRecipeBadge(
    isPersonalized: Boolean,
    cookCount: Int,
    modifier: Modifier = Modifier,
) {
    if (!isPersonalized && cookCount <= 0) return

    val visualText: String
    val a11yText: String
    when {
        isPersonalized && cookCount > 0 -> {
            visualText = pluralStringResource(
                R.plurals.saved_badge_personalized_and_cooked,
                cookCount,
                cookCount,
            )
            a11yText = pluralStringResource(
                R.plurals.saved_badge_personalized_and_cooked_desc,
                cookCount,
                cookCount,
            )
        }
        isPersonalized -> {
            visualText = stringResource(R.string.saved_badge_personalized)
            a11yText = visualText
        }
        else -> {
            visualText = pluralStringResource(
                R.plurals.saved_badge_cooked,
                cookCount,
                cookCount,
            )
            a11yText = visualText
        }
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.clearAndSetSemantics { contentDescription = a11yText },
    ) {
        Text(
            text = visualText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
