package com.fridgewizard.app.presentation.saved

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeScaler
import com.fridgewizard.app.presentation.common.RecipeContent
import com.fridgewizard.app.presentation.common.RecipeShareBottomSheet
import com.fridgewizard.app.presentation.common.RecipeShareHelper
import com.fridgewizard.app.presentation.common.rememberRecipeShareText
import com.fridgewizard.app.presentation.common.shareRecipeText
import com.fridgewizard.app.presentation.common.shareableNote
import com.fridgewizard.app.presentation.report.HideReportedRecipeConfirmDialog
import com.fridgewizard.app.presentation.report.RecipeReportAction
import com.fridgewizard.app.presentation.report.RecipeReportUiState
import com.fridgewizard.app.presentation.report.RecipeReportViewModel
import com.fridgewizard.app.presentation.report.ReportRecipeButton
import com.fridgewizard.app.presentation.report.ReportRecipeSheet
import com.fridgewizard.shared.contract.RecipeRequestLimits

/**
 * Kayıtlı tarif detayı. Kayıt kaynağı Room olduğu için tarif,
 * gözlemlenen listeden kimlikle seçilir; bulunamazsa kullanıcıya
 * yerelleştirilmiş bir açıklama gösterilir. Porsiyon adımlayıcısı
 * miktarları yalnız görünümde oransal ölçekler (Faz 6b F4); kayıt
 * değişmez ve paylaşım o an görünen ölçekli içerikle yapılır (F5).
 */
@Composable
fun SavedRecipeDetailScreen(
    recipeId: String,
    onNavigateBack: () -> Unit,
    onStartCooking: (recipeId: String, servings: Int) -> Unit,
    viewModel: SavedRecipeDetailViewModel = hiltViewModel(),
    reportViewModel: RecipeReportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reportState by reportViewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val deleteFailedMessage = stringResource(R.string.saved_delete_failed_snackbar)
    val context = LocalContext.current

    LaunchedEffect(recipeId) {
        reportViewModel.onAction(RecipeReportAction.BindRecipe(recipeId))
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                SavedRecipeDetailEffect.RecipeDeleted -> onNavigateBack()
                SavedRecipeDetailEffect.DeleteFailed -> snackbarHostState.showSnackbar(deleteFailedMessage)
            }
        }
    }

    SavedRecipeDetailContent(
        recipeId = recipeId,
        state = state,
        onNavigateBack = onNavigateBack,
        onStartCooking = onStartCooking,
        onAction = viewModel::onAction,
        reportState = reportState,
        onReportAction = reportViewModel::onAction,
        onShareImage = { recipe -> RecipeShareHelper.shareRecipeImage(context, recipe) },
        onShareText = { subject, text -> shareRecipeText(context, subject, text) },
        snackbarHostState = snackbarHostState,
    )
}

/**
 * Kayıtlı tarif detayının durumsuz gövdesi (issue #202).
 *
 * Paylaşım akışında kişisel not varsayılan olarak gizlidir: not boş değilse
 * metin paylaşımı öncesi "Notumu da paylaş" onay penceresi açılır.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavedRecipeDetailContent(
    recipeId: String,
    state: SavedRecipeDetailUiState,
    onNavigateBack: () -> Unit,
    onStartCooking: (recipeId: String, servings: Int) -> Unit,
    onAction: (SavedRecipeDetailAction) -> Unit = {},
    reportState: RecipeReportUiState = RecipeReportUiState(),
    onReportAction: (RecipeReportAction) -> Unit = {},
    onShareImage: (Recipe) -> Unit = {},
    onShareText: (subject: String, text: String) -> Unit = { _, _ -> },
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    // Tarif kimliğiyle tek satır okunur; liste pencerelendiği için (issue #34)
    // eskisi gibi tam listeden seçilemez.
    val saved = state.recipe
    val recipe = saved?.recipe
    val displayTitle = saved?.displayTitle.orEmpty()
    // -1 = "orijinal porsiyon"; süreç yeniden doğduğunda seçim korunur.
    var targetServings by rememberSaveable(recipeId) { mutableIntStateOf(-1) }
    val displayRecipe = recipe?.let { original ->
        val target = if (targetServings <= 0) original.servings else targetServings
        remember(original, target) { RecipeScaler.scale(original, target) }
    }
    val shareTextWithoutNote = displayRecipe?.let {
        rememberRecipeShareText(
            recipe = it,
            title = displayTitle,
            userNote = shareableNote(saved?.userNote, includeNote = false),
        )
    }
    val shareTextWithNote = displayRecipe?.let {
        rememberRecipeShareText(
            recipe = it,
            title = displayTitle,
            userNote = shareableNote(saved?.userNote, includeNote = true),
        )
    }
    var showShareSheet by remember { mutableStateOf(false) }
    var showShareNoteDialog by remember { mutableStateOf(false) }
    // Gizlilik varsayılanı: kullanıcı açıkça seçmedikçe kişisel not paylaşılmaz.
    var includeNoteInShare by remember { mutableStateOf(false) }

    if (showShareSheet && saved != null && displayRecipe != null && shareTextWithoutNote != null) {
        RecipeShareBottomSheet(
            onShareAsImage = {
                val recipeForShare = if (displayRecipe.title == saved.displayTitle) {
                    displayRecipe
                } else {
                    displayRecipe.copy(title = saved.displayTitle)
                }
                onShareImage(recipeForShare)
            },
            onShareAsText = {
                if (saved.userNote.isNullOrBlank()) {
                    onShareText(saved.displayTitle, shareTextWithoutNote)
                } else {
                    includeNoteInShare = false
                    showShareNoteDialog = true
                }
            },
            onDismiss = { showShareSheet = false },
        )
    }

    if (showShareNoteDialog && saved != null && shareTextWithoutNote != null && shareTextWithNote != null) {
        ShareWithNoteDialog(
            includeNote = includeNoteInShare,
            onIncludeNoteChange = { includeNoteInShare = it },
            onConfirm = {
                val textToShare = if (includeNoteInShare) shareTextWithNote else shareTextWithoutNote
                showShareNoteDialog = false
                includeNoteInShare = false
                onShareText(saved.displayTitle, textToShare)
            },
            onDismiss = {
                showShareNoteDialog = false
                includeNoteInShare = false
            },
        )
    }

    // ADR-0025 Karar 4: yalnızca AI ile üretilmiş (içe aktarılmamış) kayıtlı tarifler bildirilebilir.
    val canReport = saved != null && saved.sourceUrl == null

    if (reportState.isSheetOpen && canReport && recipe != null && reportState.matchesRecipe(recipeId)) {
        ReportRecipeSheet(
            state = reportState,
            onSelectReason = { onReportAction(RecipeReportAction.SelectReason(it)) },
            onCommentChange = { onReportAction(RecipeReportAction.CommentChanged(it)) },
            // Kişisel başlık/not veya ölçeklenmiş kopya değil, özgün AI çıktısı gönderilir.
            onSubmit = { onReportAction(RecipeReportAction.Submit(recipe)) },
            onDismiss = { onReportAction(RecipeReportAction.Dismiss) },
            onHideRecipe = { onReportAction(RecipeReportAction.RequestHideConfirmation) },
        )
    }

    if (reportState.showHideConfirmDialog && canReport && reportState.matchesRecipe(recipeId)) {
        HideReportedRecipeConfirmDialog(
            titleRes = R.string.report_hide_saved_dialog_title,
            messageRes = R.string.report_hide_saved_dialog_message,
            onConfirm = {
                onReportAction(RecipeReportAction.Dismiss)
                onAction(SavedRecipeDetailAction.DeleteRecipe)
            },
            onDismiss = { onReportAction(RecipeReportAction.DismissHideConfirmation) },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.title_recipe_detail)) },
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
                actions = {
                    if (displayRecipe != null && shareTextWithoutNote != null) {
                        IconButton(
                            onClick = { showShareSheet = true },
                            modifier = Modifier.testTag("share_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = stringResource(R.string.recipe_share_content_desc),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                state.isLoading -> CircularProgressIndicator(modifier = Modifier.testTag("loading_indicator"))
                saved == null || recipe == null || displayRecipe == null -> Text(
                    text = stringResource(R.string.saved_recipe_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.testTag("recipe_not_found"),
                )
                else -> {
                    ServingsScalerCard(
                        servings = displayRecipe.servings,
                        onDecrease = {
                            targetServings = (displayRecipe.servings - 1).coerceIn(RecipeRequestLimits.SERVINGS_RANGE)
                        },
                        onIncrease = {
                            targetServings = (displayRecipe.servings + 1).coerceIn(RecipeRequestLimits.SERVINGS_RANGE)
                        },
                    )
                    if (displayRecipe.servings != recipe.servings) {
                        Text(
                            text = stringResource(R.string.saved_scale_original_note, recipe.servings),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scale_original_note"),
                        )
                    }
                    val personalNote = saved.userNote?.takeIf { it.isNotBlank() }
                    RecipeContent(
                        recipe = displayRecipe,
                        title = saved.displayTitle,
                        personalNote = personalNote,
                        headerBadge = if (saved.isPersonalized || saved.cookCount > 0) {
                            {
                                SavedRecipeBadge(
                                    isPersonalized = saved.isPersonalized,
                                    cookCount = saved.cookCount,
                                    modifier = Modifier.testTag("saved_recipe_badge"),
                                )
                            }
                        } else {
                            null
                        },
                        personalNoteSection = if (personalNote != null) {
                            { SavedRecipeNoteCard(note = personalNote) }
                        } else {
                            null
                        },
                        userAllergens = state.userAllergens,
                        onStartCooking = { onStartCooking(displayRecipe.id, displayRecipe.servings) },
                    )
                    if (canReport) {
                        ReportRecipeButton(
                            onClick = { onReportAction(RecipeReportAction.Open) },
                        )
                    }
                }
            }
        }
    }
}

/** Kayıtlı tarif detayında kullanıcının kendi notunu gösteren görünür kart (issue #202). */
@Composable
private fun SavedRecipeNoteCard(note: String) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_user_note_section"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.saved_user_note_header),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("saved_user_note_text"),
            )
        }
    }
}

/**
 * Kişisel notu olan bir tarifi metin olarak paylaşmadan önce gizlilik onayı
 * ister (issue #202). Onay kutusu her açılışta kapalı başlar.
 */
@Composable
private fun ShareWithNoteDialog(
    includeNote: Boolean,
    onIncludeNoteChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.share_note_dialog_title)) },
        text = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = includeNote,
                        onValueChange = onIncludeNoteChange,
                        role = Role.Checkbox,
                    )
                    .testTag("share_include_note_row"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = includeNote,
                    onCheckedChange = null,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("share_include_note_checkbox"),
                )
                Text(
                    text = stringResource(R.string.share_include_note),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("share_note_confirm"),
            ) {
                Text(text = stringResource(R.string.share_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("share_note_cancel"),
            ) {
                Text(text = stringResource(R.string.share_dialog_cancel))
            }
        },
        modifier = Modifier.testTag("share_note_dialog"),
    )
}

/** Malzemeler ekranındaki porsiyon kartıyla aynı görsel dil (−/+ adımlayıcı). */
@Composable
private fun ServingsScalerCard(
    servings: Int,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    val decreaseServingsDesc = stringResource(R.string.servings_decrease_content_desc)
    val increaseServingsDesc = stringResource(R.string.servings_increase_content_desc)
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.servings_label, servings),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .weight(1f)
                    .testTag("detail_servings_label"),
            )
            OutlinedButton(
                onClick = onDecrease,
                enabled = servings > RecipeRequestLimits.SERVINGS_RANGE.first,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("detail_servings_decrease")
                    .semantics { contentDescription = decreaseServingsDesc },
            ) {
                Text(text = stringResource(R.string.symbol_minus), style = MaterialTheme.typography.titleMedium)
            }
            Button(
                onClick = onIncrease,
                enabled = servings < RecipeRequestLimits.SERVINGS_RANGE.last,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(48.dp)
                    .testTag("detail_servings_increase")
                    .semantics { contentDescription = increaseServingsDesc },
            ) {
                Text(text = stringResource(R.string.symbol_plus), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
