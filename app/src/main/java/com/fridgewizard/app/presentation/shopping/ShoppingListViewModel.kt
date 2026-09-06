package com.fridgewizard.app.presentation.shopping

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.EpochClock
import com.fridgewizard.app.core.model.AisleOrderLearner
import com.fridgewizard.app.core.model.ShoppingAisle
import com.fridgewizard.app.core.model.ShoppingTrip
import com.fridgewizard.app.core.model.resolveAisleId
import com.fridgewizard.app.domain.repository.AisleOrderLearningRepository
import com.fridgewizard.app.domain.repository.ShoppingAisleRepository
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.common.SavedStateCodec
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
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
    private val aisleOrderLearningRepository: AisleOrderLearningRepository,
    private val dispatchers: DispatcherProvider,
    private val clock: EpochClock,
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
        // Öğrenilen sıra (issue #155): reyonlar, tercih ve turlar birlikte
        // değerlendirilir. Öğrenme kapalıysa ya da veri azsa
        // `AisleOrderLearner` listeyi olduğu gibi döndürür — yani bu akış
        // varsayılan durumda hiçbir şeyi değiştirmez.
        viewModelScope.launch(dispatchers.io) {
            combine(
                shoppingAisleRepository.observeAisles(),
                userPreferencesRepository.isAisleOrderLearningEnabled,
                aisleOrderLearningRepository.observeTrips(),
            ) { aisles, learningEnabled, trips ->
                Triple(aisles, learningEnabled, trips)
            }.collect { (aisles, learningEnabled, trips) ->
                setState {
                    copy(
                        aisles = if (learningEnabled) aisles.inLearnedOrder(trips) else aisles,
                        isAisleOrderLearningEnabled = learningEnabled,
                    )
                }
            }
        }
    }

    override fun onAction(action: ShoppingListAction) {
        when (action) {
            is ShoppingListAction.SetChecked -> {
                // İşaretleme sırası öğrenmenin **tek** girdisi (issue #155).
                // Yalnız işaretleme sayılır, işaretin kaldırılması değil:
                // kaldırma bir düzeltmedir, markette yürünen sıraya dair bilgi
                // taşımaz. Kayıt, öğrenme kapalıyken de tutuluyor — kullanıcı
                // özelliği açtığında elinde veri olsun; veri zaten cihazdan
                // çıkmıyor.
                if (action.checked) recordCheckForLearning(action.itemId)
                write { shoppingListRepository.setChecked(action.itemId, action.checked) }
            }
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

    /**
     * Kalemin **çözülmüş** reyonunu açık tura ekler.
     *
     * Ham kimlik değil çözülmüş kimlik: silinmiş bir reyona bağlı kalan kalem
     * sözlüğe geri düşer ve öğrenme de o kaleme ekranda göründüğü reyondan
     * bakar. Aksi hâlde artık var olmayan bir kimlik için kanıt biriktirilirdi.
     *
     * Öğrenme kaydı **sessiz** başarısız olur: kullanıcı bir kalemi
     * işaretlerken arka planda bir istatistik yazılamadı diye hata görmemeli.
     * Asıl işlem (işaretleme) kendi hata yolunu zaten taşıyor.
     */
    private fun recordCheckForLearning(itemId: String) {
        val current = state.value
        val item = current.items.firstOrNull { it.id == itemId } ?: return
        val aisleId = item.resolveAisleId(current.aisles.map { it.id }.toSet())
        launchCatching(dispatchers.io) {
            aisleOrderLearningRepository.recordCheck(aisleId, clock.nowMillis())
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

/**
 * Reyonları öğrenilen sıraya dizer; "Diğer" sonda kalır (issue #155).
 *
 * Sıralanabilir olanlar (`isMovable`) öğrenilen sıraya girer, kovaya düşenler
 * her koşulda sona alınır — #151'den beri geçerli olan kural burada da
 * korunuyor. Öğrenme kapalıysa bu fonksiyon hiç çağrılmaz; veri azsa
 * [AisleOrderLearner] listeyi zaten olduğu gibi döndürür.
 */
private fun List<ShoppingAisle>.inLearnedOrder(trips: List<ShoppingTrip>): List<ShoppingAisle> {
    val movable = filter { it.isMovable }
    val learnedIds = AisleOrderLearner.learnedOrder(trips, movable.map { it.id })
    val byId = associateBy { it.id }
    return learnedIds.mapNotNull(byId::get) + filterNot { it.isMovable }
}
