package com.fridgewizard.app.presentation.ingredients

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.KitchenReadiness
import com.fridgewizard.app.core.model.KitchenReadinessStep
import com.fridgewizard.app.presentation.common.NeverZeroProgress
import com.fridgewizard.app.presentation.ingredients.IngredientsAction.DismissKitchenReadinessCard
import com.fridgewizard.app.presentation.ingredients.IngredientsAction.KitchenReadinessPrimaryClick

/**
 * Malzemeler ekranının üstünde gösterilen kapatılabilir "Mutfağın hazırlığı"
 * kartı (issue #200).
 *
 * Bilgi bloğu (başlık + ilerleme çubuğu + sıradaki adım açıklaması) TalkBack
 * için [clearAndSetSemantics] ile tek cümlede birleştirilir; birincil eylem ve
 * kapatma düğmeleri ayrıca odaklanabilir kalır.
 */
@Composable
internal fun KitchenReadinessCard(
    readiness: KitchenReadiness,
    onAction: (IngredientsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nextStep = readiness.nextStep ?: return
    val stepCopy = nextStep.toReadinessStepCopy()

    val title = if (readiness.isFinalStretch) {
        pluralStringResource(
            R.plurals.kitchen_readiness_final_stretch_title,
            readiness.remainingCount,
            readiness.remainingCount,
        )
    } else {
        stringResource(R.string.kitchen_readiness_title, readiness.percent)
    }
    val description = stringResource(stepCopy.descriptionRes)
    val primaryButtonLabel = stringResource(stepCopy.actionLabelRes)
    val summaryDescription = stringResource(
        R.string.kitchen_readiness_summary_content_desc,
        readiness.percent,
        KitchenReadiness.TOTAL_STEPS,
        readiness.completedCount,
        primaryButtonLabel,
    )

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("kitchen_readiness_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 12.dp)
                        .testTag("kitchen_readiness_info")
                        .clearAndSetSemantics { contentDescription = summaryDescription },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Kapatma düğmesinin sağ üstteki 48dp dokunma alanıyla çakışmaması
                    // için sağdan pay bırakılır; sabit yükseklik verilmez ki %200 yazı
                    // ölçeğinde başlık birden çok satıra sarılabilsin.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(end = 40.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    NeverZeroProgress(
                        progress = readiness.percent / 100f,
                        startFloor = KitchenReadiness.FLOOR_PERCENT / 100f,
                        emphasized = readiness.isFinalStretch,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kitchen_readiness_progress"),
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = { onAction(DismissKitchenReadinessCard) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                        .testTag("kitchen_readiness_dismiss_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(
                            R.string.kitchen_readiness_dismiss_content_desc,
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            TextButton(
                onClick = { onAction(KitchenReadinessPrimaryClick) },
                modifier = Modifier
                    .padding(top = 4.dp, end = 12.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("kitchen_readiness_primary_button"),
            ) {
                Text(text = primaryButtonLabel)
            }
        }
    }
}

private data class ReadinessStepCopy(
    @StringRes val descriptionRes: Int,
    @StringRes val actionLabelRes: Int,
)

private fun KitchenReadinessStep.toReadinessStepCopy(): ReadinessStepCopy = when (this) {
    KitchenReadinessStep.ONBOARDING -> ReadinessStepCopy(
        descriptionRes = R.string.kitchen_readiness_desc_onboarding,
        actionLabelRes = R.string.kitchen_readiness_action_onboarding,
    )
    KitchenReadinessStep.PANTRY -> ReadinessStepCopy(
        descriptionRes = R.string.kitchen_readiness_desc_pantry,
        actionLabelRes = R.string.kitchen_readiness_action_pantry,
    )
    KitchenReadinessStep.SERVINGS -> ReadinessStepCopy(
        descriptionRes = R.string.kitchen_readiness_desc_servings,
        actionLabelRes = R.string.kitchen_readiness_action_servings,
    )
    KitchenReadinessStep.FIRST_RECIPE -> ReadinessStepCopy(
        descriptionRes = R.string.kitchen_readiness_desc_first_recipe,
        actionLabelRes = R.string.kitchen_readiness_action_first_recipe,
    )
    KitchenReadinessStep.FIRST_SAVE -> ReadinessStepCopy(
        descriptionRes = R.string.kitchen_readiness_desc_first_save,
        actionLabelRes = R.string.kitchen_readiness_action_first_save,
    )
    KitchenReadinessStep.DIET_PREFERENCES -> ReadinessStepCopy(
        descriptionRes = R.string.kitchen_readiness_desc_diet,
        actionLabelRes = R.string.kitchen_readiness_action_diet,
    )
    KitchenReadinessStep.SHOPPING_LIST -> ReadinessStepCopy(
        descriptionRes = R.string.kitchen_readiness_desc_shopping,
        actionLabelRes = R.string.kitchen_readiness_action_shopping,
    )
    KitchenReadinessStep.COOKING_MODE -> ReadinessStepCopy(
        descriptionRes = R.string.kitchen_readiness_desc_cooking,
        actionLabelRes = R.string.kitchen_readiness_action_cooking,
    )
}
