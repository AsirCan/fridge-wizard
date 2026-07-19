package com.fridgewizard.app.presentation.settings

import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Ayarlar ekranının MVI sözleşmesi. [preferredLanguage] null ise
 * tarif dili cihaz diline göre seçilir. Diyet etiketleri ve alerjenler
 * her tarif isteğine yansıtılır (Faz 6b F1).
 */
data class SettingsUiState(
    val isLoading: Boolean = true,
    val preferredLanguage: RecipeLanguage? = null,
    val dietTags: Set<String> = emptySet(),
    val allergens: List<String> = emptyList(),
    val allergenDraft: String = "",
    val isAllergenLimitReached: Boolean = false,
) : UiState

sealed interface SettingsAction : UiAction {
    data class SetPreferredLanguage(val language: RecipeLanguage?) : SettingsAction
    data class ToggleDietTag(val tag: String) : SettingsAction
    data class UpdateAllergenDraft(val value: String) : SettingsAction
    data object AddAllergen : SettingsAction
    data class RemoveAllergen(val allergen: String) : SettingsAction
}

sealed interface SettingsEffect : UiEffect
