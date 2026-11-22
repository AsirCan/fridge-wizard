package com.fridgewizard.app.presentation.saved

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.model.SavedRecipe
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.presentation.mvi.MviViewModel
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState
import com.fridgewizard.app.presentation.navigation.SavedRecipeDetailRoute
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Kayıtlı tarif detayının durumu (issue #34).
 *
 * [recipe] `null` iken [isLoading] false ise kayıt silinmiş demektir —
 * ekran "bulunamadı" durumunu çizer.
 */
data class SavedRecipeDetailUiState(
    val isLoading: Boolean = true,
    val recipe: SavedRecipe? = null,
    val userAllergens: List<String> = emptyList(),
) : UiState

sealed interface SavedRecipeDetailAction : UiAction {
    /** Onay sonrası kayıtlı tarifi mevcut silme yoluyla siler (issue #235). */
    data object DeleteRecipe : SavedRecipeDetailAction
}

sealed interface SavedRecipeDetailEffect : UiEffect {
    data object RecipeDeleted : SavedRecipeDetailEffect
    data object DeleteFailed : SavedRecipeDetailEffect
}

/**
 * Detay ekranı kendi tek satırlık kaynağını gözlemler.
 *
 * Önceden `SavedRecipesViewModel`'i paylaşıyor ve tarifi state'teki tam
 * listeden `firstOrNull { }` ile buluyordu. Liste pencerelendiğinde (issue
 * #34) o liste artık state'te olmadığı için bu yol kırıldı; detay ekranı
 * kimliğiyle doğrudan `WHERE id = :id` sorgusuna bağlandı. Yan faydası:
 * detay için tüm tabloyu yüklemek zaten gereksizdi.
 */
@HiltViewModel
class SavedRecipeDetailViewModel @Inject constructor(
    private val savedRecipeRepository: SavedRecipeRepository,
    userPreferences: UserPreferencesRepository,
    private val dispatchers: DispatcherProvider,
    savedStateHandle: SavedStateHandle,
) : MviViewModel<SavedRecipeDetailUiState, SavedRecipeDetailAction, SavedRecipeDetailEffect>(
    SavedRecipeDetailUiState(),
) {

    private val recipeId: String =
        savedStateHandle.toRoute<SavedRecipeDetailRoute>().recipeId

    init {
        viewModelScope.launch(dispatchers.io) {
            savedRecipeRepository.observeSavedRecipe(recipeId).collect { saved ->
                setState { copy(isLoading = false, recipe = saved) }
            }
        }
        viewModelScope.launch(dispatchers.io) {
            userPreferences.allergens
                .catch { /* DataStore okuma hatası tarif detayını bozmaz. */ }
                .collect { allergens ->
                    setState { copy(userAllergens = allergens) }
                }
        }
    }

    override fun onAction(action: SavedRecipeDetailAction) {
        when (action) {
            SavedRecipeDetailAction.DeleteRecipe -> delete()
        }
    }

    private fun delete() {
        launchCatching(
            dispatchers.io,
            onError = { sendEffect(SavedRecipeDetailEffect.DeleteFailed) },
        ) {
            savedRecipeRepository.delete(recipeId)
            sendEffect(SavedRecipeDetailEffect.RecipeDeleted)
        }
    }
}
