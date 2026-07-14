package com.fridgewizard.app.presentation.recipes

import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.onFailure
import com.fridgewizard.app.core.common.onSuccess
import com.fridgewizard.app.domain.model.Ingredient
import com.fridgewizard.app.domain.model.MeasurementUnit
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.model.RecipeRequest
import com.fridgewizard.app.domain.usecase.GenerateRecipeUseCase
import com.fridgewizard.app.presentation.common.RecipeLanguageProvider
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltViewModel
class RecipesViewModel @Inject constructor(
    private val generateRecipe: GenerateRecipeUseCase,
    private val dispatchers: DispatcherProvider,
    private val languageProvider: RecipeLanguageProvider,
) : MviViewModel<RecipesUiState, RecipesAction, RecipesEffect>(RecipesUiState()) {

    override fun onAction(action: RecipesAction) {
        when (action) {
            RecipesAction.GenerateSampleRecipe -> generateSample()
        }
    }

    private fun generateSample() {
        if (state.value.isLoading) return
        setState { copy(isLoading = true, error = null) }
        viewModelScope.launch(dispatchers.io) {
            val result = generateRecipe(sampleRequest(languageProvider.current()))
            result
                .onSuccess { recipe -> setState { copy(isLoading = false, recipe = recipe, error = null) } }
                .onFailure { error -> setState { copy(isLoading = false, error = error) } }
        }
    }

    private fun sampleRequest(language: RecipeLanguage) = RecipeRequest(
        ingredients = listOf(
            Ingredient(
                id = "ing-sample-egg",
                name = if (language == RecipeLanguage.TURKISH) "yumurta" else "egg",
                quantity = 3.0,
                unit = MeasurementUnit.PIECE,
            ),
            Ingredient(
                id = "ing-sample-tomato",
                name = if (language == RecipeLanguage.TURKISH) "domates" else "tomato",
                quantity = 2.0,
                unit = MeasurementUnit.PIECE,
            ),
        ),
        language = language,
        servings = 2,
    )
}
