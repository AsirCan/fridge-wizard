package com.fridgewizard.app.presentation.share

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.presentation.mvi.MviViewModel
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Bekleyen gelen paylaşımın aktivite kapsamlı durumu (issue #195, ADR-0014 Karar 7).
 */
data class IncomingShareUiState(
    val pending: IncomingShare? = null,
) : UiState

/** Bekleyen paylaşım yaşam döngüsü olayları. */
sealed interface IncomingShareAction : UiAction {
    data class Submit(val share: IncomingShare) : IncomingShareAction
    data object Consume : IncomingShareAction
}

/** Bu ViewModel tek seferlik etki yayımlamaz; durum doğrudan [IncomingShareViewModel.pendingShare] ile gözlenir. */
sealed interface IncomingShareEffect : UiEffect

/**
 * Paylaş menüsünden (`ACTION_SEND`, `text/plain`) gelen ancak henüz `NavHost`
 * tarafından tüketilmemiş paylaşımı aktivite kapsamında tutar
 * (issue #195, ADR-0014 Karar 1, Karar 3 ve Karar 7).
 *
 * Uygulama `LOADING` veya tanıtım (`ONBOARDING`) aşamasındayken gelen paylaşım
 * kaybolmaz; `SavedStateHandle` içinde süreç ölümüne dayanıklı biçimde saklanır
 * ve ana akış hazır olduğunda tek seferlik tüketilir.
 *
 * `MviViewModel` üzerinden [onStateChanged] kancasıyla kaydetme tek noktada
 * toplanır (ADR-0014 Karar 1) ve `SavedStateHandle`'a yalnızca Bundle'a sığan
 * ilkel tipler (`Boolean` ve `String`) yazılır (ADR-0014 Karar 3).
 */
@HiltViewModel
class IncomingShareViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
) : MviViewModel<IncomingShareUiState, IncomingShareAction, IncomingShareEffect>(
    initialState = savedState.restoreIncomingShareState(),
) {

    private val _pendingShare = MutableStateFlow(state.value.pending)

    /**
     * Tüketilmeyi bekleyen gelen paylaşım; tüketildiğinde veya henüz paylaşım
     * yoksa `null`.
     */
    val pendingShare: StateFlow<IncomingShare?> = _pendingShare.asStateFlow()

    /**
     * Yeni bir gelen paylaşımı beklemeye alır.
     *
     * Önceki bekleyen paylaşım henüz ekrana itilmeden ikinci bir paylaşım
     * gelirse en yenisi geçerli olur ve eskiyi ezer; önceki henüz ekrana
     * açılmadığı için kullanıcı düzenlemesi kaybolmaz ama ilk adres düşer —
     * bilinçli seçim (ADR-0014 Karar 7, #195).
     *
     * Önceki paylaşım [consume] ile tüketildikten sonra **aynı adres** yeniden
     * paylaşılırsa [pendingShare] o sırada `null` olduğundan değer `StateFlow`
     * tarafından yeniden yayılır ve `NavHost` ikinci bir `ImportPreviewRoute`
     * iter (`launchSingleTop` yok); böylece ilk önizlemede yapılmış olabilecek
     * kullanıcı düzenlemeleri ezilmez.
     */
    fun submit(share: IncomingShare) {
        onAction(IncomingShareAction.Submit(share))
    }

    /**
     * Bekleyen paylaşımı tüketilmiş olarak temizler; hem akış `null` olur hem
     * de [SavedStateHandle] anahtarları silinir ki döndürme veya süreç
     * ölümünde aynı paylaşım yeniden işlenmesin.
     */
    fun consume() {
        onAction(IncomingShareAction.Consume)
    }

    override fun onAction(action: IncomingShareAction) {
        when (action) {
            is IncomingShareAction.Submit -> setState { copy(pending = action.share) }
            IncomingShareAction.Consume -> setState { copy(pending = null) }
        }
    }

    /**
     * Bekleyen paylaşımı süreç ölümünden sağ çıkacak biçimde [SavedStateHandle]'a
     * yazar; tüketildiğinde anahtarları kaldırır (ADR-0014 Karar 1, Karar 3,
     * Karar 7, #195).
     */
    override fun onStateChanged(state: IncomingShareUiState) {
        _pendingShare.value = state.pending
        savedState.persistIncomingShare(state.pending)
    }
}

private const val KEY_HAS_PENDING = "incoming_share_has_pending"
private const val KEY_SHARED_URL = "incoming_share_url"

private fun SavedStateHandle.restoreIncomingShareState(): IncomingShareUiState {
    val hasPending = (get<Any?>(KEY_HAS_PENDING) as? Boolean) == true
    if (!hasPending) return IncomingShareUiState(pending = null)
    val sharedUrl = get<Any?>(KEY_SHARED_URL) as? String
    return IncomingShareUiState(pending = IncomingShare(sharedUrl = sharedUrl))
}

private fun SavedStateHandle.persistIncomingShare(pending: IncomingShare?) {
    if (pending == null) {
        remove<Boolean>(KEY_HAS_PENDING)
        remove<String>(KEY_SHARED_URL)
        return
    }
    set(KEY_HAS_PENDING, true)
    if (pending.sharedUrl != null) {
        set(KEY_SHARED_URL, pending.sharedUrl)
    } else {
        remove<String>(KEY_SHARED_URL)
    }
}
