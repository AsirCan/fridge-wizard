package com.fridgewizard.app.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeIngredient

/**
 * Tarifin tam içeriğini gösteren paylaşılan bileşen; hem üretim
 * sonucu hem kayıtlı tarif detayı ekranlarında kullanılır (Faz 5b).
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
 * @param onStartCooking verilirse rozetlerin hemen altına "Pişirmeye başla"
 *   düğmesi çizilir (issue #149). Varsayılan `null`, çünkü bileşen tarifi
 *   yalnız **göstermek** için de kullanılıyor (paylaşım metni denetimi,
 *   erişilebilirlik kapısının renk kuralı); oralarda eylemi olmayan bir düğme
 *   yanıltıcı olurdu. Düğmenin tek yerde olması bilinçli: üç detay ekranı da
 *   aynı bileşeni çiziyor, üç kopya zamanla ayrışırdı.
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
) {
    val locales = LocalConfiguration.current.locales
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("recipe_content"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = title, style = MaterialTheme.typography.headlineSmall)
            headerBadge?.invoke()
            Text(
                text = recipe.description,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // `FlowRow`, `Row` değil (issue #15): rozetler ağırlıksızdır ve düz
            // bir satırda hepsi kendi doğal genişliğini ister. %200 yazı
            // ölçeğinde üç rozet 411dp'ye sığmıyordu; satır onları sıkıştırıp
            // "Porsiyon" ve "Türk" kelimelerini harf harf sarıyordu. Sarma
            // sığmayanı alt satıra taşır, kimseyi ezmez.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoChip(text = stringResource(R.string.recipe_servings, recipe.servings))
                InfoChip(text = stringResource(R.string.recipe_total_time, recipe.totalTimeMinutes))
                // Mutfak rozeti (issue #23): tercih/ürün mutfağı yerelleştirilmiş gösterilir.
                if (recipe.cuisine.isNotBlank()) {
                    InfoChip(
                        text = cuisineLabel(recipe.cuisine),
                        modifier = Modifier.testTag("recipe_cuisine_badge"),
                    )
                }
            }
            if (recipe.dietTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    recipe.dietTags.forEach { tag -> DietChip(text = dietTagLabel(tag)) }
                }
            }
        }

        personalNoteSection?.invoke()

        // Pişirme moduna giriş (issue #149) **malzemelerden önce**: mutfağa
        // geçen kullanıcı tarifi baştan sona okumak zorunda kalmadan, tek
        // dokunuşla adım adım moda girebilmeli.
        if (onStartCooking != null) {
            Button(
                onClick = onStartCooking,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("start_cooking_button"),
            ) {
                Text(text = stringResource(R.string.cooking_start_button))
            }
        }

        if (recipe.usedIngredients.isNotEmpty()) {
            IngredientSection(
                title = stringResource(R.string.recipe_used_ingredients_header),
                ingredients = recipe.usedIngredients,
                bulletColor = MaterialTheme.colorScheme.primary,
            )
        }

        if (recipe.missingIngredients.isNotEmpty()) {
            IngredientSection(
                title = stringResource(R.string.recipe_missing_ingredients_header),
                ingredients = recipe.missingIngredients,
                bulletColor = MaterialTheme.colorScheme.secondary,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.recipe_steps_header),
                style = MaterialTheme.typography.titleMedium,
            )
            recipe.steps.forEach { step ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        // Sabit `size` değil en küçük ölçü (issue #15): %200 yazı
                        // ölçeğinde 28dp'lik daireye sığmayan basamak sessizce
                        // kırpılıyordu. Alt sınır normal ölçekteki daireyi aynen
                        // korur, büyük ölçekte rozet basamağa göre büyür.
                        modifier = Modifier
                            .defaultMinSize(minWidth = 28.dp, minHeight = 28.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = step.order.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(
                        text = step.text,
                        style = MaterialTheme.typography.bodyMedium,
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
                shape = MaterialTheme.shapes.medium,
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
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Ürün güvenliği metni (issue #10): backend yanıtından bağımsız, her tarifte
        // koşulsuz görünür — hiçbir kod yolu bu uyarıyı düşüremez.
        NoteCard(
            title = stringResource(R.string.recipe_disclaimer_header),
            lines = listOf(stringResource(R.string.recipe_disclaimer_text)),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("recipe_disclaimer"),
        )
    }
}

/** Uygulanan diyet tercihi rozeti (üçüncül renk — "sihirbaz" vurgusu). */
@Composable
private fun DietChip(text: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** Porsiyon/süre gibi kısa bilgiler için yumuşak rozet. */
@Composable
private fun InfoChip(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.small,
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

/** Eldeki/eksik malzeme bölümü: renk kodlu madde işaretli kart. */
@Composable
private fun IngredientSection(
    title: String,
    ingredients: List<RecipeIngredient>,
    bulletColor: Color,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            ingredients.forEach { ingredient ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(bulletColor, CircleShape),
                    )
                    Text(
                        text = ingredientLabel(ingredient),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

/** Alerjen/güvenlik notları için tonlu bilgi kartı. */
@Composable
private fun NoteCard(
    title: String,
    lines: List<String>,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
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

@Composable
private fun ingredientLabel(ingredient: RecipeIngredient): String {
    val quantityPart = ingredient.quantity?.let { quantity ->
        val unitPart = ingredient.unit?.let { " " + stringResource(it.toLabelRes()) }.orEmpty()
        " — ${formatQuantity(quantity)}$unitPart"
    }.orEmpty()
    return "${ingredient.name}$quantityPart"
}
