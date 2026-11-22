package com.fridgewizard.app.presentation.recipes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.EpochClock
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.app.core.common.onFailure
import com.fridgewizard.app.core.common.onSuccess
import com.fridgewizard.app.core.model.PendingRecipeInput
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipePersonalization
import com.fridgewizard.app.core.model.RecipeRequest
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.domain.repository.AccountRepository
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.RecipeSessionRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.domain.usecase.GenerateRecipeUseCase
import com.fridgewizard.app.presentation.account.GoogleSignInAvailability
import com.fridgewizard.app.presentation.common.RecipeLanguageProvider
import com.fridgewizard.app.presentation.common.SavedStateCodec
import com.fridgewizard.app.presentation.mvi.MviViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Oturumdaki doğrulanmış malzemelerden tarif üretir. Tarif dili
 * önceliği: kullanıcının kayıtlı tercihi → cihaz dili. Kaydetme ve
 * alışveriş listesi, Room destekli çevrimdışı depolara yapılır.
 *
 * Süreç ölümünde üretilmiş tarif **yeniden istenmez** (issue #16, ADR-0014):
 * her başarılı üretim zaten geçmişe yazılıyor, dönüşte oradan kimliğiyle
 * okunur. Yeniden üretmek hem para hem saniyeler harcar, üstelik AI aynı
 * girdiye başka bir tarif dönebildiği için kullanıcı okuduğu tarifi kaybederdi.
 */
@HiltViewModel
class RecipesViewModel @Inject constructor(
    private val generateRecipe: GenerateRecipeUseCase,
    private val session: RecipeSessionRepository,
    private val savedRecipeRepository: SavedRecipeRepository,
    private val shoppingListRepository: ShoppingListRepository,
    private val userPreferences: UserPreferencesRepository,
    private val historyRepository: RecipeHistoryRepository,
    private val accountRepository: AccountRepository,
    private val signInAvailability: GoogleSignInAvailability,
    private val dispatchers: DispatcherProvider,
    private val languageProvider: RecipeLanguageProvider,
    private val idGenerator: IdGenerator,
    private val clock: EpochClock,
    private val savedState: SavedStateHandle,
) : MviViewModel<RecipesUiState, RecipesAction, RecipesEffect>(RecipesUiState()) {

    /**
     * Kayıtlı bayraklar, **ilk** durum değişiminden önce okunur.
     *
     * Bu sıra bir hatayla öğrenildi: geri yükleme "yükleniyor" durumuna geçerek
     * başlıyordu ve [onStateChanged] o anki (varsayılan) bayrakları handle'ın
     * üzerine yazıyordu — ekran, kullanıcının kaydettiği tarifi kaydedilmemiş
     * gösteriyordu. Okuma ile yazmanın arasına hiçbir `setState` girmemeli.
     */
    private val restoredIsSaved: Boolean = savedState[KEY_IS_SAVED] ?: false
    private val restoredIsAddedToShoppingList: Boolean = savedState[KEY_IS_ADDED_TO_SHOPPING_LIST] ?: false
    private val restoredShowSignInOffer: Boolean = savedState[KEY_SHOW_SIGN_IN_OFFER] ?: false
    private val restoredShowSaveSheet: Boolean = savedState[KEY_SHOW_SAVE_SHEET] ?: false
    private val restoredIsUnsavedNoticeDismissed: Boolean =
        savedState[KEY_IS_UNSAVED_NOTICE_DISMISSED] ?: false

    /** Süren üretim/geri yükleme işi; "Vazgeç" bunu iptal eder. */
    private var generationJob: Job? = null

    /** Uzama notu zamanlayıcısı; yanıt, hata ve iptalde durdurulur. */
    private var takingLongJob: Job? = null

    /** Tercih deposundan en son okunan reddedilmiş tarif kimlikleri. */
    private var lastObservedDismissedIds: Set<String>? = null

    init {
        viewModelScope.launch(dispatchers.io) {
            userPreferences.allergens
                .catch { /* DataStore okuma hatası tarif akışını bozmaz. */ }
                .collect { allergens ->
                    setState { copy(userAllergens = allergens) }
                }
        }
        viewModelScope.launch(dispatchers.io) {
            userPreferences.dismissedUnsavedRecipeIds
                .catch { /* DataStore okuma hatası tarif akışını bozmaz. */ }
                .collect { dismissedIds ->
                    val currentRecipeId = state.value.recipe?.id
                    if (currentRecipeId != null) {
                        if (currentRecipeId in dismissedIds) {
                            setState { copy(isUnsavedNoticeDismissed = true) }
                        } else if (lastObservedDismissedIds?.contains(currentRecipeId) == true) {
                            setState { copy(isUnsavedNoticeDismissed = false) }
                        }
                    }
                    lastObservedDismissedIds = dismissedIds
                }
        }
        val restoredRecipeId = savedState.get<String>(KEY_RECIPE_ID)
        if (restoredRecipeId == null) {
            generate()
        } else {
            restoreFromHistory(restoredRecipeId)
        }
    }

    override fun onStateChanged(state: RecipesUiState) {
        savedState[KEY_RECIPE_ID] = state.recipe?.id
        savedState[KEY_IS_SAVED] = state.isSaved
        savedState[KEY_IS_ADDED_TO_SHOPPING_LIST] = state.isAddedToShoppingList
        savedState[KEY_SHOW_SIGN_IN_OFFER] = state.showSignInOffer
        savedState[KEY_SHOW_SAVE_SHEET] = state.showSaveSheet
        savedState[KEY_IS_UNSAVED_NOTICE_DISMISSED] = state.isUnsavedNoticeDismissed
    }

    override fun onAction(action: RecipesAction) {
        when (action) {
            RecipesAction.Retry -> generate()
            RecipesAction.CancelGeneration -> cancelGeneration()
            RecipesAction.OpenSaveSheet -> openSaveSheet()
            RecipesAction.DismissSaveSheet -> setState { copy(showSaveSheet = false) }
            is RecipesAction.SaveRecipe -> save(action.personalization)
            RecipesAction.AddMissingToShoppingList -> addMissingToShoppingList()
            RecipesAction.SignInOfferAccepted -> {
                setState { copy(showSignInOffer = false) }
                sendEffect(RecipesEffect.OpenAccount)
            }
            RecipesAction.SignInOfferDismissed -> {
                setState { copy(showSignInOffer = false) }
            }
            RecipesAction.DismissUnsavedNotice -> dismissUnsavedNotice()
            RecipesAction.HideReportedRecipe -> hideReportedRecipe()
        }
    }

    /**
     * Süreç ölümünden dönüş: tarif geçmişten okunur.
     *
     * Geçmiş kaydı en iyi çabadır ([recordHistory] hatayı yutar) ve kullanıcı
     * arada geçmişi temizlemiş olabilir. Bulunamazsa tek dürüst seçenek yeniden
     * üretmektir — sessizce boş ekran göstermek değil.
     */
    private fun restoreFromHistory(recipeId: String) {
        setState { copy(isLoading = true) }
        generationJob = viewModelScope.launch(dispatchers.io) {
            val restored = runCatching { historyRepository.observeHistory().first() }
                .getOrNull()
                ?.firstOrNull { it.recipe.id == recipeId }
                ?.recipe

            if (restored == null) {
                setState { copy(isLoading = false) }
                generate()
                return@launch
            }
            val noticeDismissed = restoredIsUnsavedNoticeDismissed || isUnsavedNoticeDismissed(restored.id)
            setState {
                copy(
                    isLoading = false,
                    recipe = restored,
                    error = null,
                    isSaved = restoredIsSaved,
                    isAddedToShoppingList = restoredIsAddedToShoppingList,
                    showSignInOffer = restoredShowSignInOffer,
                    showSaveSheet = restoredShowSaveSheet && !restoredIsSaved,
                    isUnsavedNoticeDismissed = noticeDismissed,
                )
            }
        }
    }

    /**
     * Üretim girdisi: önce bellek içi oturum, o boşsa süreç ölümünden önce
     * kaydedilen kopya. Oturum deposu süreç ömürlüdür (tasarım kararı,
     * ADR-0003); "yeniden dene" düğmesinin ölümden sonra da çalışması için
     * girdinin bir kopyası ekranın kendi kayıtlı durumunda tutulur.
     */
    private fun pendingInput(): PendingRecipeInput? {
        val fromSession = session.pendingInput.value
        if (fromSession != null) {
            savedState[KEY_PENDING_INPUT] = SavedStateCodec.encodePendingInput(fromSession)
            return fromSession
        }
        return SavedStateCodec.decodePendingInput(savedState[KEY_PENDING_INPUT])
    }

    private fun generate() {
        if (state.value.isLoading) return
        val input = pendingInput()
        if (input == null) {
            // Ekrana geçerli oturum girdisi olmadan gelindi (ör. süreç yeniden doğdu).
            setState { copy(error = AppError.Validation(ValidationCode.EMPTY_INGREDIENTS)) }
            return
        }
        setState {
            copy(
                isLoading = true,
                error = null,
                isSaved = false,
                isAddedToShoppingList = false,
                showSignInOffer = false,
                showSaveSheet = false,
                isUnsavedNoticeDismissed = false,
                // İstek henüz kurulmadı: yalnız malzeme sayısı gerçekten biliniyor.
                loadingInput = LoadingInputSummary(ingredientCount = input.ingredients.size),
                loadingPhase = LoadingPhase.Preparing,
                isTakingLong = false,
            )
        }
        startTakingLongTimer()
        generationJob = viewModelScope.launch(dispatchers.io) {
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
            // Girdi gerçekten okundu ve isteğe eklendi: ekranda geri yansıtılan
            // özet, isteğe giren değerlerin kendisidir (uydurma satır yok).
            setState {
                copy(
                    loadingInput = LoadingInputSummary(
                        ingredientCount = request.ingredients.size,
                        allergens = request.allergens,
                        cuisine = request.cuisine,
                    ),
                    loadingPhase = LoadingPhase.RequestSent,
                )
            }
            val result = generateRecipe(request)
            // İptal edilmişse sonuç (ya da iptali sarmalayan hata) durumu bozmasın.
            ensureActive()
            takingLongJob?.cancel()
            result
                .onSuccess { recipe ->
                    recordHistory(recipe)
                    val noticeDismissed = isUnsavedNoticeDismissed(recipe.id)
                    setState {
                        copy(
                            isLoading = false,
                            recipe = recipe,
                            error = null,
                            isTakingLong = false,
                            isUnsavedNoticeDismissed = noticeDismissed,
                        )
                    }
                }
                .onFailure { error ->
                    setState { copy(isLoading = false, error = error, isTakingLong = false) }
                }
        }
    }

    /** Eşik dolunca uzama notunu açar; sanal zamanda test edilebilsin diye `delay` kullanır. */
    private fun startTakingLongTimer() {
        takingLongJob?.cancel()
        takingLongJob = viewModelScope.launch(dispatchers.default) {
            delay(TAKING_LONG_THRESHOLD_MILLIS)
            setState { if (isLoading) copy(isTakingLong = true) else this }
        }
    }

    /**
     * "Vazgeç": üretim coroutine'ini **gerçekten** iptal eder ve kısmi durum
     * bırakmaz (tarif yok, hata yok, geçmişe kayıt yok). İptal bir hata değil,
     * kullanıcı kararıdır; bu yüzden hata durumu da üretilmez.
     */
    private fun cancelGeneration() {
        if (!state.value.isLoading) return
        generationJob?.cancel()
        generationJob = null
        takingLongJob?.cancel()
        takingLongJob = null
        setState {
            copy(
                isLoading = false,
                recipe = null,
                error = null,
                isTakingLong = false,
                loadingInput = LoadingInputSummary(),
                loadingPhase = LoadingPhase.Preparing,
            )
        }
        sendEffect(RecipesEffect.Cancelled)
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

    /**
     * Bildirilen tarifi cihazdaki geçmişten siler ve önceki ekrana döndürür
     * (issue #235). Kayıtlı tariflere ([savedRecipeRepository]) dokunulmaz.
     */
    private fun hideReportedRecipe() {
        val recipeId = state.value.recipe?.id ?: return
        launchCatching(
            dispatchers.io,
            onError = { sendEffect(RecipesEffect.HideReportedRecipeFailed) },
        ) {
            historyRepository.delete(recipeId)
            sendEffect(RecipesEffect.ReportedRecipeHidden)
        }
    }

    private fun dismissUnsavedNotice() {
        val recipeId = state.value.recipe?.id ?: return
        if (state.value.isUnsavedNoticeDismissed) return
        setState { copy(isUnsavedNoticeDismissed = true) }
        launchCatching(
            dispatchers.io,
            onError = { /* Kalıcılaştırma hatası tarif akışını bozmaz. */ },
        ) {
            userPreferences.dismissUnsavedRecipeNotice(recipeId)
        }
    }

    private suspend fun isUnsavedNoticeDismissed(recipeId: String): Boolean = try {
        recipeId in userPreferences.dismissedUnsavedRecipeIds.first()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        false
    }

    private fun openSaveSheet() {
        val current = state.value
        if (current.recipe == null || current.isSaving || current.isSaved) return
        setState { copy(showSaveSheet = true) }
    }

    private fun save(personalization: RecipePersonalization?) {
        val recipe = state.value.recipe ?: return
        if (state.value.isSaving || state.value.isSaved) return
        setState { copy(isSaving = true, showSaveSheet = false) }
        launchCatching(
            dispatchers.io,
            onError = {
                setState { copy(isSaving = false) }
                sendEffect(RecipesEffect.SaveFailed)
            },
        ) {
            savedRecipeRepository.save(recipe, personalization = personalization)
            val showOffer = shouldOfferSignInAfterSave()
            setState { copy(isSaving = false, isSaved = true, showSignInOffer = showOffer) }
            sendEffect(RecipesEffect.RecipeSaved)
        }
    }

    /**
     * İlk başarılı kayıtta ömür boyu bir kez Google ile giriş teklifi sunar
     * (issue #201). Bayrak gösterim **anında** kalıcı işaretlenir — "Şimdi
     * değil" veya süreç ölümü tekrar sormaz. DataStore hatası kayıt akışını
     * bozmaz; iptal (`CancellationException`) yutulmaz.
     */
    private suspend fun shouldOfferSignInAfterSave(): Boolean {
        if (!signInAvailability()) return false
        return try {
            if (accountRepository.session.first() != null) return false
            if (userPreferences.signInOfferShown.first()) return false
            userPreferences.markSignInOfferShown()
            true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            false
        }
    }

    private fun addMissingToShoppingList() {
        val recipe = state.value.recipe ?: return
        if (recipe.missingIngredients.isEmpty()) return
        if (state.value.isAddingToShoppingList || state.value.isAddedToShoppingList) return
        setState { copy(isAddingToShoppingList = true) }
        launchCatching(
            dispatchers.io,
            onError = {
                setState { copy(isAddingToShoppingList = false) }
                sendEffect(RecipesEffect.AddToShoppingListFailed)
            },
        ) {
            shoppingListRepository.addItemsMerging(recipe.toShoppingListItems())
            setState { copy(isAddingToShoppingList = false, isAddedToShoppingList = true) }
            sendEffect(RecipesEffect.AddedToShoppingList)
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

private const val KEY_RECIPE_ID = "recipe_id"
private const val KEY_PENDING_INPUT = "pending_input"
private const val KEY_IS_SAVED = "is_saved"
private const val KEY_IS_ADDED_TO_SHOPPING_LIST = "is_added_to_shopping_list"
private const val KEY_SHOW_SIGN_IN_OFFER = "show_sign_in_offer"
private const val KEY_SHOW_SAVE_SHEET = "show_save_sheet"
private const val KEY_IS_UNSAVED_NOTICE_DISMISSED = "is_unsaved_notice_dismissed"
