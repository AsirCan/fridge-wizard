package com.fridgewizard.app.presentation.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.R
import com.fridgewizard.app.core.common.SearchText

/**
 * Gruplandırılmış öğeler içeren aranabilir [ModalBottomSheet].
 *
 * Diyet tercihleri ve mutfak seçimi gibi uzun listelerde kullanılır.
 * Arama, [SearchText] ile Türkçe İ/i uyumlu ve aksana duyarsız çalışır.
 *
 * @param title Sayfa başlığı.
 * @param groups Kategori/bölge bazlı gruplandırılmış öğeler.
 * @param selectedItems Seçili öğelerin kanonik id kümesi.
 * @param singleSelect `true` ise önceki seçim kaldırılıp yalnız tıklanan seçilir.
 * @param labelResolver Kanonik id'yi yerelleştirilmiş metne çözer.
 * @param groupLabelResolver Grup anahtarını yerelleştirilmiş başlığa çözer.
 * @param onItemToggle Öğeye tıklanınca çağrılır; toggle mantığı çağırana aittir.
 * @param onDismiss Sayfa kapatılınca çağrılır.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchablePickerSheet(
    title: String,
    groups: List<PickerGroup>,
    selectedItems: Set<String>,
    singleSelect: Boolean = false,
    labelResolver: @Composable (String) -> String,
    groupLabelResolver: @Composable (String) -> String,
    onItemToggle: (String) -> Unit,
    onDismiss: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets.navigationBars },
        modifier = Modifier.testTag("searchable_picker_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text(stringResource(R.string.settings_picker_search_hint)) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("picker_search_field"),
            )
        }

        // Grupları filtrele: arama sorgusu varsa, sorguyla eşleşen öğeleri tut.
        val filteredGroups = if (searchQuery.isBlank()) {
            groups
        } else {
            groups.mapNotNull { group ->
                val filtered = group.items.filter { item ->
                    SearchText.matches(item, searchQuery)
                }
                if (filtered.isNotEmpty()) group.copy(items = filtered) else null
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            filteredGroups.forEach { group ->
                item(key = "header_${group.groupKey}") {
                    Text(
                        text = groupLabelResolver(group.groupKey),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                }
                item(key = "chips_${group.groupKey}") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        group.items.forEach { item ->
                            val selected = item in selectedItems
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (singleSelect) {
                                        // Tekli seçim: tekrar tıklanırsa kaldır, yoksa değiştir.
                                        onItemToggle(item)
                                    } else {
                                        onItemToggle(item)
                                    }
                                },
                                label = { Text(text = labelResolver(item)) },
                                modifier = Modifier.testTag("picker_chip_$item"),
                            )
                        }
                    }
                }
            }

            // Alt boşluk
            item { /* spacer for bottom inset */ }
        }
    }
}

/**
 * Aranabilir picker'daki bir grup.
 * @param groupKey Grup anahtarı — [groupLabelResolver] ile çözülür.
 * @param items Bu gruptaki öğelerin kanonik id listesi.
 */
data class PickerGroup(
    val groupKey: String,
    val items: List<String>,
)
