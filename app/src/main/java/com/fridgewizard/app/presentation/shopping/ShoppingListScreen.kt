package com.fridgewizard.app.presentation.shopping

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.ShoppingAisle
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.core.model.resolveAisleId
import com.fridgewizard.app.presentation.common.EmptyState
import com.fridgewizard.app.presentation.common.ListSkeleton
import com.fridgewizard.app.presentation.common.TabHeader
import com.fridgewizard.app.presentation.common.formatQuantity
import com.fridgewizard.app.presentation.common.listItemMotion
import com.fridgewizard.app.presentation.common.rememberSkeletonVisible
import com.fridgewizard.app.presentation.common.displayName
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
    // Yıkıcı toplu silme onayı yalnızca UI katmanında tutulur (ADR-0014 Karar 2).
    var showClearCheckedDialog by remember { mutableStateOf(false) }

    if (showClearCheckedDialog) {
        ClearCheckedConfirmationDialog(
            onConfirm = {
                showClearCheckedDialog = false
                onAction(ShoppingListAction.ClearChecked)
            },
            onDismiss = { showClearCheckedDialog = false },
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
                // Görünüm anahtarı yalnız dolu listede: boş listede gruplanacak
                // bir şey yok ve düğme kullanıcıya var olmayan bir seçim sunardı.
                if (state.items.isNotEmpty()) {
                    TextButton(
                        onClick = { onAction(ShoppingListAction.ToggleGrouping) },
                        modifier = Modifier
                            .padding(start = 20.dp, end = 8.dp, bottom = 8.dp)
                            .testTag("grouping_toggle_button"),
                    ) {
                        // Etiket **yapılacak** işi söyler, mevcut hâli değil:
                        // düğmede "Reyonlara göre grupla" yazarken listenin
                        // zaten gruplu olması TalkBack kullanıcısı için
                        // çözülemez bir belirsizlik olurdu.
                        Text(
                            text = stringResource(
                                if (state.isGroupedByAisle) {
                                    R.string.shopping_flat_list
                                } else {
                                    R.string.shopping_group_by_aisle
                                },
                            ),
                        )
                    }
                }
                if (state.hasCheckedItems) {
                    FilledTonalButton(
                        onClick = { showClearCheckedDialog = true },
                        // FlowRow alt satıra indiğinde diğer içerikle aynı 20dp sol boşluğu korur.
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
                        if (state.isGroupedByAisle) {
                            state.groups.forEach { group ->
                                item(key = "aisle-${group.aisle.id}") {
                                    AisleHeader(
                                        group = group,
                                        onClick = {
                                            onAction(ShoppingListAction.ToggleAisleCollapsed(group.aisle.id))
                                        },
                                    )
                                }
                                if (!group.isCollapsed) {
                                    items(group.items, key = { it.id }) { item ->
                                        ShoppingListCard(
                                            item = item,
                                            aisles = state.aisles,
                                            onAction = onAction,
                                            modifier = listItemMotion(),
                                        )
                                    }
                                }
                            }
                        } else {
                            items(state.items, key = { it.id }) { item ->
                                ShoppingListCard(
                                    item = item,
                                    aisles = state.aisles,
                                    onAction = onAction,
                                    modifier = listItemMotion(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * İşaretlenen kalemleri temizlemeden önce onay isteyen diyalog.
 *
 * Onay durumu süreç ölümünde korunmaz; yeniden açılışta kullanıcının
 * karşısına kendiliğinden çıkmamalı (ADR-0014 Karar 2).
 */
@Composable
private fun ClearCheckedConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.shopping_clear_checked_dialog_title)) },
        text = { Text(text = stringResource(R.string.shopping_clear_checked_dialog_message)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("clear_checked_confirm"),
            ) {
                Text(text = stringResource(R.string.shopping_clear_checked_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("clear_checked_cancel"),
            ) {
                Text(text = stringResource(R.string.shopping_clear_checked_dialog_cancel))
            }
        },
        modifier = Modifier.testTag("clear_checked_dialog"),
    )
}

/**
 * Daraltılabilir reyon başlığı (issue #151).
 *
 * Başlık `toggleable` değil `clickable`: `ToggleableState` taşıyan bir düğüm
 * TalkBack'te onay kutusu gibi okunur ("işaretli / işaretsiz") ve burada
 * duyurulması gereken şey o değil, grubun açık mı kapalı mı olduğu. Hâl bu
 * yüzden `stateDescription` ile veriliyor; erişilebilirlik kapısının rol kuralı
 * da böylece kendi anlamıyla karşılanıyor.
 */
@Composable
private fun AisleHeader(
    group: AisleGroup,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stateLabel = stringResource(
        if (group.isCollapsed) {
            R.string.shopping_aisle_collapsed_state
        } else {
            R.string.shopping_aisle_expanded_state
        },
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { stateDescription = stateLabel }
            // Başlık metni tek satırlık ve kısa; dokunma hedefi alt sınırı
            // yazının kendi yüksekliğine bırakılmaz (issue #15).
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp)
            .testTag("aisle_header_${group.aisle.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (group.isCollapsed) {
                Icons.Filled.KeyboardArrowDown
            } else {
                Icons.Filled.KeyboardArrowUp
            },
            // Hâl zaten `stateDescription` ile duyuruluyor; ikon onu tekrar
            // söyleseydi TalkBack aynı bilgiyi iki kez okurdu.
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(
                R.string.shopping_aisle_header,
                group.aisle.displayName(),
                group.checkedCount,
                group.totalCount,
            ),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ShoppingListCard(
    item: ShoppingListItem,
    aisles: List<ShoppingAisle>,
    onAction: (ShoppingListAction) -> Unit,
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
                    onValueChange = { checked -> onAction(ShoppingListAction.SetChecked(item.id, checked)) },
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
            AisleMenuButton(
                item = item,
                aisles = aisles,
                onAisleSelected = { aisleId -> onAction(ShoppingListAction.SetAisle(item.id, aisleId)) },
            )
            IconButton(onClick = { onAction(ShoppingListAction.Delete(item.id)) }) {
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

/**
 * Kalemin reyonunu elle değiştiren menü (issue #151).
 *
 * Menünün açık olup olmadığı **MVI durumuna girmez**: kullanıcının verisi
 * değil, dokunma ile açılıp seçimle kapanan anlık bir katman. Duruma
 * taşınsaydı süreç ölümünden sonra hiçbir şeye dokunmamış kullanıcının
 * karşısına açık bir menü çıkardı.
 *
 * Erişilebilir ad kalem adını **ve** güncel reyonu taşır: "Sil" düğmesindeki
 * kalıbın aynısı. Yalnız "Reyonu değiştir" olsaydı listedeki her kart aynı adı
 * taşır ve TalkBack kullanıcısı hangi kalemin menüsünü açtığını duyamazdı
 * (erişilebilirlik kapısının `DUPLICATE_NAME` kuralı).
 */
@Composable
private fun AisleMenuButton(
    item: ShoppingListItem,
    aisles: List<ShoppingAisle>,
    onAisleSelected: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // Menü kullanıcının **kendi** reyonlarını listeler (issue #154), sabit
    // enum'u değil: ayarlarda eklenen bir reyon burada da seçilebilmeli.
    val currentAisleId = item.resolveAisleId(aisles.map { it.id }.toSet())
    val currentAisle = aisles.firstOrNull { it.id == currentAisleId }

    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("aisle_menu_button_${item.id}"),
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(
                    R.string.shopping_change_aisle_content_desc,
                    item.name,
                    currentAisle?.displayName().orEmpty(),
                ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            aisles.forEach { aisle ->
                DropdownMenuItem(
                    text = { Text(aisle.displayName()) },
                    onClick = {
                        expanded = false
                        onAisleSelected(aisle.id)
                    },
                    leadingIcon = {
                        // Seçili reyon işaretle gösterilir; yer sabit kalsın diye
                        // diğerlerinde boş bir kutu bırakılmaz — menü kalemleri
                        // zaten sola hizalı ve tek işaret yeterince okunur.
                        if (aisle.id == currentAisleId) {
                            Icon(imageVector = Icons.Filled.Check, contentDescription = null)
                        }
                    },
                    modifier = Modifier.testTag("aisle_option_${aisle.id}"),
                )
            }
        }
    }
}
