package com.fridgewizard.app.presentation.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.RecipePersonalization

/**
 * Sahiplenme alanlarının uzunluk ve görünüm sınırları (issue #202).
 *
 * Değerler arayüz ve depolama dengesi için sabitlenmiştir; değişmeden önce
 * liste kartı yerleşimi ve süreç ölümü Bundle bütçesi gözetilmelidir.
 */
object SaveRecipeLimits {
    /**
     * Özel başlık karakter üst sınırı: uygulama genelindeki ad sınırıyla (80)
     * uyumludur; liste kartında favori/sil düğmelerini sıkıştırmayı ve SQLite
     * arama dizinine sınırsız metin yazılmasını önler.
     */
    const val MAX_TITLE_LENGTH = 80

    /**
     * Kişisel not karakter üst sınırı: mutfak ipuçları (tuz, süre, değişiklik)
     * için bol alan bırakırken yapıştırılan dev metinlerin `rememberSaveable`
     * Bundle'ını ve Room satırlarını şişirmesini engeller.
     */
    const val MAX_NOTE_LENGTH = 500

    /**
     * Çok satırlı not alanının azami görünür satır sayısı: alt sayfanın kısa
     * ekranlarda ve %200 yazı ölçeğinde eylem düğmelerini itmeden sığmasını
     * sağlar; daha uzun notlar alan içinde dikey kayar.
     */
    const val NOTE_MAX_LINES = 4
}

/**
 * Kaydetme anında tarife kişisel ad ve/veya not eklemek için alt sayfa (issue #202).
 *
 * İki alan da isteğe bağlıdır; birincil düğme her zaman etkindir.
 * "Adı değiştirmeden kaydet" seçildiğinde yazılanlar yok sayılıp `personalization = null`
 * ile kaydedilir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveRecipeSheet(
    onSave: (RecipePersonalization?) -> Unit,
    onDismiss: () -> Unit,
    initialTitle: String = "",
    initialNote: String = "",
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
) {
    var title by rememberSaveable { mutableStateOf(initialTitle.take(SaveRecipeLimits.MAX_TITLE_LENGTH)) }
    var note by rememberSaveable { mutableStateOf(initialNote.take(SaveRecipeLimits.MAX_NOTE_LENGTH)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets.navigationBars },
    ) {
        SaveRecipeSheetContent(
            title = title,
            note = note,
            onTitleChange = { title = it },
            onNoteChange = { note = it },
            onConfirm = { onSave(buildPersonalization(title, note)) },
            onSkip = { onSave(null) },
        )
    }
}

/**
 * Sahiplenme alt sayfasının durumsuz içeriği.
 *
 * [ModalBottomSheet] olmadan ekran görüntüsü ve erişilebilirlik kapılarında
 * doğrudan çizilebilmesi için ayrı tutulur.
 */
@Composable
fun SaveRecipeSheetContent(
    title: String,
    note: String,
    onTitleChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp)
            .testTag("save_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.save_sheet_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        Text(
            text = stringResource(R.string.save_sheet_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = title,
            onValueChange = { onTitleChange(it.take(SaveRecipeLimits.MAX_TITLE_LENGTH)) },
            label = { Text(stringResource(R.string.save_sheet_title_label)) },
            placeholder = { Text(stringResource(R.string.save_sheet_title_placeholder)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("save_sheet_title_field"),
        )
        OutlinedTextField(
            value = note,
            onValueChange = { onNoteChange(it.take(SaveRecipeLimits.MAX_NOTE_LENGTH)) },
            label = { Text(stringResource(R.string.save_sheet_note_label)) },
            placeholder = { Text(stringResource(R.string.save_sheet_note_placeholder)) },
            singleLine = false,
            minLines = 2,
            maxLines = SaveRecipeLimits.NOTE_MAX_LINES,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("save_sheet_note_field"),
        )
        Button(
            onClick = onConfirm,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("save_sheet_confirm"),
        ) {
            Text(text = stringResource(R.string.save_sheet_confirm))
        }
        TextButton(
            onClick = onSkip,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .heightIn(min = 48.dp)
                .testTag("save_sheet_skip"),
        ) {
            Text(text = stringResource(R.string.save_sheet_skip))
        }
    }
}

/**
 * Form alanlarını [RecipePersonalization]'a çevirir; iki alan da boşluktan
 * ibaretse `null` döner ki boş metin sahiplenme sayılmasın.
 */
internal fun buildPersonalization(title: String, note: String): RecipePersonalization? {
    val cleanTitle = title.trim().takeIf { it.isNotEmpty() }
    val cleanNote = note.trim().takeIf { it.isNotEmpty() }
    return if (cleanTitle == null && cleanNote == null) {
        null
    } else {
        RecipePersonalization(userTitle = cleanTitle, userNote = cleanNote)
    }
}
