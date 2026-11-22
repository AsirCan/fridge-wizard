package com.fridgewizard.app.presentation.report

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.onFailure
import com.fridgewizard.app.core.common.onSuccess
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.domain.repository.RecipeReportRepository
import com.fridgewizard.app.presentation.mvi.MviViewModel
import com.fridgewizard.shared.contract.ReportReason
import com.fridgewizard.shared.contract.ReportRequestLimits
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job

/**
 * AI içerik bildirimi akışını yönetir (issue #235, ADR-0025).
 *
 * Yapılandırma değişikliği ve süreç ölümünde açık sayfa durumu, seçilen neden,
 * yorum taslağı, başarı ekranı ve silme onay kutusu `SavedStateHandle` ile
 * korunur. `isSubmitting` ve geçici ağ hataları süreç ölümünde kilitlenmeyi
 * önlemek için bilerek saklanmaz (ADR-0014).
 */
@HiltViewModel
class RecipeReportViewModel @Inject constructor(
    private val reportRepository: RecipeReportRepository,
    private val dispatchers: DispatcherProvider,
    private val savedState: SavedStateHandle,
) : MviViewModel<RecipeReportUiState, RecipeReportAction, RecipeReportEffect>(
    savedState.restoredReportState(),
) {

    private var submitJob: Job? = null

    override fun onStateChanged(state: RecipeReportUiState) {
        savedState[KEY_RECIPE_ID] = state.recipeId
        savedState[KEY_IS_SHEET_OPEN] = state.isSheetOpen
        savedState[KEY_SELECTED_REASON] = state.selectedReason?.name
        savedState[KEY_COMMENT] = state.comment
        savedState[KEY_IS_SUBMITTED] = state.isSubmitted
        savedState[KEY_SHOW_HIDE_CONFIRM] = state.showHideConfirmDialog
    }

    override fun onAction(action: RecipeReportAction) {
        when (action) {
            is RecipeReportAction.BindRecipe -> bindRecipe(action.recipeId)
            RecipeReportAction.Open -> open()
            RecipeReportAction.Dismiss -> dismiss()
            is RecipeReportAction.SelectReason -> selectReason(action.reason)
            is RecipeReportAction.CommentChanged -> updateComment(action.comment)
            is RecipeReportAction.Submit -> submit(action.recipe)
            RecipeReportAction.RequestHideConfirmation -> requestHideConfirmation()
            RecipeReportAction.DismissHideConfirmation -> setState { copy(showHideConfirmDialog = false) }
        }
    }

    private fun bindRecipe(recipeId: String) {
        val current = state.value
        if (current.recipeId == recipeId) return
        val hasActiveOrPersistedState = current.isSheetOpen ||
            current.selectedReason != null ||
            current.comment.isNotEmpty() ||
            current.isSubmitting ||
            current.error != null ||
            current.isSubmitted ||
            current.showHideConfirmDialog
        if (current.recipeId == null && !hasActiveOrPersistedState) {
            setState { copy(recipeId = recipeId) }
            return
        }
        submitJob?.cancel()
        submitJob = null
        setState { RecipeReportUiState(recipeId = recipeId) }
    }

    private fun open() {
        if (state.value.isSheetOpen) return
        val currentRecipeId = state.value.recipeId
        setState {
            RecipeReportUiState(recipeId = currentRecipeId, isSheetOpen = true)
        }
    }

    private fun dismiss() {
        submitJob?.cancel()
        submitJob = null
        val currentRecipeId = state.value.recipeId
        setState { RecipeReportUiState(recipeId = currentRecipeId) }
    }

    private fun selectReason(reason: ReportReason) {
        val current = state.value
        if (current.isSubmitting || current.isSubmitted) return
        setState { copy(selectedReason = reason, error = null) }
    }

    private fun updateComment(raw: String) {
        val current = state.value
        if (current.isSubmitting || current.isSubmitted) return
        setState {
            copy(
                comment = raw.take(ReportRequestLimits.MAX_COMMENT_LENGTH),
                error = null,
            )
        }
    }

    private fun requestHideConfirmation() {
        if (!state.value.isSubmitted) return
        setState { copy(showHideConfirmDialog = true) }
    }

    private fun submit(recipe: Recipe) {
        val current = state.value
        if (current.recipeId != null && current.recipeId != recipe.id) {
            submitJob?.cancel()
            submitJob = null
            setState { RecipeReportUiState(recipeId = recipe.id) }
            return
        }
        val reason = current.selectedReason ?: return
        // Çift gönderim engeli: istek sürerken veya başarı sonrası ikinci çağrı yutulur.
        if (current.isSubmitting || current.isSubmitted) return

        val comment = current.comment.trim().takeIf { it.isNotEmpty() }
        setState { copy(recipeId = recipe.id, isSubmitting = true, error = null) }
        submitJob = launchCatching(
            dispatchers.io,
            onError = {
                setState { copy(isSubmitting = false, error = AppError.Unknown()) }
            },
        ) {
            val result = reportRepository.report(
                recipe = recipe,
                reason = reason,
                comment = comment,
            )
            result
                .onSuccess {
                    setState {
                        copy(
                            isSubmitting = false,
                            error = null,
                            isSubmitted = true,
                        )
                    }
                }
                .onFailure { error ->
                    setState {
                        copy(
                            isSubmitting = false,
                            error = error,
                        )
                    }
                }
        }
    }
}

private const val KEY_RECIPE_ID = "report_recipe_id"
private const val KEY_IS_SHEET_OPEN = "report_is_sheet_open"
private const val KEY_SELECTED_REASON = "report_selected_reason"
private const val KEY_COMMENT = "report_comment"
private const val KEY_IS_SUBMITTED = "report_is_submitted"
private const val KEY_SHOW_HIDE_CONFIRM = "report_show_hide_confirm"

private fun SavedStateHandle.restoredReportState(): RecipeReportUiState = RecipeReportUiState(
    recipeId = get<String>(KEY_RECIPE_ID),
    isSheetOpen = get<Boolean>(KEY_IS_SHEET_OPEN) ?: false,
    selectedReason = ReportReason.fromWire(get<String>(KEY_SELECTED_REASON)),
    comment = get<String>(KEY_COMMENT).orEmpty().take(ReportRequestLimits.MAX_COMMENT_LENGTH),
    isSubmitted = get<Boolean>(KEY_IS_SUBMITTED) ?: false,
    showHideConfirmDialog = get<Boolean>(KEY_SHOW_HIDE_CONFIRM) ?: false,
)
