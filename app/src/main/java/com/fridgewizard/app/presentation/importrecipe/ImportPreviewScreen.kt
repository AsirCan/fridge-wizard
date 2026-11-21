package com.fridgewizard.app.presentation.importrecipe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.common.toLabelRes
import com.fridgewizard.app.presentation.common.toMessageRes

/**
 * Bağlantıdan tarif içe aktarma önizlemesi (issue #150, ADR-0023).
 *
 * Ekranın omurgası ADR-0023'ün kararı: sunucu malzemeleri **ham dize**
 * döndürüyor, kanonik birime çevirme burada yapılıyor ve kullanıcı burada
 * düzeltiyor. Bu yüzden her malzeme satırı **düzenlenebilir bir metin alanı**
 * ve altında ayrıştırmanın ne anladığı yazıyor — ikisi birden görünmezse
 * kullanıcı neyi düzelteceğini bilemez.
 */
@Composable
fun ImportPreviewScreen(
    onNavigateBack: () -> Unit,
    viewModel: ImportPreviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val saveFailedMessage = stringResource(R.string.import_save_failed_snackbar)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ImportPreviewEffect.Saved -> onNavigateBack()
                // Ekran kapanmıyor: kullanıcının düzelttiği satırlar durumda
                // duruyor ve yazma hatası çoğu zaman geçici.
                ImportPreviewEffect.SaveFailed -> snackbarHostState.showSnackbar(saveFailedMessage)
            }
        }
    }

    ImportPreviewContent(
        state = state,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState,
    )
}

/** Ekranın durumsuz gövdesi (issue #14): ekran görüntüsü kapısı bunu çiziyor. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportPreviewContent(
    state: ImportPreviewUiState,
    onAction: (ImportPreviewAction) -> Unit,
    onNavigateBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.title_import_recipe)) },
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
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.showSharedWithoutUrlNotice) {
                Text(
                    text = stringResource(R.string.import_shared_without_url_notice),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag("import_shared_without_url_notice"),
                )
            }

            OutlinedTextField(
                value = state.url,
                onValueChange = { onAction(ImportPreviewAction.UrlChanged(it)) },
                label = { Text(text = stringResource(R.string.import_url_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_url_field"),
            )

            Button(
                onClick = { onAction(ImportPreviewAction.ImportClicked) },
                enabled = state.canImport,
                modifier = Modifier.testTag("import_button"),
            ) {
                Text(text = stringResource(R.string.import_action))
            }

            if (state.isImporting) {
                CircularProgressIndicator(modifier = Modifier.testTag("import_progress"))
            }

            state.error?.let { error ->
                Text(
                    text = stringResource(error.toMessageRes()),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("import_error"),
                )
            }

            state.recipe?.let { recipe ->
                ImportedRecipeHeader(state = state)

                if (state.allergenWarnings.isNotEmpty()) {
                    ImportAllergenWarningCard(warnings = state.allergenWarnings)
                }
                if (state.reminderAllergens.isNotEmpty()) {
                    ImportAllergenReminderCard(allergens = state.reminderAllergens)
                }

                // Düzeltme çağrısı listenin **üstünde**: altta olsaydı uzun bir
                // malzeme listesinde hiç görülmezdi ve kullanıcı, anlaşılmamış
                // satırları fark etmeden kaydederdi.
                if (state.reviewCount > 0) {
                    Text(
                        text = stringResource(R.string.import_review_hint, state.reviewCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.testTag("import_review_hint"),
                    )
                }

                Text(
                    text = stringResource(R.string.import_ingredients_header),
                    style = MaterialTheme.typography.titleMedium,
                )
                state.ingredientLines.forEachIndexed { index, line ->
                    IngredientLineRow(
                        index = index,
                        line = line,
                        onAction = onAction,
                    )
                }

                if (recipe.steps.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.import_steps_header),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    recipe.steps.forEachIndexed { index, step ->
                        Text(
                            text = "${index + 1}. $step",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                Button(
                    onClick = { onAction(ImportPreviewAction.SaveClicked) },
                    enabled = state.canSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_save_button"),
                ) {
                    Text(text = stringResource(R.string.import_save_action))
                }
            }
        }
    }
}

@Composable
private fun ImportedRecipeHeader(state: ImportPreviewUiState) {
    val recipe = state.recipe ?: return
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = recipe.title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.testTag("import_title"),
            )
            recipe.description?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium)
            }
            // Kaynak adresi görünür: kullanıcı neyi kaydettiğini ve nereden
            // geldiğini bilmeli. Tek satıra sığmayan adres kesiliyor —
            // sarmalayarak kartı ele geçirmesindense.
            Text(
                text = recipe.sourceUrl,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("import_source_url"),
            )
        }
    }
}

/** İçe aktarılan tarifte kullanıcının alerjenleriyle eşleşen deterministik uyarı kartı (issue #233). */
@Composable
private fun ImportAllergenWarningCard(warnings: List<String>) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("import_allergen_warnings"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.recipe_allergen_header),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.semantics { heading() },
            )
            warnings.forEach { warning ->
                Text(
                    text = warning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

/** İçe aktarılan tarifte eşleşmeyen kullanıcı alerjenleri için manuel kontrol hatırlatması (issue #233). */
@Composable
private fun ImportAllergenReminderCard(
    allergens: List<String>,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("import_allergen_reminder"),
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
                text = stringResource(
                    R.string.recipe_allergen_check_reminder,
                    allergens.joinToString(", "),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/**
 * Tek malzeme satırı: düzenlenebilir ham metin + ayrıştırmanın anladığı.
 *
 * Anlaşılamayan satırda özet yerine bir uyarı yazıyor. Sessizce boş bırakmak,
 * kullanıcıya "her şey yolunda" demek olurdu.
 */
@Composable
private fun IngredientLineRow(
    index: Int,
    line: EditableIngredientLine,
    onAction: (ImportPreviewAction) -> Unit,
) {
    val includeDescription = stringResource(R.string.import_line_include_content_desc, line.raw)
    val fieldDescription = stringResource(R.string.import_line_field_content_desc, index + 1)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Onay kutusunun etiketi **satırın kendi metni**. Etiketsiz bırakılsaydı
        // TalkBack her satırda aynı "onay kutusu"nu okurdu ve dört malzemelik
        // bir listede hangisinin kapatıldığı ekranı göremeyen kullanıcı için
        // ayırt edilemez olurdu (issue #15 kapısının bulgusu).
        //
        // Ham satır kullanılıyor, ayrıştırmanın özeti değil: kullanıcı listede
        // yazdığı metni arıyor.
        Checkbox(
            checked = line.isIncluded,
            onCheckedChange = { onAction(ImportPreviewAction.LineToggled(index)) },
            modifier = Modifier
                .semantics {
                    contentDescription = includeDescription
                }
                .testTag("import_line_toggle_$index"),
        )
        Column(modifier = Modifier.fillMaxWidth()) {
            // Etiket `contentDescription` olarak veriliyor, görünür `label`
            // olarak değil: her satırda görünür bir etiket, dört malzemelik bir
            // listede ekranın yarısını yer kaplardı ve gören kullanıcı zaten
            // "Malzemeler" başlığından bağlamı biliyor.
            //
            // Etiketin **olması** ise şart. Etiketsizken TalkBack yalnız içeriği
            // okuyordu — "3 adet kabak, düzenleme kutusu" — ve metnin
            // düzeltilebilir bir malzeme satırı olduğunu hiç söylemiyordu.
            // Sıra numarası da bilerek: ekranı göremeyen kullanıcı listenin
            // neresinde olduğunu başka türlü bilemez (issue #15).
            OutlinedTextField(
                value = line.raw,
                onValueChange = { onAction(ImportPreviewAction.LineEdited(index, it)) },
                enabled = line.isIncluded,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = fieldDescription }
                    .testTag("import_line_field_$index"),
            )
            Text(
                // Birim `canonical` ile değil `toLabelRes()` ile yazılıyor:
                // `canonical` tel biçiminin İngilizce kodu ("tbsp", "piece")
                // ve Türkçe ekranda "Anlaşılan: 3 piece kabak" çıkıyordu —
                // uygulamanın geri kalanı aynı birimi "adet" diye yazarken.
                // Altın ekran görüntüsünde görüldü (issue #150 kabul ölçütü:
                // hard-coded metin içermez).
                text = if (line.parsed.needsReview) {
                    stringResource(R.string.import_line_not_understood)
                } else {
                    stringResource(
                        R.string.import_line_understood,
                        formatQuantity(line.parsed.quantity),
                        line.parsed.unit?.let { stringResource(it.toLabelRes()) }.orEmpty(),
                        line.parsed.name,
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (line.parsed.needsReview) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.testTag("import_line_summary_$index"),
            )
        }
    }
}

/** Tam sayı miktarlarda ondalık gösterilmez: "2 cup", "2.0 cup" değil. */
private fun formatQuantity(quantity: Double?): String = when {
    quantity == null -> ""
    quantity == quantity.toLong().toDouble() -> quantity.toLong().toString()
    else -> "%.2f".format(quantity).trimEnd('0').trimEnd('.', ',')
}
