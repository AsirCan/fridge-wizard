package com.fridgewizard.app.presentation.pantry

import com.fridgewizard.app.core.model.PantryExpiry
import com.fridgewizard.app.core.model.PantryExpiryStatus
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState
import com.fridgewizard.shared.contract.RecipeRequestLimits

/** Kiler ekranının MVI sözleşmesi (issue #21). */
data class PantryUiState(
    val isLoading: Boolean = true,
    val items: List<PantryItem> = emptyList(),
    /**
     * Bugünün epoch gün karşılığı. Durumda tutulur ki SKT vurgusu saf bir
     * fonksiyonla hesaplansın ve testte sabitlenebilsin.
     */
    val todayEpochDay: Long = 0,
    val nameDraft: String = "",
    val quantityDraft: String = "",
    val unitDraft: String = "",
    val expiryDraft: Long? = null,
    val inputError: PantryInputError? = null,
    /** Düzenlenen kalemin kimliği; null ise yeni kalem ekleniyor. */
    val editingItemId: String? = null,
    /** Tanıtım kilere tohum eklediyse ve kullanıcı henüz kapatmadıysa `true` (issue #199). */
    val isSeedNoticePending: Boolean = false,
) : UiState {

    val isEditing: Boolean get() = editingItemId != null

    val isEmpty: Boolean get() = !isLoading && items.isEmpty()

    /**
     * Başlangıç kiler bilgi satırının gösterilip gösterilmeyeceği (issue #199).
     *
     * Kiler boşken (ya da yüklenirken) gösterilmez: boş ekranda başlangıç
     * malzemelerinden söz etmek çelişkili olurdu. Metinde sayı bilinçli
     * olarak kullanılmaz; kullanıcı kileri düzenledikçe sabit sayı
     * yanlışlaşacağı için sayısız ifade tercih edildi.
     */
    val isSeedNoticeVisible: Boolean get() = !isLoading && items.isNotEmpty() && isSeedNoticePending

    fun expiryStatusOf(item: PantryItem): PantryExpiryStatus =
        PantryExpiry.statusOf(item.expiryEpochDay, todayEpochDay)

    /** Kaydet düğmesi yalnız geçerli girdide etkindir. */
    val canSubmit: Boolean get() = nameDraft.isNotBlank() && inputError == null
}

/** Girdi hataları; kullanıcıya yerelleştirilmiş metinle gösterilir. */
enum class PantryInputError {
    NAME_BLANK,

    /** Ad sınırı [RecipeRequestLimits.MAX_INGREDIENT_NAME_LENGTH] karakter. */
    NAME_TOO_LONG,

    /** Miktar sayı değil veya pozitif değil. */
    QUANTITY_INVALID,

    /** Birim tanınmadı; tahmin edilmez, kullanıcıya bırakılır. */
    UNIT_UNKNOWN,

    /** Aynı ad kilerde zaten var. */
    DUPLICATE_NAME,
}

sealed interface PantryAction : UiAction {
    data class NameChanged(val value: String) : PantryAction
    data class QuantityChanged(val value: String) : PantryAction
    data class UnitChanged(val value: String) : PantryAction
    data class ExpiryChanged(val epochDay: Long?) : PantryAction
    data object Submit : PantryAction
    data class StartEditing(val itemId: String) : PantryAction
    data object CancelEditing : PantryAction
    data class Delete(val itemId: String) : PantryAction
    data object DismissSeedNotice : PantryAction
}

sealed interface PantryEffect : UiEffect {
    data object OperationFailed : PantryEffect
    data object ItemSaved : PantryEffect
    data class ItemDeleted(val itemName: String) : PantryEffect
}
