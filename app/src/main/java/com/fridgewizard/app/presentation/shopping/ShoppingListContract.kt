package com.fridgewizard.app.presentation.shopping

import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Tek bir reyon başlığı ve altındaki kalemler (issue #151).
 *
 * Sayaç ("Manav 2/4") başlıkta duruyor çünkü grup daraltıldığında altındaki
 * kalemler görünmez olur; sayaç olmasa kullanıcı daraltılmış bir reyonda işi
 * bitip bitmediğini görmek için grubu tekrar açmak zorunda kalırdı.
 */
data class AisleGroup(
    val aisle: GroceryAisle,
    val items: List<ShoppingListItem>,
    val isCollapsed: Boolean,
) {
    val checkedCount: Int = items.count { it.isChecked }
    val totalCount: Int = items.size
}

/** Çevrimdışı alışveriş listesi ekranının MVI sözleşmesi. */
data class ShoppingListUiState(
    val isLoading: Boolean = true,
    val items: List<ShoppingListItem> = emptyList(),
    /** Reyon gruplaması açık mı; DataStore'daki kalıcı tercihten gelir. */
    val isGroupedByAisle: Boolean = true,
    /** Daraltılmış reyonlar. Varsayılan boş: liste açık başlar. */
    val collapsedAisles: Set<GroceryAisle> = emptySet(),
) : UiState {
    val hasCheckedItems: Boolean
        get() = items.any { it.isChecked }

    /**
     * Reyona göre gruplanmış liste; boş reyonlar hiç görünmez.
     *
     * Grup sırası [GroceryAisle] bildirim sırasıdır — mağazada yürünen sıra
     * (bkz. o enum'un açıklaması). Grup **içi** sıra ise depodan geldiği gibi
     * bırakılır: `ShoppingListDao.observeAll` işaretsizleri öne, işaretlileri
     * sona koyar ve `groupBy` karşılaşma sırasını korur. Yani "alınan kalem
     * grubun dibine iner" kuralı burada tekrar uygulanmaz; tek yerde,
     * sorgunun kendisinde durur.
     *
     * Alan gövdede hesaplanır, `get()` ile değil: değer durum başına bir kez
     * çıkar, her yeniden besteleme okumasında değil.
     */
    val groups: List<AisleGroup> = run {
        val byAisle = items.groupBy { it.aisle }
        GroceryAisle.entries.mapNotNull { aisle ->
            byAisle[aisle]?.let { aisleItems ->
                AisleGroup(
                    aisle = aisle,
                    items = aisleItems,
                    isCollapsed = aisle in collapsedAisles,
                )
            }
        }
    }
}

sealed interface ShoppingListAction : UiAction {
    data class SetChecked(val itemId: String, val checked: Boolean) : ShoppingListAction
    data class Delete(val itemId: String) : ShoppingListAction
    data object ClearChecked : ShoppingListAction

    /** "Reyonlara göre grupla" ↔ "Düz liste"; tercih kalıcı yazılır. */
    data object ToggleGrouping : ShoppingListAction

    /** Reyon başlığına dokunma: grup daraltılır ya da genişletilir. */
    data class ToggleAisleCollapsed(val aisle: GroceryAisle) : ShoppingListAction

    /** Kullanıcının kalem için elle seçtiği reyon (issue #151). */
    data class SetAisle(val itemId: String, val aisle: GroceryAisle) : ShoppingListAction
}

sealed interface ShoppingListEffect : UiEffect {
    data object OperationFailed : ShoppingListEffect
}
