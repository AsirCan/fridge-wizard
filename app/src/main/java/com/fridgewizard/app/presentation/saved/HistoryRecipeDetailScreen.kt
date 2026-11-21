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
import com.fridgewizard.app.presentation.common.RecipeContent
import com.fridgewizard.app.presentation.common.RecipeShareBottomSheet
import com.fridgewizard.app.presentation.common.RecipeShareHelper
import com.fridgewizard.app.presentation.common.SaveRecipeSheet
import com.fridgewizard.app.presentation.common.rememberRecipeShareText
import com.fridgewizard.app.presentation.common.shareRecipeText

/**
 * Geçmişten açılan tarif detayı (Faz 6b F2): içerik salt okunur gösterilir,
 * kullanıcı isterse tarifi kalıcı kayıtlara devreder.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryRecipeDetailScreen(
    recipeId: String,
    onNavigateBack: () -> Unit,
    onStartCooking: (recipeId: String, servings: Int) -> Unit,
    viewModel: HistoryRecipeDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.recipe_saved_snackbar)
    val saveFailedMessage = stringResource(R.string.recipe_save_failed_snackbar)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                HistoryRecipeDetailEffect.RecipeSaved -> snackbarHostState.showSnackbar(savedMessage)
                HistoryRecipeDetailEffect.SaveFailed -> snackbarHostState.showSnackbar(saveFailedMessage)
            }
        }
    }

    val context = LocalContext.current
    val entry = state.history.firstOrNull { it.recipe.id == recipeId }
    val shareText = entry?.let { rememberRecipeShareText(it.recipe) }
    var showShareSheet by remember { mutableStateOf(false) }

    if (showShareSheet && entry != null && shareText != null) {
        RecipeShareBottomSheet(
            onShareAsImage = {
                RecipeShareHelper.shareRecipeImage(context, entry.recipe)
            },
            onShareAsText = {
                shareRecipeText(context, entry.recipe.title, shareText)
            },
            onDismiss = { showShareSheet = false },
        )
    }

    if (state.showSaveSheet && entry != null && !state.isSaved) {
        SaveRecipeSheet(
            onSave = { personalization ->
                viewModel.onAction(HistoryRecipeDetailAction.SaveRecipe(recipeId, personalization))
            },
            onDismiss = { viewModel.onAction(HistoryRecipeDetailAction.DismissSaveSheet) },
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
                                viewModel.onAction(HistoryRecipeDetailAction.OpenSaveSheet)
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
                    }
                }
            }
        }
    }
}
