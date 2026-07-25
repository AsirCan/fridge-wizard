package com.fridgewizard.app.presentation.recipes

import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.EpochClock
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.app.core.common.ValidationCode
import com.fridgewizard.app.core.common.onFailure
import com.fridgewizard.app.core.common.onSuccess
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeRequest
import com.fridgewizard.app.domain.model.ShoppingListItem
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.RecipeSessionRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.domain.usecase.GenerateRecipeUseCase
import com.fridgewizard.app.presentation.common.RecipeLanguageProvider
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Oturumdaki doğrulanmış malzemelerden tarif üretir. Tarif dili
 * önceliği: kullanıcının kayıtlı tercihi → cihaz dili. Kaydetme ve
 * alışveriş listesi, Room destekli çevrimdışı depolara yapılır.
 */
@HiltViewModel
class RecipesViewModel @Inject constructor(
    private val generateRecipe: GenerateRecipeUseCase,
    private val session: RecipeSessionRepository,
    private val savedRecipeRepository: SavedRecipeRepository,
    private val shoppingListRepository: ShoppingListRepository,
    private val userPreferences: UserPreferencesRepository,
    private val historyRepository: RecipeHistoryRepository,
    private val dispatchers: DispatcherProvider,
    private val languageProvider: RecipeLanguageProvider,
    private val idGenerator: IdGenerator,
    private val clock: EpochClock,
) : MviViewModel<RecipesUiState, RecipesAction, RecipesEffect>(RecipesUiState()) {

    init {
        generate()
    }

    override fun onAction(action: RecipesAction) {
        when (action) {
            RecipesAction.Retry -> generate()
            RecipesAction.SaveRecipe -> save()
            RecipesAction.AddMissingToShoppingList -> addMissingToShoppingList()
        }
    }

    private fun generate() {
        if (state.value.isLoading) return
        val input = session.pendingInput.value
        if (input == null) {
            // Ekrana geçerli oturum girdisi olmadan gelindi (ör. süreç yeniden doğdu).
            setState { copy(error = AppError.Validation(ValidationCode.EMPTY_INGREDIENTS)) }
            return
        }
        setState { copy(isLoading = true, error = null, isSaved = false, isAddedToShoppingList = false) }
        viewModelScope.launch(dispatchers.io) {
            val language = userPreferences.preferredRecipeLanguage.first() ?: languageProvider.current()
            val request = RecipeRequest(
                ingredients = input.ingredients,
                language = language,
                servings = input.servings,
                maxTimeMinutes = input.maxTimeMinutes,
                dietTags = userPreferences.dietTags.first().toList(),
                allergens = userPreferences.allergens.first(),
                cuisine = userPreferences.preferredCuisine.first(),
            )
            generateRecipe(request)
                .onSuccess { recipe ->
                    recordHistory(recipe)
                    setState { copy(isLoading = false, recipe = recipe, error = null) }
                }
                .onFailure { error ->
                    setState { copy(isLoading = false, error = error) }
                }
        }
    }

    /** Geçmiş bir kolaylıktır: kalıcılık hatası tarif akışını asla bozmaz. */
    private suspend fun recordHistory(recipe: Recipe) {
        try {
            historyRepository.record(recipe)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        }
    }

    private fun save() {
        val recipe = state.value.recipe ?: return
        if (state.value.isSaving || state.value.isSaved) return
        setState { copy(isSaving = true) }
        viewModelScope.launch(dispatchers.io) {
            try {
                savedRecipeRepository.save(recipe)
                setState { copy(isSaving = false, isSaved = true) }
                sendEffect(RecipesEffect.RecipeSaved)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                setState { copy(isSaving = false) }
                sendEffect(RecipesEffect.SaveFailed)
            }
        }
    }

    private fun addMissingToShoppingList() {
        val recipe = state.value.recipe ?: return
        if (recipe.missingIngredients.isEmpty()) return
        if (state.value.isAddingToShoppingList || state.value.isAddedToShoppingList) return
        setState { copy(isAddingToShoppingList = true) }
        viewModelScope.launch(dispatchers.io) {
            try {
                shoppingListRepository.addItemsMerging(recipe.toShoppingListItems())
                setState { copy(isAddingToShoppingList = false, isAddedToShoppingList = true) }
                sendEffect(RecipesEffect.AddedToShoppingList)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                setState { copy(isAddingToShoppingList = false) }
                sendEffect(RecipesEffect.AddToShoppingListFailed)
            }
        }
    }

    private fun Recipe.toShoppingListItems(): List<ShoppingListItem> {
        val now = clock.nowMillis()
        return missingIngredients.map { ingredient ->
            ShoppingListItem(
                id = idGenerator.newId(),
                name = ingredient.name,
                quantity = ingredient.quantity,
                unit = ingredient.unit,
                sourceRecipeTitle = title,
                addedAtEpochMillis = now,
            )
        }
    }
}
