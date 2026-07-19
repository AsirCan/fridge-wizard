package com.fridgewizard.app.presentation.shopping

import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Room destekli çevrimdışı alışveriş listesi. Yazma hatalarında liste
 * bozulmaz; kullanıcı tek seferlik etkiyle bilgilendirilir.
 */
@HiltViewModel
class ShoppingListViewModel @Inject constructor(
    private val shoppingListRepository: ShoppingListRepository,
    private val dispatchers: DispatcherProvider,
) : MviViewModel<ShoppingListUiState, ShoppingListAction, ShoppingListEffect>(ShoppingListUiState()) {

    init {
        viewModelScope.launch(dispatchers.io) {
            shoppingListRepository.observeItems().collect { items ->
                setState { copy(isLoading = false, items = items) }
            }
        }
    }

    override fun onAction(action: ShoppingListAction) {
        when (action) {
            is ShoppingListAction.SetChecked -> write { shoppingListRepository.setChecked(action.itemId, action.checked) }
            is ShoppingListAction.Delete -> write { shoppingListRepository.delete(action.itemId) }
            ShoppingListAction.ClearChecked -> write { shoppingListRepository.clearChecked() }
        }
    }

    private fun write(operation: suspend () -> Unit) {
        viewModelScope.launch(dispatchers.io) {
            try {
                operation()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                sendEffect(ShoppingListEffect.OperationFailed)
            }
        }
    }
}
