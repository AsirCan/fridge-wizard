package com.fridgewizard.app.presentation.report

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.common.toReportMessageRes
import com.fridgewizard.shared.contract.ReportReason
import com.fridgewizard.shared.contract.ReportRequestLimits
import java.util.Locale

/**
 * AI ile üretilen tariflerde gösterilen erişilebilir "Bu tarifi bildir" düğmesi
 * (issue #235, ADR-0025).
 *
 * Yalnızca AI çıktısı gösteren yüzeylerde çağrılır; içe aktarılan tariflerde
 * (`sourceUrl != null` veya `ImportPreviewScreen`) bestelenmez.
 */
@Composable
fun ReportRecipeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .testTag("report_recipe_button"),
    ) {
        Icon(
            imageVector = Icons.Filled.Warning,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = stringResource(R.string.report_recipe_action))
    }
}

/**
 * Uygulamadan çıkmadan AI içerik bildirimi gönderme alt sayfası (issue #235,
 * ADR-0025).
 *
 * Tüm form durumu [state] üzerinden ViewModel'de tutulur; ekran döndürmede
 * seçilen neden, yorum ve başarı durumu korunur.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportRecipeSheet(
    state: RecipeReportUiState,
    onSelectReason: (ReportReason) -> Unit,
    onCommentChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    onHideRecipe: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets.navigationBars },
        modifier = Modifier.testTag("report_recipe_modal_sheet"),
    ) {
        ReportRecipeSheetContent(
            state = state,
            onSelectReason = onSelectReason,
            onCommentChange = onCommentChange,
            onSubmit = onSubmit,
            onDismiss = onDismiss,
            onHideRecipe = onHideRecipe,
        )
    }
}

/**
 * Bildirim alt sayfasının durumsuz gövdesi.
 *
 * [ModalBottomSheet] olmadan ekran görüntüsü, erişilebilirlik ve adaptif düzen
 * kapılarında doğrudan çizilebilmesi için ayrı tutulur.
 */
@Composable
fun ReportRecipeSheetContent(
    state: RecipeReportUiState,
    onSelectReason: (ReportReason) -> Unit,
    onCommentChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    onHideRecipe: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp)
            .testTag("report_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.isSubmitted) {
            ReportSuccessBody(
                onHideRecipe = onHideRecipe,
                onDismiss = onDismiss,
            )
        } else {
            ReportFormBody(
                state = state,
                onSelectReason = onSelectReason,
                onCommentChange = onCommentChange,
                onSubmit = onSubmit,
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
private fun ReportFormBody(
    state: RecipeReportUiState,
    onSelectReason: (ReportReason) -> Unit,
    onCommentChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedStateText = stringResource(R.string.report_reason_selected_state)
    val notSelectedStateText = stringResource(R.string.report_reason_not_selected_state)

    Text(
        text = stringResource(R.string.report_sheet_title),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { heading() }
            .testTag("report_sheet_title"),
    )
    Text(
        text = stringResource(R.string.report_sheet_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    )

    Text(
        text = stringResource(R.string.report_reason_group_heading),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { heading() }
            .testTag("report_reason_group_heading"),
    )

    // Tek seçimli neden listesi: selectableGroup + Role.RadioButton + ≥48dp satır hedefi.
    // Kapsayıcı Column'a contentDescription verilmez (fazladan boş odak durağı oluşturur).
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .testTag("report_reason_group"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ReportReason.entries.forEach { reason ->
            val selected = state.selectedReason == reason
            val label = stringResource(reason.toLabelRes())
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(
                        selected = selected,
                        enabled = !state.isSubmitting,
                        role = Role.RadioButton,
                        onClick = { onSelectReason(reason) },
                    )
                    .semantics(mergeDescendants = true) {
                        stateDescription = if (selected) selectedStateText else notSelectedStateText
                    }
                    .padding(vertical = 8.dp)
                    .testTag("report_reason_${reason.name.lowercase(Locale.ROOT)}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(
                    selected = selected,
                    onClick = null,
                    enabled = !state.isSubmitting,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    val counterText = stringResource(
        R.string.report_comment_counter,
        state.comment.length,
        ReportRequestLimits.MAX_COMMENT_LENGTH,
    )
    val counterContentDesc = stringResource(
        R.string.report_comment_counter_content_desc,
        state.comment.length,
        ReportRequestLimits.MAX_COMMENT_LENGTH,
    )
    OutlinedTextField(
        value = state.comment,
        onValueChange = { onCommentChange(it.take(ReportRequestLimits.MAX_COMMENT_LENGTH)) },
        enabled = !state.isSubmitting,
        label = { Text(stringResource(R.string.report_comment_label)) },
        placeholder = { Text(stringResource(R.string.report_comment_placeholder)) },
        supportingText = {
            Text(
                text = counterText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = counterContentDesc }
                    .testTag("report_comment_counter"),
            )
        },
        singleLine = false,
        minLines = 2,
        maxLines = 4,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("report_comment_field"),
    )

    val error = state.error
    if (error != null) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier
                .fillMaxWidth()
                // Canlı bölge metinle aynı birleşik düğümde olmalı ki TalkBack
                // hatayı gerçekten duyursun (boş dış Surface sessiz kalır).
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .testTag("report_error_banner"),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(20.dp),
                )
                Text(
                    text = stringResource(error.toReportMessageRes()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    val submitLabel = stringResource(
        when {
            state.isSubmitting -> R.string.report_submitting_button
            state.error != null -> R.string.report_retry_button
            else -> R.string.report_submit_button
        },
    )
    Button(
        onClick = onSubmit,
        enabled = state.canSubmit,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("report_submit_button"),
    ) {
        if (state.isSubmitting) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(18.dp)
                    .testTag("report_submitting_indicator"),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = submitLabel)
    }

    TextButton(
        onClick = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .testTag("report_cancel_button"),
    ) {
        Text(text = stringResource(R.string.report_cancel_button))
    }
}

@Composable
private fun ReportSuccessBody(
    onHideRecipe: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp),
        )
        Text(
            text = stringResource(R.string.report_success_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                }
                .testTag("report_success_title"),
        )
        Text(
            text = stringResource(R.string.report_success_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("report_success_body"),
        )
        OutlinedButton(
            onClick = onHideRecipe,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("report_hide_recipe_button"),
        ) {
            Text(text = stringResource(R.string.report_hide_recipe_button))
        }
        Button(
            onClick = onDismiss,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("report_done_button"),
        ) {
            Text(text = stringResource(R.string.report_done_button))
        }
    }
}

/**
 * Geçmiş ve kayıtlı tarif detayında "Tarifi gizle" seçildiğinde mevcut silme
 * yolunu onay alarak yürüten iletişim kutusu (issue #235).
 */
@Composable
fun HideReportedRecipeConfirmDialog(
    @StringRes titleRes: Int,
    @StringRes messageRes: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(titleRes)) },
        text = { Text(text = stringResource(messageRes)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .testTag("report_hide_confirm_button"),
            ) {
                Text(text = stringResource(R.string.report_hide_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .testTag("report_hide_cancel_button"),
            ) {
                Text(text = stringResource(R.string.report_hide_dialog_cancel))
            }
        },
        modifier = Modifier.testTag("report_hide_confirm_dialog"),
    )
}

@StringRes
internal fun ReportReason.toLabelRes(): Int = when (this) {
    ReportReason.HARMFUL -> R.string.report_reason_harmful
    ReportReason.WRONG_ALLERGEN -> R.string.report_reason_wrong_allergen
    ReportReason.INAPPROPRIATE -> R.string.report_reason_inappropriate
    ReportReason.INCORRECT -> R.string.report_reason_incorrect
    ReportReason.OTHER -> R.string.report_reason_other
}
