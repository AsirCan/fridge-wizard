package com.fridgewizard.app.presentation.ingredients

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.ConfigurationCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.presentation.common.AnimatedItemColumn
import com.fridgewizard.app.presentation.common.BrandCard
import com.fridgewizard.app.presentation.common.BrandIconBadge
import com.fridgewizard.app.presentation.common.BrandPrimaryCta
import com.fridgewizard.app.presentation.common.formatQuantity
import com.fridgewizard.app.presentation.common.toLabelRes
import com.fridgewizard.app.presentation.common.toMessageRes
import com.fridgewizard.app.presentation.quota.QuotaIndicator
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween
import java.util.Locale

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

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                HeroHeader()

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
                    BrandCard(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(error.toMessageRes()),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.testTag("input_error_text"),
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

                ServingsAndMaxTimeCard(state = state, onAction = onAction)

                BrandPrimaryCta(
                    text = stringResource(R.string.continue_button),
                    onClick = { onAction(IngredientsAction.ContinueToRecipes) },
                    enabled = state.canContinue,
                    leadingIcon = {
                        // Material Icons'ın resmî auto_awesome çizimi yerel
                        // drawable olarak taşınır; yeni bağımlılık eklenmez.
                        Icon(
                            painter = painterResource(R.drawable.ic_auto_awesome),
                            contentDescription = null,
                            tint = LocalContentColor.current,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    modifier = Modifier.testTag("continue_button"),
                )
            }
        }
    }
}

/**
 * Marka satırı + günün sorusu + açıklama; onaylı "B · Yeşil" düzeninde
 * tek bir `primaryContainer` kart içinde (issue #241, Faz 4a & Faz 5).
 *
 * Genişlik yeterliyken ve normal yazı ölçeğinde (`fontScale < 1.5`) sağ
 * kenardan taşan dekoratif salata tabağı çizilir; dar ekranda veya %200 yazı
 * ölçeğinde metnin kelime ortasından bölünmemesi için tabak gizlenir ve metin
 * tüm kart genişliğini kullanır.
 */
@Composable
private fun HeroHeader() {
    val colors = MaterialTheme.colorScheme
    val fontScale = LocalDensity.current.fontScale
    BrandCard(
        containerColor = colors.primaryContainer,
        shape = RoundedCornerShape(28.dp),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val showPlate = maxWidth >= HERO_PLATE_MIN_CARD_WIDTH &&
                fontScale < HERO_PLATE_MAX_FONT_SCALE
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 20.dp,
                        top = 20.dp,
                        bottom = 20.dp,
                        end = if (showPlate) HERO_TEXT_END_PADDING_WITH_PLATE else 20.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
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
                    color = colors.onPrimaryContainer,
                )
                Text(
                    text = stringResource(R.string.ingredients_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onPrimaryContainer,
                )
            }
            if (showPlate) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clearAndSetSemantics { },
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_plate_salad),
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .offset(x = HERO_PLATE_OVERHANG)
                            .size(HERO_PLATE_SIZE),
                    )
                }
            }
        }
    }
}

private val HERO_PLATE_SIZE = 164.dp
private val HERO_PLATE_OVERHANG = 34.dp
private val HERO_TEXT_END_PADDING_WITH_PLATE = 142.dp
private val HERO_PLATE_MIN_CARD_WIDTH = 320.dp
private const val HERO_PLATE_MAX_FONT_SCALE = 1.5f

/** Malzeme giriş formu: tek kart içinde ad + miktar/birim + eylemler. */
@Composable
private fun DraftCard(
    state: IngredientsUiState,
    onAction: (IngredientsAction) -> Unit,
    onNavigateToRecognition: () -> Unit,
    ingredientNameFocusRequester: FocusRequester,
) {
    val quantityFocusRequester = remember { FocusRequester() }
    val unitFocusRequester = remember { FocusRequester() }
    val addFocusRequester = remember { FocusRequester() }
    val scanFocusRequester = remember { FocusRequester() }
    BrandCard(contentPadding = PaddingValues(16.dp), modifier = Modifier.fillMaxWidth()) {
        // "Ekle" görsel olarak adın sağında kalır; okuma ve D-pad sırası formun
        // mantıksal akışını izler: ad → miktar → birim → ekle → fotoğraftan tanı.
        Column(modifier = Modifier.semantics { isTraversalGroup = true }) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = state.draftName,
                    onValueChange = { onAction(IngredientsAction.UpdateDraftName(it)) },
                    label = { Text(stringResource(R.string.ingredient_name_label)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(ingredientNameFocusRequester)
                        .focusProperties {
                            next = quantityFocusRequester
                        }
                        .semantics { traversalIndex = 0f }
                        .testTag("ingredient_name_input"),
                )
                // Tek vurgu ilkesi: birincil eylem varsayılan primary/onPrimary
                // renkleriyle öne çıkar; erişilebilir ad ikonda korunur.
                FilledIconButton(
                    onClick = { onAction(IngredientsAction.SubmitDraft) },
                    modifier = Modifier
                        .size(48.dp)
                        .focusRequester(addFocusRequester)
                        .focusProperties {
                            next = scanFocusRequester
                            previous = unitFocusRequester
                        }
                        .semantics { traversalIndex = 4f }
                        .testTag("add_ingredient_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        // Görünür "Ekle" etiketi ikonun erişilebilir adı olarak korunur.
                        contentDescription = stringResource(R.string.ingredient_add_button),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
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
                            .focusRequester(quantityFocusRequester)
                            .focusProperties {
                                next = unitFocusRequester
                                previous = ingredientNameFocusRequester
                            }
                            .semantics { traversalIndex = 1f }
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
                            .focusRequester(unitFocusRequester)
                            .focusProperties {
                                next = addFocusRequester
                                previous = quantityFocusRequester
                            }
                            .semantics { traversalIndex = 2f }
                            .testTag("ingredient_unit_input"),
                    )
                }
                Text(
                    text = stringResource(R.string.amount_unit_optional_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .semantics { traversalIndex = 3f }
                        .testTag("ingredient_amount_unit_optional_note"),
                )
            }
            // Mohupta olduğu gibi tam genişlikte hap düğme. Yatayda iki düğme
            // yanyana koyulmadı: %200 yazı ölçeğinde "Fotoğraftan tanı" tek
            // kelime olarak bile yarı genişliğe sığmıyordu (issue #14 bulgusu).
            OutlinedButton(
                onClick = onNavigateToRecognition,
                shape = CircleShape,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .focusRequester(scanFocusRequester)
                    .focusProperties {
                        previous = addFocusRequester
                    }
                    .semantics { traversalIndex = 5f }
                    .testTag("scan_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_photo_camera),
                    contentDescription = null,
                    tint = LocalContentColor.current,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                Text(text = stringResource(R.string.ingredients_scan_button))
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

/**
 * Malzeme rozetinde gösterilecek ilk harf. `uppercaseChar()` yerel ayarı
 * bilmediği için "incir"i Türkçede `I` yapar; `uppercase(locale)` doğru `İ` üretir.
 * İlk code point vekil çifti olarak bölünmez; ad boşsa rozet çizilmez.
 */
internal fun ingredientInitial(name: String, locale: Locale): String? {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return null
    val firstCodePoint = String(Character.toChars(trimmed.codePointAt(0)))
    return firstCodePoint.uppercase(locale)
}

/** Tek malzeme kartı: baş harf rozeti + ad + miktar + silme. */
@Composable
private fun IngredientCard(
    ingredient: Ingredient,
    onDelete: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val locale = remember(configuration) {
        ConfigurationCompat.getLocales(configuration)[0] ?: Locale.getDefault()
    }
    val initial = ingredientInitial(ingredient.name, locale)
    BrandCard(
        contentPadding = PaddingValues(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (initial != null) {
                BrandIconBadge(letter = initial)
            }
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
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp),
            ) {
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

/**
 * Porsiyon ve azami süre; onaylı mockup'ta olduğu gibi tek kartın iki satırı
 * ve aralarında `outlineVariant` ayıracı (issue #241, Faz 4a).
 */
@Composable
private fun ServingsAndMaxTimeCard(
    state: IngredientsUiState,
    onAction: (IngredientsAction) -> Unit,
) {
    val decreaseServingsDesc = stringResource(R.string.servings_decrease_content_desc)
    val increaseServingsDesc = stringResource(R.string.servings_increase_content_desc)
    BrandCard(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 56.dp),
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
                shape = CircleShape,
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
                shape = CircleShape,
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
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.heightIn(min = 64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
    BrandCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = contentDesc }
            .testTag("pantry_entry_card"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BrandIconBadge(letter = stringResource(R.string.pantry_header_emoji))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.pantry_entry_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (itemCount > 0) {
                        stringResource(R.string.pantry_entry_subtitle, itemCount)
                    } else {
                        stringResource(R.string.pantry_entry_empty_subtitle)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                // Kart zaten açıklandı; ok yalnız görsel ipucu.
                contentDescription = null,
            )
        }
    }
}
