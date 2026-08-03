package com.fridgewizard.app.presentation.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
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
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.common.RecipeContent
import com.fridgewizard.app.presentation.common.RecipeShareBottomSheet
import com.fridgewizard.app.presentation.common.RecipeShareHelper
import com.fridgewizard.app.presentation.common.RecipeSkeleton
import com.fridgewizard.app.presentation.common.rememberRecipeShareText
import com.fridgewizard.app.presentation.common.rememberSkeletonVisible
import com.fridgewizard.app.presentation.common.shareRecipeText
import com.fridgewizard.app.presentation.common.toMessageRes

/** Tarif önerisi ekranı: loading / content / error durumları ve kaydetme. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipesScreen(
    onNavigateBack: () -> Unit,
    viewModel: RecipesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.recipe_saved_snackbar)
    val saveFailedMessage = stringResource(R.string.recipe_save_failed_snackbar)
    val addedToListMessage = stringResource(R.string.shopping_added_snackbar)
    val addToListFailedMessage = stringResource(R.string.shopping_add_failed_snackbar)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                RecipesEffect.RecipeSaved -> snackbarHostState.showSnackbar(savedMessage)
                RecipesEffect.SaveFailed -> snackbarHostState.showSnackbar(saveFailedMessage)
                RecipesEffect.AddedToShoppingList -> snackbarHostState.showSnackbar(addedToListMessage)
                RecipesEffect.AddToShoppingListFailed -> snackbarHostState.showSnackbar(addToListFailedMessage)
            }
        }
    }

    val context = LocalContext.current
    val shareText = state.recipe?.let { rememberRecipeShareText(it) }
    val showSkeleton = rememberSkeletonVisible(state.isLoading)
    var showShareSheet by remember { mutableStateOf(false) }

    if (showShareSheet && state.recipe != null && shareText != null) {
        RecipeShareBottomSheet(
            onShareAsImage = {
                state.recipe?.let { RecipeShareHelper.shareRecipeImage(context, it) }
            },
            onShareAsText = {
                state.recipe?.let { shareRecipeText(context, it.title, shareText) }
            },
            onDismiss = { showShareSheet = false },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.title_recipes)) },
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
                    val recipe = state.recipe
                    if (recipe != null && shareText != null) {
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
            // İskelet, gelecek tarifin biçimini önceden çizer (issue #36):
            // spinner→içerik yerine biçim→içerik sürekliliği kurulur. Kısa
            // yüklemelerde hiç görünmez (bkz. SkeletonTiming).
            if (showSkeleton) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                        .testTag("loading_indicator"),
                ) {
                    Text(text = stringResource(R.string.cooking_emoji), fontSize = 44.sp)
                    Text(
                        text = stringResource(R.string.recipe_loading),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    RecipeSkeleton(modifier = Modifier.padding(top = 8.dp))
                }
            }

            state.error?.let { error ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(error.toMessageRes()),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .padding(16.dp)
                            .testTag("error_text"),
                    )
                }
                Button(
                    onClick = { viewModel.onAction(RecipesAction.Retry) },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.testTag("retry_button"),
                ) {
                    Text(text = stringResource(R.string.recipe_retry_button))
                }
            }

            state.recipe?.let { recipe ->
                RecipeContent(recipe = recipe)
                Button(
                    onClick = { viewModel.onAction(RecipesAction.SaveRecipe) },
                    enabled = !state.isSaving && !state.isSaved,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_button"),
                ) {
                    Text(
                        text = stringResource(
                            if (state.isSaved) R.string.recipe_saved_label else R.string.recipe_save_button,
                        ),
                    )
                }
                if (recipe.missingIngredients.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { viewModel.onAction(RecipesAction.AddMissingToShoppingList) },
                        enabled = !state.isAddingToShoppingList && !state.isAddedToShoppingList,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("add_to_shopping_button"),
                    ) {
                        Text(
                            text = stringResource(
                                if (state.isAddedToShoppingList) {
                                    R.string.shopping_added_label
                                } else {
                                    R.string.shopping_add_missing_button
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}
