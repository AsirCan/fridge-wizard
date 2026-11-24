package com.fridgewizard.app.presentation.recipes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.TextButton
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.fridgewizard.app.presentation.common.cuisineLabel
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.app.ui.theme.shimmerPlaceholder
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.presentation.account.GoogleSignInButton
import com.fridgewizard.app.presentation.common.AnimatedButtonLabel
import com.fridgewizard.app.presentation.common.RecipeContent
import com.fridgewizard.app.presentation.common.RecipeShareBottomSheet
import com.fridgewizard.app.presentation.common.RecipeShareHelper
import com.fridgewizard.app.presentation.common.RecipeSkeleton
import com.fridgewizard.app.presentation.common.SaveRecipeSheet
import com.fridgewizard.app.presentation.common.rememberRecipeShareText
import com.fridgewizard.app.presentation.common.rememberSkeletonVisible
import com.fridgewizard.app.presentation.common.shareRecipeText
import com.fridgewizard.app.presentation.common.toMessageRes
import com.fridgewizard.app.presentation.report.HideReportedRecipeConfirmDialog
import com.fridgewizard.app.presentation.report.RecipeReportAction
import com.fridgewizard.app.presentation.report.RecipeReportUiState
import com.fridgewizard.app.presentation.report.RecipeReportViewModel
import com.fridgewizard.app.presentation.report.ReportRecipeButton
import com.fridgewizard.app.presentation.report.ReportRecipeSheet
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween

/** Tarif önerisi ekranı: loading / content / error durumları ve kaydetme. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipesScreen(
    onNavigateBack: () -> Unit,
    onStartCooking: (recipeId: String, servings: Int) -> Unit,
    onNavigateToAccount: () -> Unit,
    onNavigateToSavedRecipes: () -> Unit,
    viewModel: RecipesViewModel = hiltViewModel(),
    reportViewModel: RecipeReportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reportState by reportViewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.recipe_saved_snackbar)
    val saveFailedMessage = stringResource(R.string.recipe_save_failed_snackbar)
    val addedToListMessage = stringResource(R.string.shopping_added_snackbar)
    val addToListFailedMessage = stringResource(R.string.shopping_add_failed_snackbar)
    val deleteFailedMessage = stringResource(R.string.history_delete_failed_snackbar)

    val activeRecipeId = state.recipe?.id
    LaunchedEffect(activeRecipeId) {
        if (activeRecipeId != null) {
            reportViewModel.onAction(RecipeReportAction.BindRecipe(activeRecipeId))
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                RecipesEffect.RecipeSaved -> snackbarHostState.showSnackbar(savedMessage)
                RecipesEffect.SaveFailed -> snackbarHostState.showSnackbar(saveFailedMessage)
                RecipesEffect.AddedToShoppingList -> snackbarHostState.showSnackbar(addedToListMessage)
                RecipesEffect.AddToShoppingListFailed -> snackbarHostState.showSnackbar(addToListFailedMessage)
                // İptal sonrası Malzemeler'e dön (NavHost'taki mevcut geri çağrısı).
                RecipesEffect.Cancelled -> onNavigateBack()
                RecipesEffect.OpenAccount -> onNavigateToAccount()
                RecipesEffect.ReportedRecipeHidden -> onNavigateBack()
                RecipesEffect.HideReportedRecipeFailed -> snackbarHostState.showSnackbar(deleteFailedMessage)
            }
        }
    }

    RecipesContent(
        state = state,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onStartCooking = onStartCooking,
        onNavigateToSavedRecipes = onNavigateToSavedRecipes,
        reportState = reportState,
        onReportAction = reportViewModel::onAction,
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
    // Varsayılan yalnız durumsuz gövdede (kapı testleri gezinmeyi denemez);
    // durumlu `RecipesScreen`'de zorunlu tutularak ölü bağlantı önlenir.
    onNavigateToSavedRecipes: () -> Unit = {},
    reportState: RecipeReportUiState = RecipeReportUiState(),
    onReportAction: (RecipeReportAction) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    /**
     * İskelet eşiğini (bkz. `SkeletonTiming`) atlar: yükleme durumu ilk
     * kareden itibaren çizilir. **Yalnız test ve önizleme içindir** —
     * gerçek ekranda kısa yüklemelerde iskeletin hiç görünmemesi bilinçli
     * bir davranıştır (issue #36).
     */
    skipSkeletonDelay: Boolean = false,
) {
    val context = LocalContext.current
    val shareText = state.recipe?.let { rememberRecipeShareText(it) }
    // Koşul kare boyunca sabittir (parametre), bu yüzden `remember`/`LaunchedEffect`
    // içeren yardımcının koşullu çağrılması kompozisyon gruplarını bozmaz.
    val showSkeleton = if (skipSkeletonDelay) {
        state.isLoading
    } else {
        rememberSkeletonVisible(state.isLoading)
    }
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

    val currentRecipe = state.recipe
    if (showShareSheet && currentRecipe != null && shareText != null) {
        RecipeShareBottomSheet(
            onShareAsImage = {
                RecipeShareHelper.shareRecipeImage(context, currentRecipe)
            },
            onShareAsText = {
                shareRecipeText(context, currentRecipe.title, shareText)
            },
            onDismiss = { showShareSheet = false },
        )
    }

    if (state.showSaveSheet && state.recipe != null && !state.isSaved) {
        SaveRecipeSheet(
            onSave = { personalization -> onAction(RecipesAction.SaveRecipe(personalization)) },
            onDismiss = { onAction(RecipesAction.DismissSaveSheet) },
        )
    }

    if (state.showSignInOffer) {
        SignInOfferBottomSheet(
            onAccept = { onAction(RecipesAction.SignInOfferAccepted) },
            onDismiss = { onAction(RecipesAction.SignInOfferDismissed) },
        )
    }

    if (reportState.isSheetOpen && currentRecipe != null && reportState.matchesRecipe(currentRecipe.id)) {
        ReportRecipeSheet(
            state = reportState,
            onSelectReason = { onReportAction(RecipeReportAction.SelectReason(it)) },
            onCommentChange = { onReportAction(RecipeReportAction.CommentChanged(it)) },
            onSubmit = { onReportAction(RecipeReportAction.Submit(currentRecipe)) },
            onDismiss = { onReportAction(RecipeReportAction.Dismiss) },
            onHideRecipe = { onReportAction(RecipeReportAction.RequestHideConfirmation) },
        )
    }

    if (reportState.showHideConfirmDialog && currentRecipe != null && reportState.matchesRecipe(currentRecipe.id)) {
        HideReportedRecipeConfirmDialog(
            titleRes = R.string.report_hide_history_dialog_title,
            messageRes = R.string.report_hide_history_dialog_message,
            onConfirm = {
                onReportAction(RecipeReportAction.Dismiss)
                onAction(RecipesAction.HideReportedRecipe)
            },
            onDismiss = { onReportAction(RecipeReportAction.DismissHideConfirmation) },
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
                        RecipeStage.Loading -> LoadingStage(
                            state = state,
                            onCancel = { onAction(RecipesAction.CancelGeneration) },
                        )
                        is RecipeStage.Failed -> FailedStage(
                            error = currentStage.error,
                            onRetry = { onAction(RecipesAction.Retry) },
                            onEditIngredients = onNavigateBack,
                            onBrowseSavedRecipes = onNavigateToSavedRecipes,
                        )
                        is RecipeStage.Ready -> ReadyStage(
                            recipe = currentStage.recipe,
                            state = state,
                            onSave = { onAction(RecipesAction.OpenSaveSheet) },
                            onDismissUnsavedNotice = { onAction(RecipesAction.DismissUnsavedNotice) },
                            onAddMissing = { onAction(RecipesAction.AddMissingToShoppingList) },
                            onStartCooking = onStartCooking,
                            onReport = { onReportAction(RecipeReportAction.Open) },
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
private fun LoadingStage(state: RecipesUiState, onCancel: () -> Unit) {
    RecipeLoadingContent(state = state, onCancel = onCancel)
}

/**
 * Aşamalı, dürüst ve iptal edilebilir bekleme gövdesi (issue #201).
 *
 * Yüzde veya geri sayım yoktur; aşama durumları [buildLoadingStages] ile gerçek
 * olaylardan türetilir. Görsel regresyon testleri doğrudan bunu çizer
 * (iskelet eşiği beklenmeden).
 */
@Composable
internal fun RecipeLoadingContent(state: RecipesUiState, onCancel: () -> Unit) {
    val reduceMotion = LocalReduceMotion.current
    val stages = remember(state.loadingInput, state.loadingPhase) {
        buildLoadingStages(state.loadingInput, state.loadingPhase)
    }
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
            text = stringResource(R.string.recipe_loading_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        // Dış sütun alt düğümleri birleştirmez ve liveRegion taşımaz: her
        // LoadingStageRow kendi birleşik canlı bölgesidir. Birleştirme olsaydı
        // tek değerli stateDescription çakışırdı; liveRegion yalnız dış sütunda
        // kalsaydı aşama geçişinde yalnızca çocuk satırın stateDescription'ı
        // değişeceği için dış düğümden canlı bölge olayı çıkmazdı (issue #201).
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("recipe_loading_stages"),
        ) {
            stages.forEach { stage -> LoadingStageRow(stage) }
        }
        RecipeSkeleton(modifier = Modifier.padding(top = 8.dp))
        AnimatedVisibility(
            visible = state.isTakingLong,
            enter = if (reduceMotion) EnterTransition.None else fadeIn(),
            exit = if (reduceMotion) ExitTransition.None else fadeOut(),
        ) {
            Text(
                text = stringResource(R.string.recipe_loading_long_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("recipe_loading_long_note"),
            )
        }
        TextButton(
            onClick = onCancel,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("recipe_loading_cancel"),
        ) {
            Text(text = stringResource(R.string.recipe_loading_cancel))
        }
    }
}

@Composable
private fun LoadingStageRow(stage: LoadingStage) {
    val label = loadingStageLabel(stage.kind)
    val stateText = stringResource(
        when (stage.status) {
            LoadingStageStatus.Done -> R.string.recipe_loading_state_done
            LoadingStageStatus.Active -> R.string.recipe_loading_state_active
            LoadingStageStatus.Pending -> R.string.recipe_loading_state_pending
        },
    )
    val dimmed = stage.status == LoadingStageStatus.Pending
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            // Her aşama satırı birleşik ve nazik canlı bölgedir: yalnız aşama
            // geçişinde stateDescription'ı değişen satırlar (ad + yeni durum)
            // TalkBack'e duyurulur; durumu değişmeyen satırlar sessiz kalır.
            .semantics(mergeDescendants = true) {
                stateDescription = stateText
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        // Durum ikonu süs: durum bilgisi stateDescription ile okunur.
        when (stage.status) {
            LoadingStageStatus.Done -> Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            LoadingStageStatus.Active -> Box(
                modifier = Modifier
                    .size(20.dp)
                    .shimmerPlaceholder(shape = CircleShape),
            )
            LoadingStageStatus.Pending -> Box(
                modifier = Modifier
                    .size(20.dp)
                    .border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape,
                    ),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (dimmed) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

/** Aşama türünü yerelleştirilmiş kullanıcı metnine çözer. */
@Composable
private fun loadingStageLabel(kind: LoadingStageKind): String = when (kind) {
    is LoadingStageKind.IngredientsRead -> pluralStringResource(
        R.plurals.recipe_loading_stage_ingredients,
        kind.count,
        kind.count,
    )
    is LoadingStageKind.AllergenFilter ->
        stringResource(R.string.recipe_loading_stage_allergens, kind.allergens.joinToString(", "))
    is LoadingStageKind.Cuisine ->
        stringResource(R.string.recipe_loading_stage_cuisine, cuisineLabel(kind.cuisine))
    LoadingStageKind.WritingRecipe -> stringResource(R.string.recipe_loading_stage_writing)
    LoadingStageKind.FinalCheck -> stringResource(R.string.recipe_loading_stage_final_check)
}

@Composable
private fun FailedStage(
    error: AppError,
    onRetry: () -> Unit,
    onEditIngredients: () -> Unit,
    onBrowseSavedRecipes: () -> Unit,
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
    when (error) {
        // Doğrulama veya içerik engeli aynı malzemelerle yeniden denemede değişmez;
        // kullanıcıya malzemeleri düzenlemek üzere geri dönme düğmesi sunulur.
        is AppError.Validation, AppError.ContentBlocked -> {
            Button(
                onClick = onEditIngredients,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .testTag("edit_ingredients_button"),
            ) {
                Text(text = stringResource(R.string.recipe_edit_ingredients_button))
            }
        }
        // Günlük servis kapasitesi dolduğunda yeniden denemek boşa gider;
        // birincil eylem çevrimdışı kayıtlı tariflere yönlendirir (issue #232).
        // `UpdateRequired` ve `FeatureTemporarilyUnavailable` için otomatik
        // yeniden deneme yoktur (`ResilientRecipeRepository`), ancak sunucu
        // tabanı geri çekildiğinde veya kill switch kalktığında kullanıcı
        // kalıcı olarak takılmasın diye kullanıcı başlatmalı yeniden deneme
        // `else` dalında açık kalır (issue #237).
        AppError.ServiceCapacityExhausted -> {
            Button(
                onClick = onBrowseSavedRecipes,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .testTag("recipes_error_saved_cta"),
            ) {
                Text(text = stringResource(R.string.recipe_error_browse_saved_button))
            }
        }
        else -> {
            // Ağ ya da sunucu hatalarında yeniden denemenin yanında çevrimdışı
            // kayıtlı tariflere çıkış yolu sunulur (issue #239). %200 yazı ölçeği
            // ve dar ekranlarda düğmelerin ezilmemesi için `FlowRow` kullanılır.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onRetry,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("retry_button"),
                ) {
                    Text(text = stringResource(R.string.recipe_retry_button))
                }
                OutlinedButton(
                    onClick = onBrowseSavedRecipes,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("recipes_error_saved_cta"),
                ) {
                    Text(text = stringResource(R.string.recipe_error_browse_saved_button))
                }
            }
        }
    }
}

@Composable
private fun ReadyStage(
    recipe: Recipe,
    state: RecipesUiState,
    onSave: () -> Unit,
    onDismissUnsavedNotice: () -> Unit,
    onAddMissing: () -> Unit,
    onStartCooking: (recipeId: String, servings: Int) -> Unit,
    onReport: () -> Unit,
) {
    RecipeContent(
        recipe = recipe,
        userAllergens = state.userAllergens,
        onStartCooking = { onStartCooking(recipe.id, recipe.servings) },
        onAddMissingToShoppingList = onAddMissing,
        isAddingToShoppingList = state.isAddingToShoppingList,
        isAddedToShoppingList = state.isAddedToShoppingList,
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
    if (state.showUnsavedNotice) {
        UnsavedRecipeNoticeBanner(
            isSaving = state.isSaving,
            onSave = onSave,
            onDismiss = onDismissUnsavedNotice,
        )
    }
    ReportRecipeButton(onClick = onReport)
}

/**
 * Kaydedilmemiş tarif teslim edildiğinde geçmişin [RecipeHistoryRepository.MAX_ENTRIES]
 * sınırı nedeniyle tarifin kalıcı olmadığını sakin bir dille bildiren bilgi
 * şeridi (issue #203).
 *
 * Karanlık kalıp sınırını korur: kırmızı/hata rengi, geri sayım veya titreşim
 * kullanılmaz; ikona ek olarak açıklama metni sunulur ve "Gerek yok" kararı bu
 * tarif için kalıcı olarak saklanır.
 */
@Composable
internal fun UnsavedRecipeNoticeBanner(
    isSaving: Boolean,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("unsaved_recipe_notice"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.recipe_unsaved_notice_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = stringResource(
                    R.string.recipe_unsaved_notice_body,
                    RecipeHistoryRepository.MAX_ENTRIES,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // %200 yazı ölçeğinde ve dar ekranlarda düğmelerin ezilmemesi için
            // `Row` yerine `FlowRow` kullanılır.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onSave,
                    enabled = !isSaving,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("unsaved_notice_save_button"),
                ) {
                    Text(text = stringResource(R.string.recipe_unsaved_notice_save))
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("unsaved_notice_dismiss_button"),
                ) {
                    Text(text = stringResource(R.string.recipe_unsaved_notice_dismiss))
                }
            }
        }
    }
}

/**
 * İlk tarif kaydedildikten sonra ömür boyu bir kez gösterilen isteğe bağlı
 * Google ile giriş teklifi (issue #201, ADR-0021).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignInOfferBottomSheet(
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("sign_in_offer_sheet"),
    ) {
        SignInOfferSheetBody(
            onAccept = onAccept,
            onDismiss = onDismiss,
        )
    }
}

/**
 * Giriş teklifi sayfasının durumsuz gövdesi.
 *
 * Erişilebilirlik denetimlerinin pencere ayrımı olmadan gövdeyi doğrudan
 * ölçebilmesi için ayrı tutulur.
 */
@Composable
internal fun SignInOfferSheetBody(
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.sign_in_offer_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() }
                .testTag("sign_in_offer_title"),
        )
        Text(
            text = stringResource(R.string.sign_in_offer_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sign_in_offer_body"),
        )
        GoogleSignInButton(
            onClick = onAccept,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .testTag("sign_in_offer_accept"),
        )
        TextButton(
            onClick = onDismiss,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 48.dp)
                .testTag("sign_in_offer_dismiss"),
        ) {
            Text(text = stringResource(R.string.sign_in_offer_dismiss))
        }
    }
}
