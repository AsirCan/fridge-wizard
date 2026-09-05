package com.fridgewizard.app.presentation.aisles

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.domain.repository.ShoppingAisleRepository
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * Reyon yönetimi (issue #154).
 *
 * Yarım kalan form süreç ölümünden sağ çıkar (issue #16, ADR-0014): yeni reyon
 * adı ve yeniden adlandırma taslağı kullanıcının **yazdığı** şeylerdir. Liste
 * korunmaz — Room'dan yeniden akar.
 */
@HiltViewModel
class AisleSettingsViewModel @Inject constructor(
    private val aisleRepository: ShoppingAisleRepository,
    private val dispatchers: DispatcherProvider,
    private val savedState: SavedStateHandle,
) : MviViewModel<AisleSettingsUiState, AisleSettingsAction, AisleSettingsEffect>(
    savedState.restoredAisleSettingsState(),
) {

    init {
        viewModelScope.launch(dispatchers.io) {
            aisleRepository.observeAisles().collect { aisles ->
                setState { copy(isLoading = false, aisles = aisles) }
            }
        }
    }

    override fun onAction(action: AisleSettingsAction) {
        when (action) {
            is AisleSettingsAction.Reorder -> write { aisleRepository.reorder(action.idsInOrder) }
            is AisleSettingsAction.MoveUp -> move(action.aisleId, offset = -1)
            is AisleSettingsAction.MoveDown -> move(action.aisleId, offset = +1)

            is AisleSettingsAction.NewAisleDraftChanged -> setState {
                copy(newAisleDraft = action.value)
            }

            AisleSettingsAction.AddAisle -> {
                val name = state.value.newAisleDraft.trim()
                if (name.isEmpty()) return
                // Taslak **iyimser** temizlenir: yazma düşerse etki gönderilir
                // ama kullanıcı yazdığını kaybetmemeli diye geri yazılır.
                setState { copy(newAisleDraft = "") }
                launchCatching(
                    dispatchers.io,
                    onError = {
                        setState { copy(newAisleDraft = name) }
                        sendEffect(AisleSettingsEffect.OperationFailed)
                    },
                ) { aisleRepository.addAisle(name) }
            }

            is AisleSettingsAction.StartRename -> setState {
                copy(
                    renamingAisleId = action.aisleId,
                    // Taslak görünen adla değil **kullanıcının verdiği** adla
                    // başlar: yerleşik bir reyonda alan boş açılır ve
                    // yerelleştirilmiş ad ipucu olarak kalır. Görünen adla
                    // doldurulsaydı kullanıcı hiçbir şey yazmadan kaydettiğinde
                    // çevrilebilir ad, çevrilemez bir sabite dönüşürdü.
                    renameDraft = aisleById(action.aisleId)?.customName.orEmpty(),
                )
            }

            is AisleSettingsAction.RenameDraftChanged -> setState { copy(renameDraft = action.value) }

            AisleSettingsAction.ConfirmRename -> {
                val id = state.value.renamingAisleId ?: return
                val name = state.value.renameDraft.trim()
                if (name.isEmpty()) return
                setState { copy(renamingAisleId = null, renameDraft = "") }
                write { aisleRepository.rename(id, name) }
            }

            AisleSettingsAction.ResetNameToDefault -> {
                val id = state.value.renamingAisleId ?: return
                setState { copy(renamingAisleId = null, renameDraft = "") }
                write { aisleRepository.rename(id, null) }
            }

            AisleSettingsAction.CancelRename -> setState {
                copy(renamingAisleId = null, renameDraft = "")
            }

            is AisleSettingsAction.RequestDelete -> setState {
                copy(pendingDeleteAisleId = action.aisleId)
            }

            AisleSettingsAction.ConfirmDelete -> {
                val id = state.value.pendingDeleteAisleId ?: return
                setState { copy(pendingDeleteAisleId = null) }
                write { aisleRepository.delete(id) }
            }

            AisleSettingsAction.CancelDelete -> setState { copy(pendingDeleteAisleId = null) }

            is AisleSettingsAction.StartMerge -> setState { copy(mergingAisleId = action.aisleId) }

            is AisleSettingsAction.ConfirmMerge -> {
                val sourceId = state.value.mergingAisleId ?: return
                setState { copy(mergingAisleId = null) }
                write { aisleRepository.merge(sourceId, action.targetId) }
            }

            AisleSettingsAction.CancelMerge -> setState { copy(mergingAisleId = null) }
        }
    }

    /**
     * Tek adım taşıma (erişilebilir sıralama).
     *
     * Yeni sıra **görüntülenen** listeden hesaplanır ve deponun `reorder`'ına
     * bütün hâlinde verilir; yani sürükleme ile aynı yolu kullanır. "Diğer"
     * taşınmaz ve taşınabilir olanların dışına da itilemez: sıralama listesi
     * `isMovable` olanlarla sınırlı tutulur.
     */
    private fun move(aisleId: String, offset: Int) {
        val movable = state.value.aisles.filter { it.isMovable }
        val index = movable.indexOfFirst { it.id == aisleId }
        val target = index + offset
        if (index < 0 || target !in movable.indices) return

        val reordered = movable.toMutableList().apply { add(target, removeAt(index)) }
        // "Diğer" sona eklenir: `ordering` sütunu da görüntüyle tutarlı kalsın.
        val ids = reordered.map { it.id } + state.value.aisles.filterNot { it.isMovable }.map { it.id }
        write { aisleRepository.reorder(ids) }
    }

    private fun write(operation: suspend () -> Unit) {
        launchCatching(
            dispatchers.io,
            onError = { sendEffect(AisleSettingsEffect.OperationFailed) },
            block = operation,
        )
    }

    /**
     * Korunanlar yalnız kullanıcının **yazdığı** taslaklar ve hangi reyonun
     * düzenlendiği. Hepsi Bundle'a sığan ilkel tipler (ADR-0014 Karar 3).
     *
     * Bilinçli olarak korunmayanlar:
     * - [AisleSettingsUiState.aisles]: Room'dan gelir, açılışta yeniden akar.
     * - [AisleSettingsUiState.isLoading]: o akış süreçle birlikte öldü.
     * - [AisleSettingsUiState.pendingDeleteAisleId]: geri alınamaz bir işlemin
     *   onayı. Süreç ölümünden sonra kullanıcının karşısına kendiliğinden açılan
     *   bir silme diyaloğu çıkmamalı — onay, o an verilmiş olmalı (Karar 2).
     * - [AisleSettingsUiState.mergingAisleId]: aynı gerekçe, aynı biçimde
     *   yıkıcı bir seçim.
     */
    override fun onStateChanged(state: AisleSettingsUiState) {
        savedState[KEY_NEW_AISLE_DRAFT] = state.newAisleDraft
        savedState[KEY_RENAMING_AISLE_ID] = state.renamingAisleId
        savedState[KEY_RENAME_DRAFT] = state.renameDraft
    }
}

private const val KEY_NEW_AISLE_DRAFT = "aisle_settings_new_draft"
private const val KEY_RENAMING_AISLE_ID = "aisle_settings_renaming_id"
private const val KEY_RENAME_DRAFT = "aisle_settings_rename_draft"

private fun SavedStateHandle.restoredAisleSettingsState(): AisleSettingsUiState =
    AisleSettingsUiState(
        newAisleDraft = get<String>(KEY_NEW_AISLE_DRAFT).orEmpty(),
        renamingAisleId = get<String>(KEY_RENAMING_AISLE_ID),
        renameDraft = get<String>(KEY_RENAME_DRAFT).orEmpty(),
    )

