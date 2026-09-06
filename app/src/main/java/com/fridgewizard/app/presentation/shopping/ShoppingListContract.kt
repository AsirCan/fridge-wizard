package com.fridgewizard.app.presentation.shopping

import com.fridgewizard.app.core.model.ShoppingAisle
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.core.model.resolveAisleId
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
    val aisle: ShoppingAisle,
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
    /**
     * Kullanıcının reyonları, görüntüleme sırasında (issue #154).
     *
     * Varsayılan `ShoppingAisle.defaults()`: ekran, depo daha ilk değeri
     * yayınlamadan da çizilebilmeli — aksi hâlde liste yüklendiği hâlde
     * gruplanamaz ve bir an gruplaşmamış görünürdü.
     */
    val aisles: List<ShoppingAisle> = ShoppingAisle.defaults(),
    /** Reyon gruplaması açık mı; DataStore'daki kalıcı tercihten gelir. */
    val isGroupedByAisle: Boolean = true,
    /** Daraltılmış reyon **kimlikleri**. Varsayılan boş: liste açık başlar. */
    val collapsedAisleIds: Set<String> = emptySet(),
    /**
     * Sıra işaretleme davranışından öğreniliyor mu (issue #155).
     *
     * Varsayılan kapalı. Ekran bunu yalnız kullanıcıya bilgi vermek için
     * biliyor — [aisles] zaten öğrenilmiş sırada geliyor, yani gruplama
     * mantığının bu bayrağa bakması gerekmiyor.
     */
    val isAisleOrderLearningEnabled: Boolean = false,
) : UiState {
    val hasCheckedItems: Boolean
        get() = items.any { it.isChecked }

    /**
     * Reyona göre gruplanmış liste; boş reyonlar hiç görünmez.
     *
     * Grup sırası [aisles] sırasıdır — yani kullanıcının kendi düzenlediği
     * sıra (issue #154); "Diğer" her koşulda sonda.
     *
     * Grup **içi** sıra depodan geldiği gibi bırakılır: `observeAll`
     * işaretsizleri öne, işaretlileri sona koyar ve `groupBy` karşılaşma
     * sırasını korur. Yani "alınan kalem grubun dibine iner" kuralı burada
     * tekrar uygulanmaz; tek yerde, sorgunun kendisinde durur.
     *
     * Silinmiş bir reyona bağlı kalan kalem [resolveAisleId] ile sözlüğe geri
     * düşer — hiçbir kalem görünmeyen bir gruba gömülmez.
     */
    val groups: List<AisleGroup> = run {
        val knownIds = aisles.map { it.id }.toSet()
        val byAisleId = items.groupBy { it.resolveAisleId(knownIds) }
        aisles.mapNotNull { aisle ->
            byAisleId[aisle.id]?.let { aisleItems ->
                AisleGroup(
                    aisle = aisle,
                    items = aisleItems,
                    isCollapsed = aisle.id in collapsedAisleIds,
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
    data class ToggleAisleCollapsed(val aisleId: String) : ShoppingListAction

    /** Kullanıcının kalem için elle seçtiği reyon (issue #151). */
    data class SetAisle(val itemId: String, val aisleId: String) : ShoppingListAction
}

sealed interface ShoppingListEffect : UiEffect {
    data object OperationFailed : ShoppingListEffect
}
