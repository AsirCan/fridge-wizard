package com.fridgewizard.app.presentation.shopping

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.domain.repository.ShoppingAisleRepository
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.common.SavedStateCodec
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * Room destekli çevrimdışı alışveriş listesi. Yazma hatalarında liste
 * bozulmaz; kullanıcı tek seferlik etkiyle bilgilendirilir.
 *
 * Reyon gruplaması (issue #151) iki ayrı yerde saklanır ve bu bilinçlidir:
 *
 * - **Gruplama açık mı** — DataStore. Bu kullanıcının ürüne dair tercihidir,
 *   uygulama yeniden kurulana kadar yaşamalı.
 * - **Hangi reyon daraltıldı** — `SavedStateHandle`. Bu bir görünüm hâlidir,
 *   tercih değil: markette bitirdiği reyonu kapatan kullanıcı ertesi hafta
 *   listesini o reyon kapalı bulmamalı. Ama aynı alışveriş sırasında telefon
 *   arka planda öldürülürse hâlin geri gelmesi gerekir — ekranı yeniden açınca
 *   yedi reyonu tekrar kapatmak, özelliğin kazandırdığı zamanı geri alırdı.
 */
@HiltViewModel
class ShoppingListViewModel @Inject constructor(
    private val shoppingListRepository: ShoppingListRepository,
    private val shoppingAisleRepository: ShoppingAisleRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val dispatchers: DispatcherProvider,
    private val savedState: SavedStateHandle,
) : MviViewModel<ShoppingListUiState, ShoppingListAction, ShoppingListEffect>(
    savedState.restoredShoppingListState(),
) {

    init {
        viewModelScope.launch(dispatchers.io) {
            shoppingListRepository.observeItems().collect { items ->
                setState { copy(isLoading = false, items = items) }
            }
        }
        viewModelScope.launch(dispatchers.io) {
            userPreferencesRepository.isShoppingGroupedByAisle.collect { grouped ->
                setState { copy(isGroupedByAisle = grouped) }
            }
        }
        // Reyonlar kullanıcı verisi (issue #154): ayarlardan sıra değiştiğinde
        // ya da yeni reyon eklendiğinde liste kendiliğinden yeniden gruplanır.
        viewModelScope.launch(dispatchers.io) {
            shoppingAisleRepository.observeAisles().collect { aisles ->
                setState { copy(aisles = aisles) }
            }
        }
    }

    override fun onAction(action: ShoppingListAction) {
        when (action) {
            is ShoppingListAction.SetChecked -> write { shoppingListRepository.setChecked(action.itemId, action.checked) }
            is ShoppingListAction.Delete -> write { shoppingListRepository.delete(action.itemId) }
            ShoppingListAction.ClearChecked -> write { shoppingListRepository.clearChecked() }
            is ShoppingListAction.SetAisle -> write {
                shoppingListRepository.setAisleOverride(action.itemId, action.aisleId)
            }

            // Durum tercihten **akışla** döner, burada elle yazılmaz: tek
            // doğruluk kaynağı DataStore kalsın. Yazma düşerse ekran da
            // değişmez, yani kullanıcı kaydedilmemiş bir görünüme bakmaz.
            ShoppingListAction.ToggleGrouping -> {
                val next = !state.value.isGroupedByAisle
                write { userPreferencesRepository.setShoppingGroupedByAisle(next) }
            }

            is ShoppingListAction.ToggleAisleCollapsed -> setState {
                val collapsed = if (action.aisleId in collapsedAisleIds) {
                    collapsedAisleIds - action.aisleId
                } else {
                    collapsedAisleIds + action.aisleId
                }
                copy(collapsedAisleIds = collapsed)
            }
        }
    }

    private fun write(operation: suspend () -> Unit) {
        launchCatching(
            dispatchers.io,
            onError = { sendEffect(ShoppingListEffect.OperationFailed) },
            block = operation,
        )
    }

    /**
     * Korunan tek alan daraltılmış reyon kümesidir (bkz. sınıf açıklaması).
     *
     * Bilinçli olarak **korunmayanlar**:
     * - [ShoppingListUiState.items]: Room'dan gelir, açılışta yeniden akar.
     * - [ShoppingListUiState.isLoading]: o akış süreçle birlikte öldü; `true`
     *   geri yüklenseydi ekran hiç bitmeyen bir iskeletle açılırdı.
     * - [ShoppingListUiState.isGroupedByAisle]: DataStore'da kalıcı ve `init`
     *   onu yeniden okur; Bundle'a ikinci bir kopya yazmak iki doğruluk
     *   kaynağı üretirdi (ADR-0014 Karar 2).
     */
    override fun onStateChanged(state: ShoppingListUiState) {
        savedState[KEY_COLLAPSED_AISLES] = SavedStateCodec.encodeStrings(state.collapsedAisleIds)
    }
}

private const val KEY_COLLAPSED_AISLES = "shopping_collapsed_aisles"

/**
 * Süreç ölümünden sonra daraltılmış reyonları geri yükler.
 *
 * Kimlikler doğrulanmadan geri yüklenir: silinmiş bir reyonun kimliği kümede
 * kalsa bile zararsızdır — o kimlikle eşleşen grup zaten çizilmez. Doğrulamak
 * için reyon listesini beklemek, ekranın açılışını veri katmanına bağlamak
 * olurdu.
 */
private fun SavedStateHandle.restoredShoppingListState(): ShoppingListUiState =
    ShoppingListUiState(
        collapsedAisleIds = SavedStateCodec.decodeStringSet(get<String>(KEY_COLLAPSED_AISLES)),
    )
