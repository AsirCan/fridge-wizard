package com.fridgewizard.app.presentation.aisles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.ShoppingAisle
import com.fridgewizard.app.presentation.common.ListSkeleton
import com.fridgewizard.app.presentation.common.displayName
import com.fridgewizard.app.presentation.common.listItemMotion
import com.fridgewizard.app.presentation.common.rememberSkeletonVisible

/**
 * Reyon yönetimi ekranı (issue #154): sıra, ad, ekleme, birleştirme, silme.
 */
@Composable
fun AisleSettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: AisleSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val failedMessage = stringResource(R.string.aisle_settings_operation_failed)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                AisleSettingsEffect.OperationFailed -> snackbarHostState.showSnackbar(failedMessage)
            }
        }
    }

    AisleSettingsContent(
        state = state,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState,
    )
}

/**
 * Ekranın durumsuz gövdesi (issue #14): üç ekran kapısı bunu Hilt kurmadan
 * doğrudan çizer.
 *
 * ## Sıralama neden sürükleme değil
 *
 * Issue #154 sürükleyerek sıralamayı istiyordu; burada **yukarı/aşağı taşı**
 * düğmeleri var. Gerekçe iki maddede:
 *
 * 1. Kabul ölçütleri ikisini birden istiyor: sıra değiştirilebilmeli **ve**
 *    TalkBack ile sıralama yapılabilmeli. Sürükleme tek başına ikincisini
 *    karşılamıyor; her sürükleme uygulaması yanına zaten bir "taşı" eylemi
 *    koymak zorunda. Düğmeler ikisini tek mekanizmayla karşılıyor.
 * 2. Sürükleme bu depoda **doğrulanamazdı**. Görsel, erişilebilirlik ve
 *    adaptif kapıların üçü de Robolectric üstünde koşuyor ve sürükleme
 *    jestini gerçek anlamda sürmüyor. Yeşil bir kapı, çalıştığını
 *    göstermeyecekti — bu deponun "koşulmamış test başarılı sayılmaz"
 *    kuralının aynısı.
 *
 * Sürükleme bir **ek** kolaylık olarak sonradan konabilir; koyulduğunda da
 * bu düğmelerin yerini almamalı.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AisleSettingsContent(
    state: AisleSettingsUiState,
    onAction: (AisleSettingsAction) -> Unit,
    onNavigateBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.aisle_settings_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("aisle_settings_back_button"),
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
            if (state.isLoading) {
                if (rememberSkeletonVisible(true)) {
                    ListSkeleton(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .testTag("loading_indicator"),
                    )
                }
                return@Column
            }

            Text(
                text = stringResource(R.string.aisle_settings_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )

            NewAisleRow(state = state, onAction = onAction)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.aisles, key = { it.id }) { aisle ->
                    AisleRow(
                        aisle = aisle,
                        isFirstMovable = aisle.id == state.aisles.firstOrNull { it.isMovable }?.id,
                        isLastMovable = aisle.id == state.aisles.lastOrNull { it.isMovable }?.id,
                        canMerge = state.aisles.size > 1,
                        onAction = onAction,
                        modifier = listItemMotion(),
                    )
                }
            }
        }
    }

    state.renamingAisleId?.let { id ->
        RenameDialog(state = state, aisle = state.aisleById(id), onAction = onAction)
    }
    state.pendingDeleteAisleId?.let { id ->
        DeleteDialog(aisle = state.aisleById(id), onAction = onAction)
    }
    state.mergingAisleId?.let { id ->
        MergeDialog(state = state, sourceId = id, onAction = onAction)
    }
}

@Composable
private fun NewAisleRow(
    state: AisleSettingsUiState,
    onAction: (AisleSettingsAction) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = state.newAisleDraft,
            onValueChange = { onAction(AisleSettingsAction.NewAisleDraftChanged(it)) },
            label = { Text(stringResource(R.string.aisle_settings_new_label)) },
            singleLine = true,
            modifier = Modifier
                .weight(1f)
                .testTag("new_aisle_field"),
        )
        FilledTonalButton(
            onClick = { onAction(AisleSettingsAction.AddAisle) },
            enabled = state.canAddNewAisle,
            modifier = Modifier.testTag("add_aisle_button"),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
            )
            Text(
                text = stringResource(R.string.aisle_settings_add_button),
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/**
 * Tek bir reyon satırı.
 *
 * Her etkileşimli düğmenin erişilebilir adı reyon adını **taşır**: ekranda
 * yedi satır var ve hepsinde "Yukarı taşı" yazsaydı TalkBack kullanıcısı hangi
 * reyonu taşıdığını duyamazdı (erişilebilirlik kapısının `DUPLICATE_NAME`
 * kuralı).
 */
@Composable
private fun AisleRow(
    aisle: ShoppingAisle,
    isFirstMovable: Boolean,
    isLastMovable: Boolean,
    canMerge: Boolean,
    onAction: (AisleSettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = aisle.displayName()

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("aisle_row_${aisle.id}"),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = name, style = MaterialTheme.typography.bodyLarge)
                if (aisle.isCatchAll) {
                    Text(
                        text = stringResource(R.string.aisle_settings_catch_all_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // "Diğer" sabit sonda: taşıma düğmeleri hiç çizilmez. Pasif düğme
            // göstermek, kullanıcıya çalışmayan bir seçenek sunmak olurdu.
            if (aisle.isMovable) {
                IconButton(
                    onClick = { onAction(AisleSettingsAction.MoveUp(aisle.id)) },
                    enabled = !isFirstMovable,
                    modifier = Modifier.testTag("aisle_move_up_${aisle.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.aisle_settings_move_up, name),
                    )
                }
                IconButton(
                    onClick = { onAction(AisleSettingsAction.MoveDown(aisle.id)) },
                    enabled = !isLastMovable,
                    modifier = Modifier.testTag("aisle_move_down_${aisle.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.aisle_settings_move_down, name),
                    )
                }
            }

            AisleOverflowMenu(
                aisle = aisle,
                name = name,
                canMerge = canMerge,
                onAction = onAction,
            )
        }
    }
}

@Composable
private fun AisleOverflowMenu(
    aisle: ShoppingAisle,
    name: String,
    canMerge: Boolean,
    onAction: (AisleSettingsAction) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("aisle_menu_${aisle.id}"),
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.aisle_settings_actions_for, name),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.aisle_settings_rename)) },
                onClick = {
                    expanded = false
                    onAction(AisleSettingsAction.StartRename(aisle.id))
                },
                modifier = Modifier.testTag("aisle_rename_${aisle.id}"),
            )
            // Birleştirme ve silme yalnız kullanıcının eklediği reyonlarda:
            // yerleşik bir reyon kaybolursa sınıflandırıcının o anahtara
            // eşlediği her kalemin gideceği yer kalmaz.
            if (aisle.isDeletable) {
                if (canMerge) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.aisle_settings_merge)) },
                        onClick = {
                            expanded = false
                            onAction(AisleSettingsAction.StartMerge(aisle.id))
                        },
                        modifier = Modifier.testTag("aisle_merge_${aisle.id}"),
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.aisle_settings_delete)) },
                    onClick = {
                        expanded = false
                        onAction(AisleSettingsAction.RequestDelete(aisle.id))
                    },
                    modifier = Modifier.testTag("aisle_delete_${aisle.id}"),
                )
            }
        }
    }
}

@Composable
private fun RenameDialog(
    state: AisleSettingsUiState,
    aisle: ShoppingAisle?,
    onAction: (AisleSettingsAction) -> Unit,
) {
    if (aisle == null) return

    AlertDialog(
        onDismissRequest = { onAction(AisleSettingsAction.CancelRename) },
        title = { Text(stringResource(R.string.aisle_settings_rename_title)) },
        text = {
            OutlinedTextField(
                value = state.renameDraft,
                onValueChange = { onAction(AisleSettingsAction.RenameDraftChanged(it)) },
                label = { Text(stringResource(R.string.aisle_settings_rename_label)) },
                singleLine = true,
                modifier = Modifier.testTag("rename_aisle_field"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onAction(AisleSettingsAction.ConfirmRename) },
                enabled = state.canSaveRename,
                modifier = Modifier.testTag("rename_confirm_button"),
            ) {
                Text(stringResource(R.string.aisle_settings_rename_confirm))
            }
        },
        dismissButton = {
            Row {
                // Yerleşik reyonda "varsayılana dön" ayrı bir eylem: kullanıcı
                // verdiği adı silip alanı boş bırakarak buna ulaşamaz, çünkü
                // boş ad kaydedilmiyor.
                if (aisle.canResetName) {
                    TextButton(
                        onClick = { onAction(AisleSettingsAction.ResetNameToDefault) },
                        modifier = Modifier.testTag("rename_reset_button"),
                    ) {
                        Text(stringResource(R.string.aisle_settings_rename_reset))
                    }
                }
                TextButton(
                    onClick = { onAction(AisleSettingsAction.CancelRename) },
                    modifier = Modifier.testTag("rename_cancel_button"),
                ) {
                    Text(stringResource(R.string.aisle_settings_cancel))
                }
            }
        },
    )
}

@Composable
private fun DeleteDialog(
    aisle: ShoppingAisle?,
    onAction: (AisleSettingsAction) -> Unit,
) {
    if (aisle == null) return

    AlertDialog(
        onDismissRequest = { onAction(AisleSettingsAction.CancelDelete) },
        title = { Text(stringResource(R.string.aisle_settings_delete_title)) },
        // Kalemlerin ne olacağı açıkça yazılır: silme, kalem silmek değil.
        text = { Text(stringResource(R.string.aisle_settings_delete_message, aisle.displayName())) },
        confirmButton = {
            TextButton(
                onClick = { onAction(AisleSettingsAction.ConfirmDelete) },
                modifier = Modifier.testTag("delete_confirm_button"),
            ) {
                Text(stringResource(R.string.aisle_settings_delete))
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onAction(AisleSettingsAction.CancelDelete) },
                modifier = Modifier.testTag("delete_cancel_button"),
            ) {
                Text(stringResource(R.string.aisle_settings_cancel))
            }
        },
    )
}

@Composable
private fun MergeDialog(
    state: AisleSettingsUiState,
    sourceId: String,
    onAction: (AisleSettingsAction) -> Unit,
) {
    val source = state.aisleById(sourceId) ?: return

    AlertDialog(
        onDismissRequest = { onAction(AisleSettingsAction.CancelMerge) },
        title = { Text(stringResource(R.string.aisle_settings_merge_title, source.displayName())) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.aisle_settings_merge_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.mergeTargetsFor(sourceId).forEach { target ->
                    TextButton(
                        onClick = { onAction(AisleSettingsAction.ConfirmMerge(target.id)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("merge_target_${target.id}"),
                    ) {
                        Text(
                            text = target.displayName(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = { onAction(AisleSettingsAction.CancelMerge) },
                modifier = Modifier.testTag("merge_cancel_button"),
            ) {
                Text(stringResource(R.string.aisle_settings_cancel))
            }
        },
    )
}
