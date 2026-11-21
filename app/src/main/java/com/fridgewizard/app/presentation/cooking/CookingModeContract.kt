package com.fridgewizard.app.presentation.cooking

import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeStep
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Pişirme modunun MVI sözleşmesi (issue #149).
 *
 * Ekran tarifi **okumaz, uygular**: aynı anda tek bir adım gösterilir, adımlar
 * arasında gezinilir ve adım metninde geçen süre için geri sayım kurulur.
 * Tarif kimlikle çözülür; ekranlar arasında büyük nesne taşınmaz (ROADMAP
 * 11.5.2).
 *
 * @property recipe hedef porsiyona **ölçeklenmiş** tarif; `null` iken
 *   [isLoading] false ise tarif ne kayıtlarda ne geçmişte bulunmuştur.
 * @property completedCookCount Tarif kayıtlıysa pişirme sayacının **yeni**
 *   değeri (issue #202); `null` iken tamamlanma paneli çizilmez ve ekran
 *   eskisi gibi doğrudan kapanır. Kayıtlı olmayan (geçmişten açılmış) tarifte
 *   artırılacak bir sayaç yoktur, bu yüzden `null` ile "0" ayrı tutulur.
 */
data class CookingModeUiState(
    val isLoading: Boolean = true,
    val recipe: Recipe? = null,
    val currentStepIndex: Int = 0,
    val timer: CookingTimerState? = null,
    val completedCookCount: Int? = null,
    /** Kullanıcının ayarlarda eklediği güncel alerjen listesi (issue #233, ADR-0024). */
    val userAllergens: List<String> = emptyList(),
    /**
     * Kayıtlı tarifte kullanıcının özelleştirdiği başlık (`SavedRecipe.displayTitle`);
     * kayıt yoksa `null` (bu durumda `recipe.title` kullanılır). Alerjen taramasına
     * detay ekranıyla aynı biçimde dahil edilir (issue #233, ADR-0024).
     */
    val displayTitle: String? = null,
    /**
     * Kayıtlı tarifte kullanıcının kişisel notu (`SavedRecipe.userNote`); boşsa veya
     * kayıt yoksa `null`. Alerjen taramasına detay ekranıyla aynı biçimde dahil edilir
     * (issue #233, ADR-0024).
     */
    val personalNote: String? = null,
) : UiState {

    val steps: List<RecipeStep> get() = recipe?.steps.orEmpty()

    val stepCount: Int get() = steps.size

    val currentStep: RecipeStep? get() = steps.getOrNull(currentStepIndex)

    val isFirstStep: Boolean get() = currentStepIndex <= 0

    val isLastStep: Boolean get() = stepCount > 0 && currentStepIndex >= stepCount - 1

    /**
     * Adımı olmayan bir tarif (boş durum): tarif bulundu ama uygulanacak bir
     * şey yok. Backend sözleşmesi en az bir adım vaat etmiyor ve çevrimdışı
     * kayıtlar eski bir sürümden gelmiş olabilir.
     */
    val hasSteps: Boolean get() = stepCount > 0
}

/**
 * Geri sayım sayacının durumu.
 *
 * [stepIndex] taşınıyor çünkü sayaç adıma aittir: kullanıcı sayaç çalışırken
 * bir sonraki adıma geçerse sayaç ekrandan kalkmaz ama hangi adımın sayacı
 * olduğu belli olmalı (fırın çalışırken bir sonraki adımı okumak olağan).
 */
data class CookingTimerState(
    val stepIndex: Int,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val isRunning: Boolean,
) {
    val isFinished: Boolean get() = remainingSeconds <= 0
}

sealed interface CookingModeAction : UiAction {
    /** Bir sonraki adıma geçer; son adımda hiçbir şey yapmaz. */
    data object NextStep : CookingModeAction

    /** Bir önceki adıma döner; ilk adımda hiçbir şey yapmaz. */
    data object PreviousStep : CookingModeAction

    /** Pişirmeyi bitirir; tarif kayıtlıysa sayaç bir kez artırılır. */
    data object Finish : CookingModeAction

    /**
     * Tamamlanma panelini kapatır ve ekrandan çıkar. Panel görünürken tek
     * birincil eylem budur; panelin kendisi "Tamamla"ya ikinci kez basılarak
     * açılmaz, sayaç zaten bir kez artmıştır (issue #202).
     */
    data object DismissCompleted : CookingModeAction

    /** Bu adımın süresi için geri sayımı başlatır (duraklatılmışsa sürdürür). */
    data object StartTimer : CookingModeAction

    /** Geri sayımı duraklatır; kalan süre korunur. */
    data object PauseTimer : CookingModeAction

    /** Sayacı kaldırır; adımın süresi yeniden kurulabilir. */
    data object DismissTimer : CookingModeAction
}

sealed interface CookingModeEffect : UiEffect {
    /**
     * Ekran kapanır: "Tamamla" tarif kayıtlı değilse (ya da yazma başarısız
     * olduysa) doğrudan, kayıtlıysa tamamlanma panelindeki "Kapat" ile.
     */
    data object Finished : CookingModeEffect

    /** Geri sayım sıfıra indi: kullanıcı uyarılır. */
    data object TimerFinished : CookingModeEffect
}
