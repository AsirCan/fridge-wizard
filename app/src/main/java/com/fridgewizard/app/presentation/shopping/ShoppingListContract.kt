package com.fridgewizard.app.presentation.shopping

import com.fridgewizard.app.domain.model.ShoppingListItem
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/** Çevrimdışı alışveriş listesi ekranının MVI sözleşmesi. */
data class ShoppingListUiState(
    val isLoading: Boolean = true,
    val items: List<ShoppingListItem> = emptyList(),
) : UiState {
    val hasCheckedItems: Boolean
        get() = items.any { it.isChecked }
}

sealed interface ShoppingListAction : UiAction {
    data class SetChecked(val itemId: String, val checked: Boolean) : ShoppingListAction
    data class Delete(val itemId: String) : ShoppingListAction
    data object ClearChecked : ShoppingListAction
}

sealed interface ShoppingListEffect : UiEffect {
    data object OperationFailed : ShoppingListEffect
}
