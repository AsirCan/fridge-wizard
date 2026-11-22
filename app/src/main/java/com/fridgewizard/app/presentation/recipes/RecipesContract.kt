package com.fridgewizard.app.presentation.recipes

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipePersonalization
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Tarif üretim ekranının MVI sözleşmesi: oturumdaki doğrulanmış
 * malzemelerden tarif üretir, sonucu kaydetmeye ve eksik malzemeleri
 * alışveriş listesine eklemeye izin verir.
 */
data class RecipesUiState(
    val isLoading: Boolean = false,
    val recipe: Recipe? = null,
    val error: AppError? = null,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val isAddingToShoppingList: Boolean = false,
    val isAddedToShoppingList: Boolean = false,
    /** Bekleme ekranında geri yansıtılan gerçek girdi özeti (issue #201). */
    val loadingInput: LoadingInputSummary = LoadingInputSummary(),
    /** İsteğin gerçek aşaması; aşama durumları buradan türetilir, zamandan değil. */
    val loadingPhase: LoadingPhase = LoadingPhase.Preparing,
    /** İstek [TAKING_LONG_THRESHOLD_MILLIS]'i aşınca true; yanıt/iptalde false. */
    val isTakingLong: Boolean = false,
    /** İlk tarif kaydedildikten sonra ömür boyu bir kez gösterilen giriş teklifi (issue #201). */
    val showSignInOffer: Boolean = false,
    /** Kaydetme öncesi isteğe bağlı ad/not alt sayfası açık mı (issue #202). */
    val showSaveSheet: Boolean = false,
    /** Bu tarif için kayıtsız uyarı şeridi "Gerek yok" ile kapatıldı mı (issue #203). */
    val isUnsavedNoticeDismissed: Boolean = false,
    /** Kullanıcının ayarlarda eklediği alerjenler; doluysa alerjen bölümü her tarifte çizilir (issue #233). */
    val userAllergens: List<String> = emptyList(),
) : UiState {
    /** Şerit yalnız kaydedilmemiş ve kullanıcı tarafından kapatılmamış tarifte gösterilir. */
    val showUnsavedNotice: Boolean
        get() = recipe != null && !isSaved && !isUnsavedNoticeDismissed
}

sealed interface RecipesAction : UiAction {
    /** Hata sonrası veya kullanıcı isteğiyle üretimi yeniden dener. */
    data object Retry : RecipesAction

    /** Ad/not ekleme alt sayfasını açar (issue #202). */
    data object OpenSaveSheet : RecipesAction

    /** Sahiplenme alt sayfasını kaydetmeden kapatır. */
    data object DismissSaveSheet : RecipesAction

    /** Mevcut tarifi (isteğe bağlı ad ve notla) çevrimdışı kullanılmak üzere kaydeder. */
    data class SaveRecipe(val personalization: RecipePersonalization? = null) : RecipesAction

    /** Eksik malzemeleri tek işlemle alışveriş listesine ekler (ROADMAP 12.6.4). */
    data object AddMissingToShoppingList : RecipesAction

    /** Süren üretimi gerçekten iptal eder ve Malzemeler ekranına döndürür. */
    data object CancelGeneration : RecipesAction

    /** Giriş teklifindeki "Google ile giriş yap" seçildi (issue #201). */
    data object SignInOfferAccepted : RecipesAction

    /** Giriş teklifi reddedildi veya kapatıldı (issue #201). */
    data object SignInOfferDismissed : RecipesAction

    /** Kayıtsız tarif bilgi şeridini bu tarif için kalıcı olarak kapatır (issue #203). */
    data object DismissUnsavedNotice : RecipesAction

    /** Bildirilen tarifi geçmişten silip önceki ekrana döner (issue #235). */
    data object HideReportedRecipe : RecipesAction
}

sealed interface RecipesEffect : UiEffect {
    data object RecipeSaved : RecipesEffect
    data object SaveFailed : RecipesEffect
    data object AddedToShoppingList : RecipesEffect
    data object AddToShoppingListFailed : RecipesEffect

    /** Üretim iptal edildi; ekran Malzemeler'e dönmeli. */
    data object Cancelled : RecipesEffect

    /** Giriş teklifi kabul edildi; Hesap ekranı açılmalı (issue #201). */
    data object OpenAccount : RecipesEffect

    /** Bildirilen tarif geçmişten silindi; önceki ekrana dönülmeli (issue #235). */
    data object ReportedRecipeHidden : RecipesEffect

    /** Bildirilen tarif geçmişten silinemedi (issue #235). */
    data object HideReportedRecipeFailed : RecipesEffect
}
