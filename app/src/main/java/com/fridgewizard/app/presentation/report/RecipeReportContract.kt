package com.fridgewizard.app.presentation.report

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState
import com.fridgewizard.shared.contract.ReportReason

/**
 * AI içerik bildirimi alt sayfasının MVI sözleşmesi (issue #235, ADR-0025).
 *
 * Durum [RecipeReportViewModel] içinde `SavedStateHandle` ile korunur; ekran
 * döndürme veya süreç ölümünde açık sayfa, seçilen neden ve yorum kaybolmaz.
 */
data class RecipeReportUiState(
    /** Bu bildirim durumunun ait olduğu tarif kimliği; değişirse durum sıfırlanır. */
    val recipeId: String? = null,
    val isSheetOpen: Boolean = false,
    val selectedReason: ReportReason? = null,
    val comment: String = "",
    val isSubmitting: Boolean = false,
    val error: AppError? = null,
    val isSubmitted: Boolean = false,
    val showHideConfirmDialog: Boolean = false,
) : UiState {

    /** Neden seçilmeden, gönderim sürerken veya gönderim tamamlanmışken pasiftir. */
    val canSubmit: Boolean
        get() = selectedReason != null && !isSubmitting && !isSubmitted

    /** Açık bildirim durumu belirtilen tarife ait mi (bağlanmamış varsayılan hâl uyumlu). */
    fun matchesRecipe(id: String): Boolean = recipeId == null || recipeId == id
}

sealed interface RecipeReportAction : UiAction {
    /**
     * Bildirim durumunu ekranda gösterilen tarif kimliğine bağlar (issue #235).
     *
     * Süreç ölümünden sonra geri yüklenemeyen bir tarif yerine yeni bir tarif
     * üretildiğinde eski tarifin `isSubmitted` / açık sayfa durumu yeni tarife
     * taşınmaz; kimlik değiştiğinde durum sıfırlanır.
     */
    data class BindRecipe(val recipeId: String) : RecipeReportAction

    /** Bildirim alt sayfasını temiz bir taslakla açar. */
    data object Open : RecipeReportAction

    /** Alt sayfayı (ve varsa onay iletişim kutusunu) kapatır; süren isteği iptal eder. */
    data object Dismiss : RecipeReportAction

    /** Tek seçimli neden listesinden bir neden seçer. */
    data class SelectReason(val reason: ReportReason) : RecipeReportAction

    /** İsteğe bağlı yorum metnini günceller (en fazla 500 karakter). */
    data class CommentChanged(val comment: String) : RecipeReportAction

    /** Bildirimi sunucuya gönderir (veya hata sonrası yeniden dener). */
    data class Submit(val recipe: Recipe) : RecipeReportAction

    /** Geçmiş/kayıtlı ekranda "Tarifi gizle" seçildiğinde silme onayını açar. */
    data object RequestHideConfirmation : RecipeReportAction

    /** Silme onay iletişim kutusunu kapatır. */
    data object DismissHideConfirmation : RecipeReportAction
}

sealed interface RecipeReportEffect : UiEffect
