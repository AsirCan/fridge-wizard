package com.fridgewizard.app.presentation.pantry

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.PantryExpiryStatus
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.presentation.common.EmptyState
import com.fridgewizard.app.presentation.common.formatQuantity
import com.fridgewizard.app.presentation.common.listItemMotion
import com.fridgewizard.app.presentation.common.toLabelRes
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween

/**
 * Kiler ekranı (issue #21): kalıcı "evde hep var" listesi.
 *
 * Alt gezinmeye sekme eklenmedi (ürün kararı): Türkçe etiketlerle beşinci
 * sekme küçük ekran + büyük fontta sıkışıyor. Ekran Malzemeler'den tam ekran
 * açılır.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantryScreen(
    onNavigateBack: () -> Unit,
    viewModel: PantryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val operationFailedMessage = stringResource(R.string.pantry_operation_failed_snackbar)
    val savedMessage = stringResource(R.string.pantry_saved_snackbar)
    val deletedTemplate = stringResource(R.string.pantry_deleted_snackbar)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                PantryEffect.OperationFailed -> snackbarHostState.showSnackbar(operationFailedMessage)
                PantryEffect.ItemSaved -> snackbarHostState.showSnackbar(savedMessage)
                is PantryEffect.ItemDeleted ->
                    snackbarHostState.showSnackbar(deletedTemplate.format(effect.itemName))
            }
        }
    }

    PantryContent(
        state = state,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState,
    )
}

/** Ekranın durumsuz gövdesi (issue #14): yükleme, boş ve dolu hâller. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PantryContent(
    state: PantryUiState,
    onAction: (PantryAction) -> Unit,
    onNavigateBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.title_pantry)) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_content_desc),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PantryInputSection(
                state = state,
                onAction = onAction,
            )

            when {
                state.isLoading -> Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.testTag("loading_indicator"))
                }

                state.isEmpty -> EmptyState(
                    emoji = stringResource(R.string.pantry_header_emoji),
                    message = stringResource(R.string.pantry_empty),
                    messageTestTag = "pantry_empty",
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.isSeedNoticeVisible) {
                        item(key = "pantry_seed_notice") {
                            PantrySeedNoticeCard(
                                onDismiss = { onAction(PantryAction.DismissSeedNotice) },
                                modifier = listItemMotion(),
                            )
                        }
                    }
                    items(state.items, key = { it.id }) { item ->
                        PantryItemCard(
                            item = item,
                            expiryStatus = state.expiryStatusOf(item),
                            onEdit = { onAction(PantryAction.StartEditing(item.id)) },
                            onDelete = { onAction(PantryAction.Delete(item.id)) },
                            modifier = listItemMotion(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PantryInputSection(
    state: PantryUiState,
    onAction: (PantryAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = state.nameDraft,
            onValueChange = { onAction(PantryAction.NameChanged(it)) },
            label = { Text(text = stringResource(R.string.pantry_name_label)) },
            singleLine = true,
            isError = state.inputError != null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pantry_name_field"),
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.quantityDraft,
                    onValueChange = { onAction(PantryAction.QuantityChanged(it)) },
                    label = { Text(text = stringResource(R.string.pantry_quantity_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pantry_quantity_field"),
                )
                OutlinedTextField(
                    value = state.unitDraft,
                    onValueChange = { onAction(PantryAction.UnitChanged(it)) },
                    label = { Text(text = stringResource(R.string.pantry_unit_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pantry_unit_field"),
                )
            }
            Text(
                text = stringResource(R.string.amount_unit_optional_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("pantry_amount_unit_optional_note"),
            )
        }

        state.inputError?.let { error ->
            Text(
                text = stringResource(error.toMessageRes()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("pantry_input_error"),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { onAction(PantryAction.Submit) },
                enabled = state.canSubmit,
                modifier = Modifier.testTag("pantry_submit_button"),
            ) {
                Text(
                    text = stringResource(
                        if (state.isEditing) R.string.pantry_update else R.string.pantry_add,
                    ),
                )
            }
            if (state.isEditing) {
                TextButton(
                    onClick = { onAction(PantryAction.CancelEditing) },
                    modifier = Modifier.testTag("pantry_cancel_button"),
                ) {
                    Text(text = stringResource(R.string.pantry_cancel_edit))
                }
            }
        }
    }
}

@Composable
private fun PantryItemCard(
    item: PantryItem,
    expiryStatus: PantryExpiryStatus,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Kalem düzenlendiğinde tazelik durumu değişebilir; renk sıçramaz, geçer.
    val containerColor by animateColorAsState(
        targetValue = when (expiryStatus) {
            // Süresi geçmiş kalem hata rengiyle değil, uyarı tonuyla gösterilir:
            // veri kaybı yok, kullanıcı yalnız bilgilendiriliyor.
            PantryExpiryStatus.EXPIRED -> MaterialTheme.colorScheme.errorContainer
            PantryExpiryStatus.SOON -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = motionTween(MotionTokens.DURATION_SHORT_MILLIS),
        label = "pantryExpiryContainer",
    )
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val quantityPart = item.quantity?.let { quantity ->
                    val unitPart = item.unit?.let { " " + stringResource(it.toLabelRes()) }.orEmpty()
                    " — ${formatQuantity(quantity)}$unitPart"
                }.orEmpty()
                Text(
                    text = "${item.name}$quantityPart",
                    style = MaterialTheme.typography.bodyLarge,
                )
                expiryStatus.toLabelRes()?.let { labelRes ->
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("pantry_expiry_${item.id}"),
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    // TalkBack kullanıcısı hangi kalemi düzenlediğini bilmeli.
                    contentDescription = stringResource(
                        R.string.pantry_edit_content_desc,
                        item.name,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("pantry_delete_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(
                        R.string.ingredient_delete_content_desc,
                        item.name,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Tanıtımda kilere başlangıç malzemeleri eklendiğinde listenin üstünde bir kez
 * gösterilen bilgi kartı (issue #199).
 *
 * Issue metninde "Bu 6 malzemeyi" geçse de sayı bilinçli olarak metne konmadı:
 * kullanıcı tanıtımda farklı sayıda malzeme seçebilir ya da kileri düzenledikçe
 * sayı değişip metinle çelişirdi.
 */
@Composable
private fun PantrySeedNoticeCard(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("pantry_seed_notice"),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.pantry_seed_notice),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pantry_seed_notice_dismiss"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.pantry_seed_notice_dismiss_desc),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

private fun PantryInputError.toMessageRes(): Int = when (this) {
    PantryInputError.NAME_BLANK -> R.string.pantry_error_name_blank
    PantryInputError.NAME_TOO_LONG -> R.string.pantry_error_name_too_long
    PantryInputError.QUANTITY_INVALID -> R.string.pantry_error_quantity_invalid
    PantryInputError.UNIT_UNKNOWN -> R.string.pantry_error_unit_unknown
    PantryInputError.DUPLICATE_NAME -> R.string.pantry_error_duplicate
}

private fun PantryExpiryStatus.toLabelRes(): Int? = when (this) {
    PantryExpiryStatus.NONE -> null
    PantryExpiryStatus.EXPIRED -> R.string.pantry_expiry_expired
    PantryExpiryStatus.SOON -> R.string.pantry_expiry_soon
    PantryExpiryStatus.OK -> null
}
