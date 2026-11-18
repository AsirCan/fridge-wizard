package com.fridgewizard.app.domain.usecase

import com.fridgewizard.app.core.model.KitchenReadiness
import com.fridgewizard.app.core.model.KitchenReadinessSnapshot
import com.fridgewizard.app.core.model.KitchenReadinessStep
import com.fridgewizard.app.core.model.deriveKitchenReadinessSteps
import com.fridgewizard.app.domain.repository.OnboardingRepository
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * "Mutfağın hazırlığı" kartının durumunu gerçek verilerden üretir (issue #200).
 *
 * ## Neden mandal var
 *
 * Yüzde **asla azalmaz** (kabul ölçütü). Kiler boşaltıldığında ya da tarif
 * geçmişi silindiğinde adım yeniden "tamamlanmamış" görünseydi çubuk geri
 * giderdi. Bu yüzden gerçek veriden bir kez gözlenen adım
 * [UserPreferencesRepository.latchKitchenReadinessSteps] ile kalıcılaşır ve
 * okunan sonuç türetilmiş küme ile mandalın **birleşimidir**.
 *
 * Mandal sahte ilerleme değildir: içine yalnız bu use case'in gerçekten
 * türettiği adımlar yazılır.
 *
 * Türetilmiş kümede mandalda olmayan bir adım her görüldüğünde yazılır; yazma
 * [onEach] içindedir, çünkü tüketici akışı toplamaya başlamadan mandal
 * güncellenmiş olmalı. [distinctUntilChanged] aynı sinyalin tekrar tekrar
 * yazılmasını engeller.
 */
class ObserveKitchenReadinessUseCase @Inject constructor(
    private val onboardingRepository: OnboardingRepository,
    private val pantryRepository: PantryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val recipeHistoryRepository: RecipeHistoryRepository,
    private val savedRecipeRepository: SavedRecipeRepository,
    private val shoppingListRepository: ShoppingListRepository,
) {

    operator fun invoke(): Flow<KitchenReadiness> {
        // `combine` en fazla beş akışı tipli alır; dokuz sinyal iki ara
        // demette toplanır. Ara demetler yalnız okunurluğu değil, hangi
        // sinyalin hangi adımı beslediğini de görünür tutar.
        val usageSignals = combine(
            onboardingRepository.hasCompletedOnboarding,
            pantryRepository.observeItems(),
            userPreferencesRepository.hasChosenDefaultServings,
            recipeHistoryRepository.observeHistory(),
        ) { onboardingDone, pantryItems, servingsChosen, history ->
            UsageSignals(
                hasCompletedOnboarding = onboardingDone,
                pantryItemCount = pantryItems.size,
                hasChosenDefaultServings = servingsChosen,
                recipeHistoryCount = history.size,
            )
        }

        val preferenceSignals = combine(
            savedRecipeRepository.observeSavedCount(),
            userPreferencesRepository.dietTags,
            userPreferencesRepository.allergens,
            shoppingListRepository.observeItems(),
        ) { savedCount, dietTags, allergens, shoppingItems ->
            PreferenceSignals(
                savedRecipeCount = savedCount,
                // Diyet etiketi ya da alerjen; ikisinden biri yeterli, çünkü
                // kartın adımı "Diyet/alerjen tercihi" tek adım.
                hasDietOrAllergenPreference = dietTags.isNotEmpty() || allergens.isNotEmpty(),
                shoppingListItemCount = shoppingItems.size,
            )
        }

        return combine(
            usageSignals,
            preferenceSignals,
            userPreferencesRepository.kitchenReadinessLatchedSteps,
        ) { usage, preferences, latchedRaw ->
            val derived = deriveKitchenReadinessSteps(
                KitchenReadinessSnapshot(
                    hasCompletedOnboarding = usage.hasCompletedOnboarding,
                    pantryItemCount = usage.pantryItemCount,
                    hasChosenDefaultServings = usage.hasChosenDefaultServings,
                    recipeHistoryCount = usage.recipeHistoryCount,
                    savedRecipeCount = preferences.savedRecipeCount,
                    hasDietOrAllergenPreference = preferences.hasDietOrAllergenPreference,
                    shoppingListItemCount = preferences.shoppingListItemCount,
                ),
            )
            derived to parseLatchedSteps(latchedRaw)
        }
            .distinctUntilChanged()
            .onEach { (derived, latched) ->
                val notLatchedYet = derived - latched
                if (notLatchedYet.isNotEmpty()) {
                    userPreferencesRepository.latchKitchenReadinessSteps(
                        notLatchedYet.map { it.name }.toSet(),
                    )
                }
            }
            .map { (derived, latched) -> KitchenReadiness(derived + latched) }
            .distinctUntilChanged()
    }

    /**
     * Mandaldaki adları enum'a çevirir; **tanınmayan adlar sessizce yok
     * sayılır**. Saklanan veri eski ya da yeni bir sürümden gelebilir; bilinmeyen
     * bir ad yüzünden kartın çökmesi, ilerlemenin tamamını kaybettirirdi.
     */
    private fun parseLatchedSteps(raw: Set<String>): Set<KitchenReadinessStep> =
        raw.mapNotNull { stored -> KitchenReadinessStep.entries.firstOrNull { it.name == stored } }
            .toSet()

    private data class UsageSignals(
        val hasCompletedOnboarding: Boolean,
        val pantryItemCount: Int,
        val hasChosenDefaultServings: Boolean,
        val recipeHistoryCount: Int,
    )

    private data class PreferenceSignals(
        val savedRecipeCount: Int,
        val hasDietOrAllergenPreference: Boolean,
        val shoppingListItemCount: Int,
    )
}
