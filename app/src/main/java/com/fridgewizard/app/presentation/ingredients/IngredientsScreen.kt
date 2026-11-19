package com.fridgewizard.app.presentation.ingredients

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.presentation.common.AnimatedItemColumn
import com.fridgewizard.app.presentation.common.formatQuantity
import com.fridgewizard.app.presentation.common.toLabelRes
import com.fridgewizard.app.presentation.common.toMessageRes
import com.fridgewizard.app.presentation.quota.QuotaIndicator
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween

/**
 * Ana ekran: kullanıcı elindeki malzemeleri ekler, porsiyon ve süre
 * sınırını belirler, tarif önerisine geçer (Faz 5b tasarım dili).
 */
@Composable
fun IngredientsScreen(
    onNavigateToRecipes: () -> Unit,
    onNavigateToRecognition: () -> Unit,
    onNavigateToPantry: () -> Unit,
    onNavigateToSavedRecipes: () -> Unit,
    onNavigateToShoppingList: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onOpenQuotaLimit: () -> Unit,
    viewModel: IngredientsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val ingredientNameFocusRequester = remember { FocusRequester() }
    val cardDismissedMessage = stringResource(R.string.kitchen_readiness_dismissed_snackbar)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                IngredientsEffect.NavigateToRecipes -> onNavigateToRecipes()
                IngredientsEffect.NavigateToPantry -> onNavigateToPantry()
                IngredientsEffect.NavigateToSavedRecipes -> onNavigateToSavedRecipes()
                IngredientsEffect.NavigateToShoppingList -> onNavigateToShoppingList()
                IngredientsEffect.NavigateToSettings -> onNavigateToSettings()
                IngredientsEffect.FocusIngredientInput -> ingredientNameFocusRequester.requestFocus()
                IngredientsEffect.ShowKitchenReadinessDismissed ->
                    snackbarHostState.showSnackbar(cardDismissedMessage)
            }
        }
    }

    IngredientsContent(
        state = state,
        onAction = viewModel::onAction,
        onNavigateToRecognition = onNavigateToRecognition,
        onNavigateToPantry = onNavigateToPantry,
        onOpenQuotaLimit = onOpenQuotaLimit,
        ingredientNameFocusRequester = ingredientNameFocusRequester,
        snackbarHostState = snackbarHostState,
    )
}

/**
 * Ekranın durumsuz gövdesi (issue #14).
 *
 * ViewModel'den ayrıldı ki ekran görüntüsü testleri her durumu (boş liste,
 * dolu liste, giriş hatası) Hilt kurmadan doğrudan çizebilsin. Ayrım aynı
 * zamanda önizlemeleri ve gelecekteki durum testlerini de mümkün kılıyor.
 */
@Composable
internal fun IngredientsContent(
    state: IngredientsUiState,
    onAction: (IngredientsAction) -> Unit,
    onNavigateToRecognition: () -> Unit,
    onNavigateToPantry: () -> Unit,
    // Varsayılan yalnız gövdede var (SavedRecipesContent ile aynı gerekçe):
    // ekran görüntüsü, erişilebilirlik ve yerleşim kapıları gezinmeyi denemiyor.
    onOpenQuotaLimit: () -> Unit = {},
    ingredientNameFocusRequester: FocusRequester = remember { FocusRequester() },
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    // Geçiş süreleri `transitionSpec` içinde okunamaz (composable değil);
    // hareket token'ları burada çözülüp yakalanır.
    val headerFadeIn = motionTween<Float>(MotionTokens.DURATION_MEDIUM_MILLIS)
    val headerFadeOut = motionTween<Float>(MotionTokens.DURATION_SHORT_MILLIS)
    val headerSizeSpec = motionTween<IntSize>(MotionTokens.DURATION_MEDIUM_MILLIS)

    // Kenar dolgusunu hero kendisi yönetir: degrade durum çubuğunun altına uzanır.
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            HeroHeader()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (state.isKitchenReadinessCardVisible) {
                    state.kitchenReadiness?.let { readiness ->
                        KitchenReadinessCard(
                            readiness = readiness,
                            onAction = onAction,
                        )
                    }
                }

                state.quota?.let { quota ->
                    QuotaIndicator(
                        quota = quota,
                        onSeeOptions = onOpenQuotaLimit,
                    )
                }

                PantryEntryCard(
                    itemCount = state.pantryItemCount,
                    onClick = onNavigateToPantry,
                )

                DraftCard(
                    state = state,
                    onAction = onAction,
                    onNavigateToRecognition = onNavigateToRecognition,
                    ingredientNameFocusRequester = ingredientNameFocusRequester,
                )

                state.inputError?.let { error ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(error.toMessageRes()),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("input_error_text"),
                        )
                    }
                }

                // Boş durum ile liste başlığı aynı yeri paylaşır: ilk malzeme
                // eklendiğinde biri diğerine dönüşür, ikisi bir kare üst üste
                // binip düzeni zıplatmaz (AnimatedContent yüksekliği de sürer).
                AnimatedContent(
                    targetState = state.ingredients.isEmpty(),
                    transitionSpec = {
                        (fadeIn(animationSpec = headerFadeIn) togetherWith fadeOut(animationSpec = headerFadeOut))
                            .using(SizeTransform(clip = false) { _, _ -> headerSizeSpec })
                    },
                    label = "ingredientsListHeader",
                ) { isEmpty ->
                    if (isEmpty) {
                        EmptyIngredients(
                            pantrySuggestions = state.pantrySuggestions,
                            onAddFromPantry = { name ->
                                onAction(IngredientsAction.AddFromPantry(name))
                            },
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.ingredients_list_header, state.ingredients.size),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                AnimatedItemColumn(
                    items = state.ingredients,
                    keyOf = { it.id },
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) { ingredient ->
                    IngredientCard(
                        ingredient = ingredient,
                        onDelete = { onAction(IngredientsAction.RemoveIngredient(ingredient.id)) },
                    )
                }

                ServingsCard(state = state, onAction = onAction)

                OutlinedTextField(
                    value = state.maxTimeText,
                    onValueChange = { onAction(IngredientsAction.UpdateMaxTime(it)) },
                    label = { Text(stringResource(R.string.max_time_label)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("max_time_input"),
                )

                Button(
                    onClick = { onAction(IngredientsAction.ContinueToRecipes) },
                    enabled = state.canContinue,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("continue_button"),
                ) {
                    Text(
                        text = stringResource(R.string.continue_button),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

/** Selamlayan degrade başlık: marka kimliği + günün sorusu. */
@Composable
private fun HeroHeader() {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(colors.primaryContainer, colors.background),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(text = stringResource(R.string.hero_emoji), fontSize = 22.sp)
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onPrimaryContainer,
                )
            }
            Text(
                text = stringResource(R.string.home_greeting),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground,
            )
            Text(
                text = stringResource(R.string.ingredients_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/** Malzeme giriş formu: tek kart içinde ad + miktar/birim + eylemler. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun DraftCard(
    state: IngredientsUiState,
    onAction: (IngredientsAction) -> Unit,
    onNavigateToRecognition: () -> Unit,
    ingredientNameFocusRequester: FocusRequester,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.draftName,
                onValueChange = { onAction(IngredientsAction.UpdateDraftName(it)) },
                label = { Text(stringResource(R.string.ingredient_name_label)) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(ingredientNameFocusRequester)
                    .testTag("ingredient_name_input"),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.draftQuantity,
                        onValueChange = { onAction(IngredientsAction.UpdateDraftQuantity(it)) },
                        label = { Text(stringResource(R.string.ingredient_quantity_label)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ingredient_quantity_input"),
                    )
                    OutlinedTextField(
                        value = state.draftUnit,
                        onValueChange = { onAction(IngredientsAction.UpdateDraftUnit(it)) },
                        label = { Text(stringResource(R.string.ingredient_unit_label)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ingredient_unit_input"),
                    )
                }
                Text(
                    text = stringResource(R.string.amount_unit_optional_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("ingredient_amount_unit_optional_note"),
                )
            }
            // Yarı yarıya bölünmüş bir `Row` değil: %200 yazı ölçeğinde
            // "Fotoğraftan tanı" yarım genişliğe tek kelime olarak bile
            // sığmıyor ve kelime ortasından bölünüyordu. `FlowRow` sığmayan
            // düğmeyi alt satıra indirir; eşik ya da yazı ölçeği kontrolü
            // gerekmez, karar ölçüden çıkar (issue #14 kapısının bulgusu).
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 2,
            ) {
                FilledTonalButton(
                    onClick = { onAction(IngredientsAction.SubmitDraft) },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.testTag("add_ingredient_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.ingredient_add_button),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                OutlinedButton(
                    onClick = onNavigateToRecognition,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.testTag("scan_button"),
                ) {
                    Text(text = stringResource(R.string.ingredients_scan_button))
                }
            }
        }
    }
}

/**
 * Boş durum: kiler boşsa sıcak bir davet, kilerde malzeme varsa tek dokunuşla
 * listeye eklenebilen öneri çipleri sunulur (issue #199).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyIngredients(
    pantrySuggestions: List<String>,
    onAddFromPantry: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp)
            .testTag("ingredients_empty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = stringResource(R.string.empty_basket_emoji), fontSize = 44.sp)
        if (pantrySuggestions.isEmpty()) {
            Text(
                text = stringResource(R.string.ingredients_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                text = pluralStringResource(
                    R.plurals.ingredients_empty_with_pantry,
                    pantrySuggestions.size,
                    pantrySuggestions.size,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("ingredients_empty_pantry_prompt"),
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .testTag("pantry_suggestions_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                pantrySuggestions.forEachIndexed { index, name ->
                    val addContentDesc = stringResource(
                        R.string.pantry_suggestion_add_content_desc,
                        name,
                    )
                    AssistChip(
                        onClick = { onAddFromPantry(name) },
                        label = { Text(text = name) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(AssistChipDefaults.IconSize),
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .semantics { contentDescription = addContentDesc }
                            .testTag("pantry_suggestion_chip_$index"),
                    )
                }
            }
        }
    }
}

/** Tek malzeme kartı: renkli nokta + ad + miktar + silme. */
@Composable
private fun IngredientCard(
    ingredient: Ingredient,
    onDelete: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ingredient.name,
                    style = MaterialTheme.typography.bodyLarge,
                )
                ingredient.quantity?.let { quantity ->
                    val unitPart = ingredient.unit?.let { " " + stringResource(it.toLabelRes()) }.orEmpty()
                    Text(
                        text = formatQuantity(quantity) + unitPart,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(
                        R.string.ingredient_delete_content_desc,
                        ingredient.name,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Porsiyon seçici: kart içinde −/+ adımlayıcı. */
@Composable
private fun ServingsCard(
    state: IngredientsUiState,
    onAction: (IngredientsAction) -> Unit,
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
                text = stringResource(R.string.servings_label, state.servings),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .weight(1f)
                    .testTag("servings_label"),
            )
            OutlinedButton(
                onClick = { onAction(IngredientsAction.DecreaseServings) },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("servings_decrease_button")
                    .semantics { contentDescription = decreaseServingsDesc },
            ) {
                Text(text = stringResource(R.string.symbol_minus), style = MaterialTheme.typography.titleMedium)
            }
            Button(
                onClick = { onAction(IngredientsAction.IncreaseServings) },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(48.dp)
                    .testTag("servings_increase_button")
                    .semantics { contentDescription = increaseServingsDesc },
            ) {
                Text(text = stringResource(R.string.symbol_plus), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/**
 * Kiler giriş noktası (issue #21).
 *
 * Alt gezinmeye beşinci sekme eklenmedi (ürün kararı): Türkçe etiketlerle
 * küçük ekran + büyük fontta sıkışıyor. Kiler buradan tam ekran açılır.
 */
@Composable
private fun PantryEntryCard(
    itemCount: Int,
    onClick: () -> Unit,
) {
    val contentDesc = stringResource(R.string.pantry_entry_content_desc)
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = contentDesc }
            .testTag("pantry_entry_card"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = stringResource(R.string.pantry_header_emoji), fontSize = 24.sp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.pantry_entry_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = if (itemCount > 0) {
                        stringResource(R.string.pantry_entry_subtitle, itemCount)
                    } else {
                        stringResource(R.string.pantry_entry_empty_subtitle)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                // Kart zaten açıklandı; ok yalnız görsel ipucu.
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}
