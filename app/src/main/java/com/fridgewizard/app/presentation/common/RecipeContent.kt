package com.fridgewizard.app.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeIngredient

/**
 * Tarifin tam içeriğini gösteren paylaşılan bileşen; üretim sonucu, kayıtlı
 * tarif detayı ve geçmiş tarif detayı ekranlarında kullanılır (Faz 5b, issue #241 Faz 4b).
 *
 * @param title Gösterilecek başlık; varsayılan tarifin kendi başlığıdır.
 *   Kayıtlı tariflerde kullanıcı başlığı (`displayTitle`) buradan verilir ve
 *   alerjen taramasına dahil edilir.
 * @param headerBadge Başlığın hemen altına çizilecek isteğe bağlı rozet satırı.
 * @param personalNote Kullanıcının kayıtlı tarife eklediği kişisel not metni;
 *   doluysa alerjen taramasına dahil edilir.
 * @param personalNoteSection Kullanıcıya özel kişisel not bölümü; yalnız kayıtlı
 *   tarif detayında verilir.
 * @param userAllergens Kullanıcının ayarlarda eklediği güncel alerjen listesi;
 *   tarif istemci tarafında `:shared` `AllergenMatcher` ile yeniden taranır,
 *   sunucu uyarılarıyla birleştirilip tekilleştirilir ve eşleşmeyen alerjenler
 *   için manuel kontrol hatırlatması çizilir (issue #233, ADR-0024).
 * @param onStartCooking verilirse özet kartının altına "Pişirmeye başla"
 *   birincil eylemi çizilir (issue #149). Varsayılan `null`, çünkü bileşen tarifi
 *   yalnız **göstermek** için de kullanılıyor (paylaşım metni denetimi,
 *   erişilebilirlik kapısının renk kuralı); oralarda eylemi olmayan bir düğme
 *   yanıltıcı olurdu.
 * @param onAddMissingToShoppingList verilirse eksik malzemeler kartının içine
 *   "Eksikleri alışveriş listesine ekle" hap düğmesi çizilir.
 */
@Composable
fun RecipeContent(
    recipe: Recipe,
    modifier: Modifier = Modifier,
    title: String = recipe.title,
    headerBadge: (@Composable () -> Unit)? = null,
    personalNote: String? = null,
    personalNoteSection: (@Composable () -> Unit)? = null,
    userAllergens: List<String> = emptyList(),
    onStartCooking: (() -> Unit)? = null,
    onAddMissingToShoppingList: (() -> Unit)? = null,
    isAddingToShoppingList: Boolean = false,
    isAddedToShoppingList: Boolean = false,
) {
    val configuration = LocalConfiguration.current
    val fontScale = LocalDensity.current.fontScale
    val locales = configuration.locales
    val warningLanguage = (if (!locales.isEmpty) locales[0]?.language else null)
        ?.takeIf { it.isNotBlank() }
        ?: recipe.language.code
    val allergenEvaluation = remember(recipe, title, personalNote, userAllergens, warningLanguage) {
        RecipeAllergenScanner.evaluate(
            recipe = recipe,
            userAllergens = userAllergens,
            language = warningLanguage,
            displayTitle = title,
            personalNote = personalNote,
        )
    }
    val plate = remember(recipe.title, recipe.language, recipe.id) {
        recipePlateFor(recipe.title, recipe.language, recipe.id)
    }
    val isCompactHero = fontScale >= COMPACT_HERO_FONT_SCALE ||
        configuration.screenHeightDp < COMPACT_HERO_MAX_SCREEN_HEIGHT_DP
    val heroHeight = if (isCompactHero) HERO_HEIGHT_COMPACT else HERO_HEIGHT_DEFAULT
    val plateSize = if (isCompactHero) HERO_PLATE_SIZE_COMPACT else HERO_PLATE_SIZE_DEFAULT

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("recipe_content"),
    ) {
        // Üst tabak görseli alanı: dekoratiftir, semantik ağaçtan çıkarılır.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(
                        topStart = HERO_SHEET_CORNER_RADIUS,
                        topEnd = HERO_SHEET_CORNER_RADIUS,
                    ),
                )
                .padding(bottom = HERO_SHEET_OVERLAP)
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            RecipePlateImage(
                plate = plate,
                modifier = Modifier.size(plateSize),
            )
        }

        // Alt içerik "sayfası": 28dp üst köşelerle görsel alanının alt kısmına
        // hafifçe biner; negatif offset yerine üst dolgu kullanıldığı için
        // kaydırma ve erişilebilirlik sınırları bozulmaz.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = heroHeight - HERO_SHEET_OVERLAP)
                .background(
                    color = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(
                        topStart = HERO_SHEET_CORNER_RADIUS,
                        topEnd = HERO_SHEET_CORNER_RADIUS,
                    ),
                )
                .padding(top = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Görselde mutfak/diyet çipleri başlığın üstündedir; TalkBack okuma
            // sırasında başlığın çiplerden önce duyulması için kap + traversalIndex
            // kullanılır (odak sırası focusProperties ile değiştirilmez).
            Column(
                modifier = Modifier.semantics { isTraversalGroup = true },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (recipe.cuisine.isNotBlank() || recipe.dietTags.isNotEmpty()) {
                    // `FlowRow`, `Row` değil (issue #15): rozetler ağırlıksızdır;
                    // %200 yazı ölçeğinde sığmayan alt satıra taşınır.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (recipe.cuisine.isNotBlank()) {
                            CuisineChip(
                                text = cuisineLabel(recipe.cuisine),
                                modifier = Modifier.testTag("recipe_cuisine_badge"),
                            )
                        }
                        recipe.dietTags.forEach { tag ->
                            DietChip(text = dietTagLabel(tag))
                        }
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics {
                        heading()
                        traversalIndex = -1f
                    },
                )
                headerBadge?.invoke()
                Text(
                    text = recipe.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            RecipeSummaryCard(recipe = recipe)

            personalNoteSection?.invoke()

            // Pişirme moduna giriş (issue #149) **malzemelerden önce**: mutfağa
            // geçen kullanıcı tarifi baştan sona okumak zorunda kalmadan, tek
            // dokunuşla adım adım moda girebilmeli.
            if (onStartCooking != null) {
                BrandPrimaryCta(
                    text = stringResource(R.string.cooking_start_button),
                    onClick = onStartCooking,
                    modifier = Modifier.testTag("start_cooking_button"),
                )
            }

            if (recipe.usedIngredients.isNotEmpty()) {
                IngredientSection(
                    title = stringResource(R.string.recipe_used_ingredients_header),
                    ingredients = recipe.usedIngredients,
                    badgeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    badgeIcon = Icons.Filled.Check,
                    stackQuantity = fontScale >= COMPACT_HERO_FONT_SCALE,
                )
            }

            if (recipe.missingIngredients.isNotEmpty()) {
                IngredientSection(
                    title = stringResource(R.string.recipe_missing_ingredients_header),
                    ingredients = recipe.missingIngredients,
                    badgeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    badgeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    badgeIcon = Icons.Filled.Add,
                    stackQuantity = fontScale >= COMPACT_HERO_FONT_SCALE,
                    footer = if (onAddMissingToShoppingList != null) {
                        {
                            OutlinedButton(
                                onClick = onAddMissingToShoppingList,
                                enabled = !isAddingToShoppingList && !isAddedToShoppingList,
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("add_to_shopping_button"),
                            ) {
                                AnimatedButtonLabel(
                                    targetState = isAddedToShoppingList,
                                    label = "shoppingButtonLabel",
                                ) { isAdded ->
                                    Text(
                                        text = stringResource(
                                            if (isAdded) {
                                                R.string.shopping_added_label
                                            } else {
                                                R.string.shopping_add_missing_button
                                            },
                                        ),
                                    )
                                }
                            }
                        }
                    } else {
                        null
                    },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.recipe_steps_header),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                recipe.steps.forEach { step ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            // Sabit `size` değil en küçük ölçü (issue #15): %200 yazı
                            // ölçeğinde 34dp'lik kareye sığmayan basamak sessizce
                            // kırpılıyordu. Alt sınır normal ölçekteki kareyi aynen
                            // korur, büyük ölçekte rozet basamağa göre büyür.
                            modifier = Modifier
                                .defaultMinSize(minWidth = 34.dp, minHeight = 34.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = step.order.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                        Text(
                            text = step.text,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 4.dp),
                        )
                    }
                }
            }

            if (allergenEvaluation.warnings.isNotEmpty()) {
                NoteCard(
                    title = stringResource(R.string.recipe_allergen_header),
                    lines = allergenEvaluation.warnings,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    leadingIcon = Icons.Filled.Warning,
                    modifier = Modifier.testTag("recipe_allergen_section"),
                )
            }
            if (allergenEvaluation.unmatchedAllergens.isNotEmpty()) {
                // Kullanıcının güncel alerjen listesinde eşleşme üretmeyen girdiler
                // için manuel kontrol hatırlatılır (issue #233, ADR-0024): başka bir
                // alerjen için uyarı olsa bile kalan alerjenler sessiz bırakılmaz.
                // Eşleşmeli tehlike kartından yalnızca arka plan rengiyle değil
                // ayrı başlık metni ve bilgi ikonuyla da ayrışır.
                val reminderText = stringResource(
                    R.string.recipe_allergen_check_reminder,
                    allergenEvaluation.unmatchedAllergens.joinToString(", "),
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(
                            if (allergenEvaluation.warnings.isEmpty()) {
                                "recipe_allergen_section"
                            } else {
                                "recipe_allergen_reminder"
                            },
                        ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.recipe_allergen_reminder_header),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        Text(
                            text = reminderText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            if (recipe.safetyNotes.isNotEmpty()) {
                NoteCard(
                    title = stringResource(R.string.recipe_safety_header),
                    lines = recipe.safetyNotes,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    titleColor = MaterialTheme.colorScheme.onSurface,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    leadingIcon = Icons.Filled.Info,
                )
            }

            // Ürün güvenliği metni (issue #10): backend yanıtından bağımsız, her tarifte
            // koşulsuz görünür — hiçbir kod yolu bu uyarıyı düşüremez.
            NoteCard(
                title = stringResource(R.string.recipe_disclaimer_header),
                lines = listOf(stringResource(R.string.recipe_disclaimer_text)),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                titleColor = MaterialTheme.colorScheme.onSurface,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("recipe_disclaimer"),
            )
        }
    }
}

private val HERO_HEIGHT_DEFAULT = 240.dp
private val HERO_HEIGHT_COMPACT = 156.dp
private val HERO_PLATE_SIZE_DEFAULT = 184.dp
private val HERO_PLATE_SIZE_COMPACT = 108.dp
private val HERO_SHEET_CORNER_RADIUS = 28.dp
private val HERO_SHEET_OVERLAP = 28.dp
private const val COMPACT_HERO_FONT_SCALE = 1.5f
private const val COMPACT_HERO_MAX_SCREEN_HEIGHT_DP = 600

/** Mutfak rozeti: sıcak ikincil vurgu (`secondaryContainer` / `onSecondaryContainer`). */
@Composable
private fun CuisineChip(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** Diyet tercihi rozeti: tek vurgu ilkesiyle `primaryContainer` / `onPrimaryContainer`. */
@Composable
private fun DietChip(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/**
 * Üç sütunlu tarif özet kartı: porsiyon sayısı, toplam süre ve eldeki/toplam
 * malzeme oranı; sütunlar arasında `outlineVariant` ayraç bulunur (issue #241).
 */
@Composable
private fun RecipeSummaryCard(recipe: Recipe) {
    val usedCount = recipe.usedIngredients.size
    val totalCount = usedCount + recipe.missingIngredients.size
    BrandCard(
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recipe_summary_card"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SummaryMetricColumn(
                value = recipe.servings.toString(),
                label = pluralStringResource(
                    R.plurals.recipe_summary_servings_label,
                    recipe.servings,
                ),
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                },
                modifier = Modifier.weight(1f),
            )
            SummaryVerticalDivider()
            SummaryMetricColumn(
                value = pluralStringResource(
                    R.plurals.recipe_summary_time_value,
                    recipe.totalTimeMinutes,
                    recipe.totalTimeMinutes,
                ),
                label = stringResource(R.string.recipe_summary_time_label),
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_notification_timer),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                },
                modifier = Modifier.weight(1f),
            )
            SummaryVerticalDivider()
            SummaryMetricColumn(
                value = stringResource(
                    R.string.recipe_summary_ingredients_value,
                    usedCount,
                    totalCount,
                ),
                label = stringResource(R.string.recipe_summary_ingredients_label),
                contentDescription = stringResource(
                    R.string.recipe_summary_ingredients_content_desc,
                    usedCount,
                    totalCount,
                ),
                icon = {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SummaryMetricColumn(
    value: String,
    label: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val semanticsModifier = if (contentDescription != null) {
        Modifier.clearAndSetSemantics {
            this.contentDescription = contentDescription
        }
    } else {
        Modifier.semantics(mergeDescendants = true) { }
    }
    Column(
        modifier = modifier
            .padding(horizontal = 2.dp)
            .then(semanticsModifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        icon()
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SummaryVerticalDivider() {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .width(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

/** Eldeki/eksik malzeme bölümü: yuvarlak durum rozetli marka kartı. */
@Composable
private fun IngredientSection(
    title: String,
    ingredients: List<RecipeIngredient>,
    badgeContainerColor: Color,
    badgeContentColor: Color,
    badgeIcon: ImageVector,
    stackQuantity: Boolean,
    footer: (@Composable () -> Unit)? = null,
) {
    BrandCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            ingredients.forEach { ingredient ->
                IngredientRow(
                    ingredient = ingredient,
                    badgeContainerColor = badgeContainerColor,
                    badgeContentColor = badgeContentColor,
                    badgeIcon = badgeIcon,
                    stackQuantity = stackQuantity,
                )
            }
            footer?.invoke()
        }
    }
}

@Composable
private fun IngredientRow(
    ingredient: RecipeIngredient,
    badgeContainerColor: Color,
    badgeContentColor: Color,
    badgeIcon: ImageVector,
    stackQuantity: Boolean,
) {
    val quantityText = ingredientQuantityLabel(ingredient)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .background(badgeContainerColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = badgeIcon,
                contentDescription = null,
                tint = badgeContentColor,
                modifier = Modifier.size(16.dp),
            )
        }
        if (stackQuantity && quantityText != null) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ingredient.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = quantityText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Text(
                text = ingredient.name,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (quantityText != null) {
                Text(
                    text = quantityText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Alerjen/güvenlik/feragat notları için tonlu bilgi kartı. */
@Composable
private fun NoteCard(
    title: String,
    lines: List<String>,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    titleColor: Color = contentColor,
    leadingIcon: ImageVector? = null,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = titleColor,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = titleColor,
                    modifier = Modifier.semantics { heading() },
                )
                lines.forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun ingredientQuantityLabel(ingredient: RecipeIngredient): String? =
    ingredient.quantity?.let { quantity ->
        val unitPart = ingredient.unit?.let { " " + stringResource(it.toLabelRes()) }.orEmpty()
        "${formatQuantity(quantity)}$unitPart"
    }
