package com.fridgewizard.app.presentation.common

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeIngredient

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
        userNote: String? = null,
        userNoteHeader: String? = null,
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
        // Kişisel not yalnız açıkça istendiğinde ve boş değilse eklenir;
        // aksi halde başlık ve ayraç satırları hiç üretilmez (issue #202).
        val cleanNote = userNote?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanNote != null) {
            appendLine()
            appendLine()
            if (!userNoteHeader.isNullOrBlank()) {
                appendLine(userNoteHeader)
            }
            append(cleanNote)
        }
        if (!footer.isNullOrBlank()) {
            appendLine()
            appendLine()
            append(footer)
        }
    }
}

/**
 * Kişisel notu paylaşım onayına göre süzer (issue #202).
 *
 * Varsayılan olarak kapalı olan onay açılmadıkça ya da not boşluktan
 * ibaretse `null` döner; böylece kişisel not kazara paylaşıma girmez.
 */
fun shareableNote(note: String?, includeNote: Boolean): String? =
    if (includeNote) note?.takeIf { it.isNotBlank() } else null

/** Görünen tarifle birebir aynı yerelleştirilmiş paylaşım metnini üretir. */
@Composable
fun rememberRecipeShareText(
    recipe: Recipe,
    title: String? = null,
    userNote: String? = null,
): String {
    val resolvedTitle = title?.takeIf { it.isNotBlank() } ?: recipe.title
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
    val noteHeader = stringResource(R.string.saved_user_note_header)
    val footer = stringResource(R.string.share_footer)
    return remember(recipe, resolvedTitle, userNote, noteHeader, infoLine, sections, footer) {
        RecipeShareText.build(
            title = resolvedTitle,
            infoLine = infoLine,
            description = recipe.description,
            sections = sections,
            footer = footer,
            userNote = userNote,
            userNoteHeader = noteHeader,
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
