package com.fridgewizard.app.presentation.shopping

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.domain.model.ShoppingListItem
import com.fridgewizard.app.presentation.common.ListSkeleton
import com.fridgewizard.app.presentation.common.TabHeader
import com.fridgewizard.app.presentation.common.formatQuantity
import com.fridgewizard.app.presentation.common.rememberSkeletonVisible
import com.fridgewizard.app.presentation.common.toLabelRes

/** Alışveriş listesi sekmesi: işaretleme, silme ve toplu temizlik (Faz 5b). */
@Composable
fun ShoppingListScreen(
    viewModel: ShoppingListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val operationFailedMessage = stringResource(R.string.shopping_operation_failed_snackbar)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ShoppingListEffect.OperationFailed -> snackbarHostState.showSnackbar(operationFailedMessage)
            }
        }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TabHeader(
                    emoji = stringResource(R.string.shopping_header_emoji),
                    title = stringResource(R.string.title_shopping_list),
                    modifier = Modifier.weight(1f),
                )
                if (state.hasCheckedItems) {
                    FilledTonalButton(
                        onClick = { viewModel.onAction(ShoppingListAction.ClearChecked) },
                        modifier = Modifier
                            .padding(end = 20.dp, top = 8.dp)
                            .testTag("clear_checked_button"),
                    ) {
                        Text(text = stringResource(R.string.shopping_clear_checked))
                    }
                }
            }

            when {
                // Liste Room'dan anlık gelir; iskelet yalnız yükleme uzarsa
                // görünür, kısa yüklemede hiç çizilmez (issue #36).
                state.isLoading -> {
                    if (rememberSkeletonVisible(true)) {
                        ListSkeleton(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                                .testTag("loading_indicator"),
                        )
                    }
                }

                state.items.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(text = stringResource(R.string.shopping_header_emoji), fontSize = 44.sp)
                        Text(
                            text = stringResource(R.string.shopping_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .testTag("shopping_empty"),
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.items, key = { it.id }) { item ->
                            ShoppingListCard(
                                item = item,
                                onCheckedChange = { checked ->
                                    viewModel.onAction(ShoppingListAction.SetChecked(item.id, checked))
                                },
                                onDelete = { viewModel.onAction(ShoppingListAction.Delete(item.id)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShoppingListCard(
    item: ShoppingListItem,
    onCheckedChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (item.isChecked) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = item.isChecked,
                onCheckedChange = onCheckedChange,
            )
            Column(modifier = Modifier.weight(1f)) {
                val quantityPart = item.quantity?.let { quantity ->
                    val unitPart = item.unit?.let { " " + stringResource(it.toLabelRes()) }.orEmpty()
                    " — ${formatQuantity(quantity)}$unitPart"
                }.orEmpty()
                Text(
                    text = "${item.name}$quantityPart",
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (item.isChecked) TextDecoration.LineThrough else null,
                    color = if (item.isChecked) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                item.sourceRecipeTitle?.let { source ->
                    Text(
                        text = stringResource(R.string.shopping_item_from_recipe, source),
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
                        item.name,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
