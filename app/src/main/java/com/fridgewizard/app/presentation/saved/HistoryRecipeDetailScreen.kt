package com.fridgewizard.app.presentation.saved

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.presentation.common.RecipeContent
import com.fridgewizard.app.presentation.common.RecipeShareBottomSheet
import com.fridgewizard.app.presentation.common.RecipeShareHelper
import com.fridgewizard.app.presentation.common.SaveRecipeSheet
import com.fridgewizard.app.presentation.common.rememberRecipeShareText
import com.fridgewizard.app.presentation.common.shareRecipeText
import com.fridgewizard.app.presentation.report.HideReportedRecipeConfirmDialog
import com.fridgewizard.app.presentation.report.RecipeReportAction
import com.fridgewizard.app.presentation.report.RecipeReportUiState
import com.fridgewizard.app.presentation.report.RecipeReportViewModel
import com.fridgewizard.app.presentation.report.ReportRecipeButton
import com.fridgewizard.app.presentation.report.ReportRecipeSheet

/**
 * Geçmişten açılan tarif detayı (Faz 6b F2): içerik salt okunur gösterilir,
 * kullanıcı isterse tarifi kalıcı kayıtlara devreder veya AI içeriğini bildirir.
 */
@Composable
fun HistoryRecipeDetailScreen(
    recipeId: String,
    onNavigateBack: () -> Unit,
    onStartCooking: (recipeId: String, servings: Int) -> Unit,
    viewModel: HistoryRecipeDetailViewModel = hiltViewModel(),
    reportViewModel: RecipeReportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reportState by reportViewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.recipe_saved_snackbar)
    val saveFailedMessage = stringResource(R.string.recipe_save_failed_snackbar)
    val deleteFailedMessage = stringResource(R.string.history_delete_failed_snackbar)
    val context = LocalContext.current

    LaunchedEffect(recipeId) {
        reportViewModel.onAction(RecipeReportAction.BindRecipe(recipeId))
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                HistoryRecipeDetailEffect.RecipeSaved -> snackbarHostState.showSnackbar(savedMessage)
                HistoryRecipeDetailEffect.SaveFailed -> snackbarHostState.showSnackbar(saveFailedMessage)
                HistoryRecipeDetailEffect.RecipeDeleted -> onNavigateBack()
                HistoryRecipeDetailEffect.DeleteFailed -> snackbarHostState.showSnackbar(deleteFailedMessage)
            }
        }
    }

    HistoryRecipeDetailContent(
        recipeId = recipeId,
        state = state,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onStartCooking = onStartCooking,
        reportState = reportState,
        onReportAction = reportViewModel::onAction,
        onShareImage = { recipe -> RecipeShareHelper.shareRecipeImage(context, recipe) },
        onShareText = { subject, text -> shareRecipeText(context, subject, text) },
        snackbarHostState = snackbarHostState,
    )
}

/** Geçmiş tarif detayının durumsuz gövdesi (Compose UI testleri için ayrı). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryRecipeDetailContent(
    recipeId: String,
    state: HistoryRecipeDetailUiState,
    onAction: (HistoryRecipeDetailAction) -> Unit,
    onNavigateBack: () -> Unit,
    onStartCooking: (recipeId: String, servings: Int) -> Unit,
    reportState: RecipeReportUiState = RecipeReportUiState(),
    onReportAction: (RecipeReportAction) -> Unit = {},
    onShareImage: (Recipe) -> Unit = {},
    onShareText: (subject: String, text: String) -> Unit = { _, _ -> },
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val entry = state.history.firstOrNull { it.recipe.id == recipeId }
    val shareText = entry?.let { rememberRecipeShareText(it.recipe) }
    var showShareSheet by remember { mutableStateOf(false) }

    if (showShareSheet && entry != null && shareText != null) {
        RecipeShareBottomSheet(
            onShareAsImage = { onShareImage(entry.recipe) },
            onShareAsText = { onShareText(entry.recipe.title, shareText) },
            onDismiss = { showShareSheet = false },
        )
    }

    if (state.showSaveSheet && entry != null && !state.isSaved) {
        SaveRecipeSheet(
            onSave = { personalization ->
                onAction(HistoryRecipeDetailAction.SaveRecipe(recipeId, personalization))
            },
            onDismiss = { onAction(HistoryRecipeDetailAction.DismissSaveSheet) },
        )
    }

    if (reportState.isSheetOpen && entry != null && reportState.matchesRecipe(recipeId)) {
        ReportRecipeSheet(
            state = reportState,
            onSelectReason = { onReportAction(RecipeReportAction.SelectReason(it)) },
            onCommentChange = { onReportAction(RecipeReportAction.CommentChanged(it)) },
            onSubmit = { onReportAction(RecipeReportAction.Submit(entry.recipe)) },
            onDismiss = { onReportAction(RecipeReportAction.Dismiss) },
            onHideRecipe = { onReportAction(RecipeReportAction.RequestHideConfirmation) },
        )
    }

    if (reportState.showHideConfirmDialog && entry != null && reportState.matchesRecipe(recipeId)) {
        HideReportedRecipeConfirmDialog(
            titleRes = R.string.report_hide_history_dialog_title,
            messageRes = R.string.report_hide_history_dialog_message,
            onConfirm = {
                onReportAction(RecipeReportAction.Dismiss)
                onAction(HistoryRecipeDetailAction.DeleteRecipe(recipeId))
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
                    if (entry != null && shareText != null) {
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
                else -> {
                    if (entry == null) {
                        Text(
                            text = stringResource(R.string.saved_recipe_not_found),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.testTag("recipe_not_found"),
                        )
                    } else {
                        RecipeContent(
                            recipe = entry.recipe,
                            userAllergens = state.userAllergens,
                            onStartCooking = { onStartCooking(entry.recipe.id, entry.recipe.servings) },
                        )
                        Button(
                            onClick = {
                                onAction(HistoryRecipeDetailAction.OpenSaveSheet)
                            },
                            enabled = !state.isSaving && !state.isSaved,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("history_save_button"),
                        ) {
                            Text(
                                text = stringResource(
                                    if (state.isSaved) R.string.recipe_saved_label else R.string.recipe_save_button,
                                ),
                            )
                        }
                        ReportRecipeButton(
                            onClick = { onReportAction(RecipeReportAction.Open) },
                        )
                    }
                }
            }
        }
    }
}
