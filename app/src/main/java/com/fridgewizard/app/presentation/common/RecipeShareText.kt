package com.fridgewizard.app.presentation.common

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.fridgewizard.app.R
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeIngredient

/** Paylaşım metninin bir bölümü; boş satır listesi bölümü tamamen gizler. */
data class ShareSection(val header: String, val lines: List<String>)

/**
 * Tarifi düz metin olarak dışa aktarır (Faz 6b F5). Birleştirme kuralları
 * saf ve test edilebilirdir; yerelleştirilmiş başlık/etiketler çağıran
 * composable tarafından çözülür.
 */
object RecipeShareText {

    fun build(
        title: String,
        infoLine: String,
        description: String?,
        sections: List<ShareSection>,
        footer: String?,
    ): String = buildString {
        appendLine(title)
        append(infoLine)
        if (!description.isNullOrBlank()) {
            appendLine()
            appendLine()
            append(description.trim())
        }
        sections.filter { it.lines.isNotEmpty() }.forEach { section ->
            appendLine()
            appendLine()
            appendLine(section.header)
            append(section.lines.joinToString(separator = "\n"))
        }
        if (!footer.isNullOrBlank()) {
            appendLine()
            appendLine()
            append(footer)
        }
    }
}

/** Görünen tarifle birebir aynı yerelleştirilmiş paylaşım metnini üretir. */
@Composable
fun rememberRecipeShareText(recipe: Recipe): String {
    val infoLine = stringResource(R.string.recipe_servings, recipe.servings) +
        " · " + stringResource(R.string.recipe_total_time, recipe.totalTimeMinutes)
    val sections = listOf(
        ShareSection(
            header = stringResource(R.string.recipe_used_ingredients_header),
            lines = recipe.usedIngredients.map { "• " + shareIngredientLine(it) },
        ),
        ShareSection(
            header = stringResource(R.string.recipe_missing_ingredients_header),
            lines = recipe.missingIngredients.map { "• " + shareIngredientLine(it) },
        ),
        ShareSection(
            header = stringResource(R.string.recipe_steps_header),
            lines = recipe.steps.map { "${it.order}. ${it.text}" },
        ),
        ShareSection(
            header = stringResource(R.string.recipe_allergen_header),
            lines = recipe.allergenWarnings.map { "• $it" },
        ),
        ShareSection(
            header = stringResource(R.string.recipe_safety_header),
            lines = recipe.safetyNotes.map { "• $it" },
        ),
    )
    val footer = stringResource(R.string.share_footer)
    return remember(recipe, infoLine, sections, footer) {
        RecipeShareText.build(
            title = recipe.title,
            infoLine = infoLine,
            description = recipe.description,
            sections = sections,
            footer = footer,
        )
    }
}

@Composable
private fun shareIngredientLine(ingredient: RecipeIngredient): String {
    val quantityPart = ingredient.quantity?.let { quantity ->
        val unitPart = ingredient.unit?.let { " " + stringResource(it.toLabelRes()) }.orEmpty()
        " — ${formatQuantity(quantity)}$unitPart"
    }.orEmpty()
    return "${ingredient.name}$quantityPart"
}

/** Sistem paylaşım sayfasını açar; kullanıcı hedef uygulamayı kendisi seçer. */
fun shareRecipeText(context: Context, subject: String, text: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(sendIntent, null))
}
