package com.fridgewizard.app.presentation.recipes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.presentation.common.AnimatedButtonLabel
import com.fridgewizard.app.presentation.common.RecipeContent
import com.fridgewizard.app.presentation.common.RecipeShareBottomSheet
import com.fridgewizard.app.presentation.common.RecipeShareHelper
import com.fridgewizard.app.presentation.common.RecipeSkeleton
import com.fridgewizard.app.presentation.common.rememberRecipeShareText
import com.fridgewizard.app.presentation.common.rememberSkeletonVisible
import com.fridgewizard.app.presentation.common.shareRecipeText
import com.fridgewizard.app.presentation.common.toMessageRes
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween

/** Tarif önerisi ekranı: loading / content / error durumları ve kaydetme. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipesScreen(
    onNavigateBack: () -> Unit,
    onStartCooking: (recipeId: String, servings: Int) -> Unit,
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

    RecipesContent(
        state = state,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onStartCooking = onStartCooking,
        snackbarHostState = snackbarHostState,
    )
}

/**
 * Ekranın durumsuz gövdesi (issue #14).
 *
 * Tarif ekranının üç hâli (iskelet / hata / tarif) görsel regresyonun asıl
 * hedefi; ViewModel'den ayrıldığı için her biri doğrudan çizilebiliyor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecipesContent(
    state: RecipesUiState,
    onAction: (RecipesAction) -> Unit,
    onNavigateBack: () -> Unit,
    onStartCooking: (recipeId: String, servings: Int) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val context = LocalContext.current
    val shareText = state.recipe?.let { rememberRecipeShareText(it) }
    val showSkeleton = rememberSkeletonVisible(state.isLoading)
    var showShareSheet by remember { mutableStateOf(false) }

    val error = state.error
    val recipe = state.recipe
    val stage = when {
        showSkeleton -> RecipeStage.Loading
        error != null -> RecipeStage.Failed(error)
        recipe != null -> RecipeStage.Ready(recipe)
        // İskelet eşiği dolmadan biten kısa yükleme: hiçbir şey çizilmez.
        else -> RecipeStage.Idle
    }
    // `transitionSpec` composable değil; token'lar burada çözülür.
    val stageFadeIn = motionTween<Float>(MotionTokens.DURATION_MEDIUM_MILLIS)
    val stageFadeOut = motionTween<Float>(MotionTokens.DURATION_SHORT_MILLIS)
    val stageSizeSpec = motionTween<IntSize>(MotionTokens.DURATION_MEDIUM_MILLIS)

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
        ) {
            // Ekranın üç hali tek bir geçişle birbirine dönüşür (issue #25):
            // iskelet → tarif geçişi artık "bir şey kaybolup başka bir şey
            // belirdi" değil, aynı yüzeyin dolması gibi okunur. Yükseklik de
            // sürüldüğü için kaydırma konumu sıçramaz.
            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    (fadeIn(animationSpec = stageFadeIn) togetherWith fadeOut(animationSpec = stageFadeOut))
                        .using(SizeTransform(clip = false) { _, _ -> stageSizeSpec })
                },
                // Aynı aşamada içerik tazelenirse (ör. kaydedildi bayrağı)
                // geçiş yeniden başlamasın.
                contentKey = { it::class },
                modifier = Modifier.fillMaxWidth(),
                label = "recipeStage",
            ) { currentStage ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (currentStage) {
                        RecipeStage.Idle -> Unit
                        RecipeStage.Loading -> LoadingStage()
                        is RecipeStage.Failed -> FailedStage(
                            error = currentStage.error,
                            onRetry = { onAction(RecipesAction.Retry) },
                            onEditIngredients = onNavigateBack,
                        )
                        is RecipeStage.Ready -> ReadyStage(
                            recipe = currentStage.recipe,
                            state = state,
                            onSave = { onAction(RecipesAction.SaveRecipe) },
                            onAddMissing = { onAction(RecipesAction.AddMissingToShoppingList) },
                            onStartCooking = onStartCooking,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Ekranın gösterilebilir halleri. Değer taşıyan bir tip seçildi ki geçiş
 * sırasında **giden** hal de kendi verisiyle çizilsin: yalnız bayrağa
 * bakılsaydı, hata sönerken metni çoktan kaybolmuş olurdu.
 */
private sealed interface RecipeStage {
    data object Idle : RecipeStage
    data object Loading : RecipeStage
    data class Failed(val error: AppError) : RecipeStage
    data class Ready(val recipe: Recipe) : RecipeStage
}

/**
 * İskelet, gelecek tarifin biçimini önceden çizer (issue #36):
 * spinner→içerik yerine biçim→içerik sürekliliği kurulur. Kısa yüklemelerde
 * hiç görünmez (bkz. SkeletonTiming).
 */
@Composable
private fun LoadingStage() {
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

@Composable
private fun FailedStage(
    error: AppError,
    onRetry: () -> Unit,
    onEditIngredients: () -> Unit,
) {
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
    // Doğrulama veya içerik engeli aynı malzemelerle yeniden denemede değişmez;
    // kullanıcıya malzemeleri düzenlemek üzere geri dönme düğmesi sunulur.
    if (error is AppError.Validation || error is AppError.ContentBlocked) {
        Button(
            onClick = onEditIngredients,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.testTag("edit_ingredients_button"),
        ) {
            Text(text = stringResource(R.string.recipe_edit_ingredients_button))
        }
    } else {
        Button(
            onClick = onRetry,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.testTag("retry_button"),
        ) {
            Text(text = stringResource(R.string.recipe_retry_button))
        }
    }
}

@Composable
private fun ReadyStage(
    recipe: Recipe,
    state: RecipesUiState,
    onSave: () -> Unit,
    onAddMissing: () -> Unit,
    onStartCooking: (recipeId: String, servings: Int) -> Unit,
) {
    RecipeContent(
        recipe = recipe,
        onStartCooking = { onStartCooking(recipe.id, recipe.servings) },
    )
    Button(
        onClick = onSave,
        enabled = !state.isSaving && !state.isSaved,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("save_button"),
    ) {
        AnimatedButtonLabel(
            targetState = state.isSaved,
            label = "saveButtonLabel",
        ) { isSaved ->
            Text(
                text = stringResource(
                    if (isSaved) R.string.recipe_saved_label else R.string.recipe_save_button,
                ),
            )
        }
    }
    if (recipe.missingIngredients.isNotEmpty()) {
        OutlinedButton(
            onClick = onAddMissing,
            enabled = !state.isAddingToShoppingList && !state.isAddedToShoppingList,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("add_to_shopping_button"),
        ) {
            AnimatedButtonLabel(
                targetState = state.isAddedToShoppingList,
                label = "shoppingButtonLabel",
            ) { isAdded ->
                Text(
                    text = stringResource(
                        if (isAdded) R.string.shopping_added_label else R.string.shopping_add_missing_button,
                    ),
                )
            }
        }
    }
}
