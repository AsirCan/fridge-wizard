package com.fridgewizard.app.presentation.aisles

import com.fridgewizard.app.core.model.ShoppingAisle
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Reyon yönetimi ekranının MVI sözleşmesi (issue #154).
 *
 * Ekran, alışveriş listesinin **sırasını** ve **adlarını** yönetir; kalemlere
 * hiç dokunmaz. Sıralama burada verilir, gruplama orada uygulanır.
 */
data class AisleSettingsUiState(
    val isLoading: Boolean = true,
    val aisles: List<ShoppingAisle> = emptyList(),
    /** Yeni reyon adı taslağı; süreç ölümünde korunur. */
    val newAisleDraft: String = "",
    /** Yeniden adlandırma açık olan reyon; `null` ise kapalı. */
    val renamingAisleId: String? = null,
    /** Yeniden adlandırma taslağı; süreç ölümünde korunur. */
    val renameDraft: String = "",
    /** Silme onayı beklenen reyon; `null` ise diyalog kapalı. */
    val pendingDeleteAisleId: String? = null,
    /** Birleştirme kaynağı seçilmiş reyon; `null` ise sayfa kapalı. */
    val mergingAisleId: String? = null,
) : UiState {

    /** Boş ya da yalnız boşluktan oluşan ad kaydedilmez. */
    val canAddNewAisle: Boolean get() = newAisleDraft.isNotBlank()
    val canSaveRename: Boolean get() = renameDraft.isNotBlank()

    fun aisleById(id: String?): ShoppingAisle? = aisles.firstOrNull { it.id == id }

    /**
     * Birleştirme hedefi olabilecek reyonlar: kaynağın kendisi dışındaki hepsi.
     *
     * Hedef yerleşik olabilir — kaybolan taraf kaynaktır, hedef değil.
     */
    fun mergeTargetsFor(sourceId: String): List<ShoppingAisle> =
        aisles.filterNot { it.id == sourceId }
}

sealed interface AisleSettingsAction : UiAction {
    /** Sürükleme bittiğinde tüm sıra tek seferde yazılır. */
    data class Reorder(val idsInOrder: List<String>) : AisleSettingsAction

    /**
     * Tek adımlık taşıma: TalkBack ve klavye için.
     *
     * Sürükleme bir işaretleme cihazı varsayar; erişilebilirlik kapısının
     * göremediği ama gerçek kullanıcının duvara tosladığı yer tam olarak
     * burasıdır. Aynı işi yapan bir "yukarı/aşağı taşı" eylemi şart.
     */
    data class MoveUp(val aisleId: String) : AisleSettingsAction
    data class MoveDown(val aisleId: String) : AisleSettingsAction

    data class NewAisleDraftChanged(val value: String) : AisleSettingsAction
    data object AddAisle : AisleSettingsAction

    data class StartRename(val aisleId: String) : AisleSettingsAction
    data class RenameDraftChanged(val value: String) : AisleSettingsAction
    data object ConfirmRename : AisleSettingsAction
    /** Yerleşik reyonu yerelleştirilmiş varsayılan adına döndürür. */
    data object ResetNameToDefault : AisleSettingsAction
    data object CancelRename : AisleSettingsAction

    data class RequestDelete(val aisleId: String) : AisleSettingsAction
    data object ConfirmDelete : AisleSettingsAction
    data object CancelDelete : AisleSettingsAction

    data class StartMerge(val aisleId: String) : AisleSettingsAction
    data class ConfirmMerge(val targetId: String) : AisleSettingsAction
    data object CancelMerge : AisleSettingsAction
}

sealed interface AisleSettingsEffect : UiEffect {
    data object OperationFailed : AisleSettingsEffect
}
