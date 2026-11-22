package com.fridgewizard.app.presentation.saved

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.RecipeHistoryEntry
import com.fridgewizard.app.core.model.SavedRecipe
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.presentation.common.BrandCard
import com.fridgewizard.app.presentation.common.EmptyState
import com.fridgewizard.app.presentation.common.EmptyStateAction
import com.fridgewizard.app.presentation.common.FavoriteToggleButton
import com.fridgewizard.app.presentation.common.ListSkeleton
import com.fridgewizard.app.presentation.common.RecipePlateImage
import com.fridgewizard.app.presentation.common.TabHeader
import com.fridgewizard.app.presentation.common.listItemMotion
import com.fridgewizard.app.presentation.common.recipePlateFor
import com.fridgewizard.app.presentation.common.rememberSkeletonVisible

/**
 * Kayıtlı sekmesi: kalıcı kayıtlar ile üretim geçmişi arasında segmentli
 * geçiş sunar (Faz 6b F2). Geçmiş girişleri salt okunur açılır; kaydetme
 * geçmiş detayında yapılır.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedRecipesScreen(
    onOpenRecipe: (String) -> Unit,
    onOpenHistoryRecipe: (String) -> Unit,
    onImportFromLink: () -> Unit,
    onNavigateToAccount: () -> Unit,
    onNavigateToIngredients: () -> Unit,
    viewModel: SavedRecipesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recipes = viewModel.pagedRecipes.collectAsLazyPagingItems()
    val savedRecipeIds by viewModel.savedRecipeIds
        .collectAsStateWithLifecycle(initialValue = emptySet())
    val snackbarHostState = remember { SnackbarHostState() }
    val deleteFailedMessage = stringResource(R.string.saved_delete_failed_snackbar)
    val clearHistoryFailedMessage = stringResource(R.string.history_clear_failed_snackbar)
    val favoriteFailedMessage = stringResource(R.string.saved_favorite_failed_snackbar)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                SavedRecipesEffect.DeleteFailed -> snackbarHostState.showSnackbar(deleteFailedMessage)
                SavedRecipesEffect.ClearHistoryFailed -> snackbarHostState.showSnackbar(clearHistoryFailedMessage)
                SavedRecipesEffect.FavoriteFailed -> snackbarHostState.showSnackbar(favoriteFailedMessage)
                SavedRecipesEffect.OpenAccount -> onNavigateToAccount()
            }
        }
    }

    SavedRecipesContent(
        state = state,
        recipes = recipes,
        savedRecipeIds = savedRecipeIds,
        onAction = viewModel::onAction,
        onOpenRecipe = onOpenRecipe,
        onOpenHistoryRecipe = onOpenHistoryRecipe,
        onImportFromLink = onImportFromLink,
        onNavigateToIngredients = onNavigateToIngredients,
        snackbarHostState = snackbarHostState,
    )
}

/**
 * Ekranın durumsuz gövdesi (issue #14).
 *
 * Sayfalanan liste dışarıdan verilir; ekran görüntüsü testleri
 * `PagingData.from(...)` ile sabit bir sayfa geçirerek Room'suz çizer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavedRecipesContent(
    state: SavedRecipesUiState,
    recipes: LazyPagingItems<SavedRecipe>,
    onAction: (SavedRecipesAction) -> Unit,
    onOpenRecipe: (String) -> Unit,
    onOpenHistoryRecipe: (String) -> Unit,
    // Geçmişte kalıcı kaydı bulunan tariflerin silinme rozetini gizlemek için
    // (issue #203). Varsayılan boş küme: eski çağıranlar davranış değiştirmez.
    savedRecipeIds: Set<String> = emptySet(),
    // Varsayılanı **yalnız gövdede** var: çağıranları ekran görüntüsü,
    // erişilebilirlik ve yerleşim kapıları ve hiçbiri gezinmeyi denemiyor.
    // Durumlu `SavedRecipesScreen`'de varsayılan yok — orada unutulan bir
    // bağlantı, düğmeyi sessizce ölü bırakırdı.
    onImportFromLink: () -> Unit = {},
    onNavigateToIngredients: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    // #104 kapısı kapalıyken yedekleme yüzeyi hiç oluşturulmaz (yalnız gizlenmez).
    if (state.isCloudBackupEnabled && state.showBackupFramingSheet) {
        CloudBackupFramingBottomSheet(
            summary = state.backupSummary,
            onBackup = { onAction(SavedRecipesAction.AcceptBackupFraming) },
            onDismiss = { onAction(SavedRecipesAction.DismissBackupFraming) },
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // `Row` değil `FlowRow`: %200 yazı ölçeğinde başlık ile düğme tek
            // satıra sığmıyor ve sığmayan düğme alt satıra inmeli
            // (Alışveriş sekmesinde ölçülen aynı davranış, issue #14).
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                TabHeader(
                    emoji = stringResource(R.string.saved_header_emoji),
                    title = stringResource(R.string.title_saved_recipes),
                )
                // Giriş noktası Kayıtlı sekmesinde, çünkü içe aktarmanın
                // varış yeri burası: kullanıcı tarifi kaydettiğinde onu bu
                // listede arayacak. Bölüm ayrımına bakmadan her zaman
                // görünüyor — Geçmiş'teyken düğmenin kaybolması, kullanıcıya
                // içe aktarmanın o sekmeye ait bir yetenek olduğunu
                // düşündürürdü (issue #150).
                TextButton(
                    onClick = onImportFromLink,
                    modifier = Modifier
                        .padding(end = 20.dp, bottom = 8.dp)
                        .testTag("import_from_link_button"),
                ) {
                    Text(text = stringResource(R.string.title_import_recipe))
                }
            }

            val segmentColors = SegmentedButtonDefaults.colors(
                activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            ) {
                SegmentedButton(
                    selected = state.section == SavedSection.SAVED,
                    onClick = { onAction(SavedRecipesAction.SelectSection(SavedSection.SAVED)) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    colors = segmentColors,
                    modifier = Modifier.testTag("saved_section_saved"),
                ) {
                    Text(text = stringResource(R.string.saved_section_saved))
                }
                SegmentedButton(
                    selected = state.section == SavedSection.HISTORY,
                    onClick = { onAction(SavedRecipesAction.SelectSection(SavedSection.HISTORY)) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    colors = segmentColors,
                    modifier = Modifier.testTag("saved_section_history"),
                ) {
                    Text(text = stringResource(R.string.saved_section_history))
                }
            }

            when {
                state.isLoading -> LoadingContent(isVisible = rememberSkeletonVisible(true))
                state.section == SavedSection.SAVED -> SavedContent(
                    state = state,
                    recipes = recipes,
                    onOpenRecipe = onOpenRecipe,
                    onDelete = { onAction(SavedRecipesAction.Delete(it)) },
                    onSearchQueryChange = { onAction(SavedRecipesAction.UpdateSearchQuery(it)) },
                    onToggleFavoritesOnly = { onAction(SavedRecipesAction.ToggleFavoritesOnly) },
                    onToggleFavorite = { id, isFavorite ->
                        onAction(SavedRecipesAction.ToggleFavorite(id, isFavorite))
                    },
                    onNavigateToIngredients = onNavigateToIngredients,
                )
                else -> HistoryContent(
                    history = state.history,
                    savedRecipeIds = savedRecipeIds,
                    onOpenHistoryRecipe = onOpenHistoryRecipe,
                    onClearHistory = { onAction(SavedRecipesAction.ClearHistory) },
                    onNavigateToIngredients = onNavigateToIngredients,
                )
            }
        }
    }
}

/**
 * Kayıtlı liste iskeleti (issue #36). Room'dan gelen yükleme çoğu zaman bir
 * kareden kısa sürer; [isVisible] false iken hiçbir şey çizilmez, böylece
 * eski spinner'ın yanıp sönmesi ortadan kalkar.
 */
@Composable
private fun LoadingContent(isVisible: Boolean) {
    if (!isVisible) return
    ListSkeleton(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("loading_indicator"),
    )
}

@Composable
private fun SavedContent(
    state: SavedRecipesUiState,
    recipes: LazyPagingItems<SavedRecipe>,
    onOpenRecipe: (String) -> Unit,
    onDelete: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onToggleFavorite: (String, Boolean) -> Unit,
    onNavigateToIngredients: () -> Unit,
) {
    // "Hiç kayıt yok" ile "aramaya sonuç yok" ayrımı toplam sayaçtan yapılır:
    // liste pencerelendiği için `itemCount` yalnız filtrelenmiş sonucu bilir
    // (issue #34).
    if (state.savedCount == 0) {
        EmptyState(
            emoji = stringResource(R.string.saved_header_emoji),
            message = stringResource(R.string.saved_empty),
            messageTestTag = "saved_empty",
            action = EmptyStateAction(
                label = stringResource(R.string.saved_empty_cta),
                onClick = onNavigateToIngredients,
                testTag = "saved_empty_cta",
            ),
        )
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchQueryChange,
            singleLine = true,
            placeholder = { Text(text = stringResource(R.string.saved_search_hint)) },
            leadingIcon = {
                Icon(imageVector = Icons.Filled.Search, contentDescription = null)
            },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Clear,
                            contentDescription = stringResource(R.string.saved_search_clear_desc),
                        )
                    }
                }
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp)
                .testTag("saved_search_field"),
        )
        FilterChip(
            selected = state.favoritesOnly,
            onClick = onToggleFavoritesOnly,
            label = { Text(text = stringResource(R.string.saved_favorites_only)) },
            leadingIcon = {
                Icon(
                    imageVector = if (state.favoritesOnly) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = null,
                )
            },
            modifier = Modifier
                .padding(start = 20.dp, top = 4.dp)
                .testTag("saved_favorites_filter"),
        )
        val isRefreshing = recipes.loadState.refresh is LoadState.Loading
        if (recipes.itemCount == 0) {
            // İlk sayfa henüz gelmediyse "sonuç yok" demek erken olur.
            if (isRefreshing) {
                LoadingContent(isVisible = rememberSkeletonVisible(true))
            } else {
                EmptyState(
                    emoji = stringResource(R.string.saved_header_emoji),
                    message = stringResource(R.string.saved_no_results),
                    messageTestTag = "saved_no_results",
                )
            }
            return
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("saved_recipes_list"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                count = recipes.itemCount,
                key = recipes.itemKey { it.recipe.id },
            ) { index ->
                // Yer tutucu kapalı olduğu için null yalnız kısa bir yeniden
                // kullanım penceresinde görülebilir; kart o karede atlanır.
                val saved = recipes[index] ?: return@items
                SavedRecipeCard(
                    saved = saved,
                    onClick = { onOpenRecipe(saved.recipe.id) },
                    onToggleFavorite = { onToggleFavorite(saved.recipe.id, saved.isFavorite) },
                    onDelete = { onDelete(saved.recipe.id) },
                    modifier = listItemMotion(),
                )
            }

            // Sonraki sayfa yüklenirken ızgaranın altında tam genişlikli iskelet satırı.
            if (recipes.loadState.append is LoadState.Loading) {
                item(
                    key = "append_loading",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    ListSkeleton(
                        rowCount = 1,
                        modifier = Modifier.testTag("saved_append_loading"),
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryContent(
    history: List<RecipeHistoryEntry>,
    savedRecipeIds: Set<String>,
    onOpenHistoryRecipe: (String) -> Unit,
    onClearHistory: () -> Unit,
    onNavigateToIngredients: () -> Unit,
) {
    if (history.isEmpty()) {
        EmptyState(
            emoji = stringResource(R.string.history_empty_emoji),
            message = stringResource(R.string.history_empty),
            messageTestTag = "history_empty",
            action = EmptyStateAction(
                label = stringResource(R.string.history_empty_cta),
                onClick = onNavigateToIngredients,
                testTag = "history_empty_cta",
            ),
        )
        return
    }
    // Yıkıcı toplu silme onayı yalnızca UI katmanında tutulur (ADR-0014 Karar 2).
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    if (showClearHistoryDialog) {
        ClearHistoryConfirmationDialog(
            onConfirm = {
                showClearHistoryDialog = false
                onClearHistory()
            },
            onDismiss = { showClearHistoryDialog = false },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.history_note, RecipeHistoryRepository.MAX_ENTRIES),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { showClearHistoryDialog = true },
                // Ağırlıksız kalırsa nottan önce ölçülür ve büyük yazı
                // ölçeğinde satırı yutar (bkz. ShoppingListContent'teki aynı
                // hata). `fill = false`: normal ölçekte payından dar kalabilir.
                modifier = Modifier
                    .weight(1f, fill = false)
                    .testTag("history_clear_button"),
            ) {
                Text(text = stringResource(R.string.history_clear_button))
            }
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("history_list"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(history, key = { _, entry -> entry.recipe.id }) { index, entry ->
                // Kalıcı kaydı olan tarif geçmişten düşse bile kütüphanede
                // kalır; "silinecek" rozeti yanıltıcı olurdu (issue #203).
                val remainingGenerations = if (entry.recipe.id in savedRecipeIds) {
                    null
                } else {
                    RecipeHistoryRepository.remainingGenerationsBeforePruning(
                        oneBasedPosition = index + 1,
                    )
                }
                HistoryCard(
                    entry = entry,
                    remainingGenerations = remainingGenerations,
                    onClick = { onOpenHistoryRecipe(entry.recipe.id) },
                    modifier = listItemMotion(),
                )
            }
        }
    }
}

@Composable
private fun ClearHistoryConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.history_clear_dialog_title)) },
        text = { Text(text = stringResource(R.string.history_clear_dialog_message)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("clear_history_confirm"),
            ) {
                Text(text = stringResource(R.string.history_clear_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("clear_history_cancel"),
            ) {
                Text(text = stringResource(R.string.history_clear_dialog_cancel))
            }
        },
        modifier = Modifier.testTag("clear_history_dialog"),
    )
}

@Composable
private fun SavedRecipeCard(
    saved: SavedRecipe,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val recipe = saved.recipe
    val displayTitle = saved.displayTitle
    val plate = recipePlateFor(
        title = recipe.title,
        language = recipe.language,
        stableKey = recipe.id,
    )
    // `isTraversalGroup` + `traversalIndex`: görselde sağ üstte duran favori
    // kalbi coğrafi sıralamada başlıktan önce okunmasın; TalkBack önce kartın
    // başlık/meta bilgisini, ardından favori ve sil düğmelerini okur.
    BrandCard(
        onClick = onClick,
        onClickLabel = stringResource(R.string.saved_open_content_desc, displayTitle),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
                .background(MaterialTheme.colorScheme.primaryContainer),
        ) {
            RecipePlateImage(
                plate = plate,
                modifier = Modifier
                    .size(110.dp)
                    .align(Alignment.Center),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = CircleShape,
                        ),
                )
                FavoriteToggleButton(
                    isFavorite = saved.isFavorite,
                    recipeTitle = displayTitle,
                    onToggle = onToggleFavorite,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("favorite_toggle_${recipe.id}")
                        .semantics { traversalIndex = 1f },
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 4.dp),
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            if (saved.isPersonalized || saved.cookCount > 0) {
                SavedRecipeBadge(
                    isPersonalized = saved.isPersonalized,
                    cookCount = saved.cookCount,
                    modifier = Modifier
                        .padding(start = 12.dp, end = 12.dp, top = 6.dp)
                        .testTag("saved_recipe_badge_${recipe.id}"),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // `FlowRow` (issue #15): iki bilgi de ağırlıksız; %200 yazı
                // ölçeğinde sığmayan alt satıra sarar.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.recipe_total_time, recipe.totalTimeMinutes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.recipe_servings, recipe.servings),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { traversalIndex = 2f },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(
                            R.string.ingredient_delete_content_desc,
                            displayTitle,
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun HistoryCard(
    entry: RecipeHistoryEntry,
    remainingGenerations: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val relativeTime = remember(entry.generatedAtEpochMillis) {
        DateUtils.getRelativeTimeSpanString(entry.generatedAtEpochMillis).toString()
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.history_open_content_desc, entry.recipe.title),
                onClick = onClick,
            )
            .testTag("history_card_${entry.recipe.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(text = entry.recipe.title, style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.history_generated_at, relativeTime),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.recipe_total_time, entry.recipe.totalTimeMinutes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (remainingGenerations != null) {
                HistoryExpiryBadge(
                    remainingGenerations = remainingGenerations,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .testTag("history_expiry_badge_${entry.recipe.id}"),
                )
            }
        }
    }
}

/**
 * Geçmişten silinmesine [RecipeHistoryRepository.EXPIRY_WARNING_THRESHOLD]
 * veya daha az üretim kalan kalemler için kenarlıklı uyarı rozeti (issue #203).
 *
 * Karanlık kalıp sınırını korur: kırmızı/hata rengi kullanılmaz; renk dışında
 * kenarlık, ikon ve metin birlikte sunulur ve TalkBack rozeti tam cümle okur.
 */
@Composable
internal fun HistoryExpiryBadge(
    remainingGenerations: Int,
    modifier: Modifier = Modifier,
) {
    val badgeText = pluralStringResource(
        R.plurals.history_expiry_badge,
        remainingGenerations,
        remainingGenerations,
    )
    val badgeDescription = pluralStringResource(
        R.plurals.history_expiry_badge_desc,
        remainingGenerations,
        remainingGenerations,
    )
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.clearAndSetSemantics { contentDescription = badgeDescription },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/**
 * Bulut senkronizasyonu (#104) açıldığında yerel veri kaybı riskini
 * somut sayılarla açıklayan yedekleme çerçevesi alt sayfası (issue #203).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CloudBackupFramingBottomSheet(
    summary: CloudBackupSummary,
    onBackup: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("cloud_backup_sheet"),
    ) {
        CloudBackupFramingSheetBody(
            summary = summary,
            onBackup = onBackup,
            onDismiss = onDismiss,
        )
    }
}

/**
 * Yedekleme çerçevesi alt sayfasının durumsuz gövdesi.
 *
 * Erişilebilirlik ve adaptif düzen denetimlerinin pencere ayrımı olmadan
 * doğrudan ölçebilmesi için ayrı tutulur.
 */
@Composable
internal fun CloudBackupFramingSheetBody(
    summary: CloudBackupSummary,
    onBackup: () -> Unit,
    onDismiss: () -> Unit,
) {
    val savedCountText = pluralStringResource(
        R.plurals.cloud_backup_saved_recipes_count,
        summary.savedRecipeCount,
        summary.savedRecipeCount,
    )
    val pantryCountText = pluralStringResource(
        R.plurals.cloud_backup_pantry_items_count,
        summary.pantryItemCount,
        summary.pantryItemCount,
    )
    val shoppingCountText = pluralStringResource(
        R.plurals.cloud_backup_shopping_items_count,
        summary.shoppingItemCount,
        summary.shoppingItemCount,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp)
            .testTag("cloud_backup_sheet_body"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp),
        )
        Text(
            text = pluralStringResource(
                R.plurals.cloud_backup_sheet_title,
                summary.savedRecipeCount,
                summary.savedRecipeCount,
            ),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() }
                .testTag("cloud_backup_title"),
        )
        Text(
            text = stringResource(
                R.string.cloud_backup_sheet_body,
                savedCountText,
                pantryCountText,
                shoppingCountText,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cloud_backup_body"),
        )
        Button(
            onClick = onBackup,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .heightIn(min = 48.dp)
                .testTag("cloud_backup_confirm"),
        ) {
            Text(text = stringResource(R.string.cloud_backup_sheet_primary))
        }
        TextButton(
            onClick = onDismiss,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 48.dp)
                .testTag("cloud_backup_dismiss"),
        ) {
            Text(text = stringResource(R.string.cloud_backup_sheet_dismiss))
        }
    }
}
