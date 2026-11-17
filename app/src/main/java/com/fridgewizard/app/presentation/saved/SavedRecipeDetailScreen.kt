package com.fridgewizard.app.presentation.saved

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.RecipeRequest
import com.fridgewizard.app.core.model.RecipeScaler
import com.fridgewizard.app.presentation.common.RecipeContent
import com.fridgewizard.app.presentation.common.RecipeShareBottomSheet
import com.fridgewizard.app.presentation.common.RecipeShareHelper
import com.fridgewizard.app.presentation.common.rememberRecipeShareText
import com.fridgewizard.app.presentation.common.shareRecipeText
import com.fridgewizard.shared.contract.RecipeRequestLimits

/**
 * Kayıtlı tarif detayı. Kayıt kaynağı Room olduğu için tarif,
 * gözlemlenen listeden kimlikle seçilir; bulunamazsa kullanıcıya
 * yerelleştirilmiş bir açıklama gösterilir. Porsiyon adımlayıcısı
 * miktarları yalnız görünümde oransal ölçekler (Faz 6b F4); kayıt
 * değişmez ve paylaşım o an görünen ölçekli içerikle yapılır (F5).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedRecipeDetailScreen(
    recipeId: String,
    onNavigateBack: () -> Unit,
    onStartCooking: (recipeId: String, servings: Int) -> Unit,
    viewModel: SavedRecipeDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Tarif kimliğiyle tek satır okunur; liste pencerelendiği için (issue #34)
    // eskisi gibi tam listeden seçilemez.
    val recipe = state.recipe?.recipe
    // -1 = "orijinal porsiyon"; süreç yeniden doğduğunda seçim korunur.
    var targetServings by rememberSaveable(recipeId) { mutableIntStateOf(-1) }
    val displayRecipe = recipe?.let { original ->
        val target = if (targetServings <= 0) original.servings else targetServings
        remember(original, target) { RecipeScaler.scale(original, target) }
    }
    val shareText = displayRecipe?.let { rememberRecipeShareText(it) }
    var showShareSheet by remember { mutableStateOf(false) }

    if (showShareSheet && displayRecipe != null && shareText != null) {
        RecipeShareBottomSheet(
            onShareAsImage = {
                RecipeShareHelper.shareRecipeImage(context, displayRecipe)
            },
            onShareAsText = {
                shareRecipeText(context, displayRecipe.title, shareText)
            },
            onDismiss = { showShareSheet = false },
        )
    }

    Scaffold(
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
                    if (displayRecipe != null && shareText != null) {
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
                recipe == null || displayRecipe == null -> Text(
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
                    RecipeContent(
                        recipe = displayRecipe,
                        onStartCooking = { onStartCooking(displayRecipe.id, displayRecipe.servings) },
                    )
                }
            }
        }
    }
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
