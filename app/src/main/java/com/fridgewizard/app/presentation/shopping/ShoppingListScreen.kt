package com.fridgewizard.app.presentation.shopping

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.domain.model.ShoppingListItem
import com.fridgewizard.app.presentation.common.EmptyState
import com.fridgewizard.app.presentation.common.ListSkeleton
import com.fridgewizard.app.presentation.common.TabHeader
import com.fridgewizard.app.presentation.common.formatQuantity
import com.fridgewizard.app.presentation.common.listItemMotion
import com.fridgewizard.app.presentation.common.rememberSkeletonVisible
import com.fridgewizard.app.presentation.common.toLabelRes
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween

/** Alışveriş listesi sekmesi: işaretleme, silme ve toplu temizlik (Faz 5b). */
@Composable
@OptIn(ExperimentalLayoutApi::class)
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

    ShoppingListContent(
        state = state,
        onAction = viewModel::onAction,
        snackbarHostState = snackbarHostState,
    )
}

/**
 * Ekranın durumsuz gövdesi (issue #14): ekran görüntüsü testleri yükleme,
 * boş ve dolu hâlleri Hilt kurmadan doğrudan çizer.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ShoppingListContent(
    state: ShoppingListUiState,
    onAction: (ShoppingListAction) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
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
            // satıra sığmıyor. `Row`'da ağırlıksız düğme başlıktan önce ölçülüp
            // satırı yutuyor, başlık harf harf sarılıyordu; ağırlığı paylaştırmak
            // da yetmedi, bu kez ikisi de kelime ortasından bölündü. Sığmayan
            // düğmeyi alt satıra indirmek tek doğru davranış — ve karar yazı
            // ölçeği eşiğinden değil, ölçünün kendisinden çıkıyor: dar ekranda
            // ve tablette de doğru çalışır (issue #14 kapısının bulgusu).
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                TabHeader(
                    emoji = stringResource(R.string.shopping_header_emoji),
                    title = stringResource(R.string.title_shopping_list),
                )
                if (state.hasCheckedItems) {
                    FilledTonalButton(
                        onClick = { onAction(ShoppingListAction.ClearChecked) },
                        modifier = Modifier
                            .padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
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

                state.items.isEmpty() -> EmptyState(
                    emoji = stringResource(R.string.shopping_header_emoji),
                    message = stringResource(R.string.shopping_empty),
                    messageTestTag = "shopping_empty",
                )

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
                                    onAction(ShoppingListAction.SetChecked(item.id, checked))
                                },
                                onDelete = { onAction(ShoppingListAction.Delete(item.id)) },
                                modifier = listItemMotion(),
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
    modifier: Modifier = Modifier,
) {
    // İşaretleme anında sıçramaz, kart sönümlenir: kullanıcı hangi kalemi
    // işaretlediğini gözüyle takip edebilir (issue #25).
    val colorSpec = motionTween<Color>(MotionTokens.DURATION_SHORT_MILLIS)
    val containerColor by animateColorAsState(
        targetValue = if (item.isChecked) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = colorSpec,
        label = "shoppingItemContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (item.isChecked) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = colorSpec,
        label = "shoppingItemContent",
    )

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            // İşaretleme eylemi satırın tamamına taşınır, kutunun üstünde
            // bırakılmaz (issue #15). Ayrık hâlde TalkBack iki ayrı düğüm
            // görüyordu: "işaretli, onay kutusu" ve — bambaşka bir odakta —
            // "Kekik — 1 çay kaşığı". Kullanıcı neyi işaretlediğini duyamıyordu.
            // `toggleable` ikisini tek düğümde birleştirir; sil düğmesi kendi
            // birleştirme kökü olduğu için ayrı odak olarak erişilebilir kalır.
            modifier = Modifier
                .toggleable(
                    value = item.isChecked,
                    onValueChange = onCheckedChange,
                    role = Role.Checkbox,
                )
                .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = item.isChecked,
                // Eylem satırda: kutu yalnız durumu gösterir, kendi başına
                // odaklanılabilir bir hedef değildir.
                onCheckedChange = null,
                // `onCheckedChange = null` verildiğinde M3 kutuyu tıklanabilir
                // saymaz ve `minimumInteractiveComponentSize`'ı uygulamaz: kutu
                // 48dp'lik payını kaybedip 20dp'ye iner, metin dibine yapışır.
                // Boşluk artık açıkça isteniyor — dokunma hedefi satırda olsa da
                // **yerleşim** aynı kalmalı (görsel kapının yakaladığı regresyon).
                modifier = Modifier.minimumInteractiveComponentSize(),
            )
            Column(modifier = Modifier.weight(1f)) {
                val quantityPart = item.quantity?.let { quantity ->
                    val unitPart = item.unit?.let { " " + stringResource(it.toLabelRes()) }.orEmpty()
                    " — ${formatQuantity(quantity)}$unitPart"
                }.orEmpty()
                Text(
                    text = "${item.name}$quantityPart",
                    style = MaterialTheme.typography.bodyLarge,
                    // Üstü çizili biçimlendirme animasyonlanamaz (metin
                    // dekorasyonu ara değer almaz); geçişi renk taşıyor.
                    textDecoration = if (item.isChecked) TextDecoration.LineThrough else null,
                    color = contentColor,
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
