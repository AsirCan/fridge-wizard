package com.fridgewizard.app.domain.usecase

import com.fridgewizard.app.core.model.KitchenReadinessStep
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Bir hazırlık adımını mandala yazar (issue #200).
 *
 * Türetilemeyen tek adım [KitchenReadinessStep.COOKING_MODE]'dur: "Pişirme
 * Modu'nu dene"nin kalıcı bir veri kaynağı yoktur, ekranın açılması da kayıt
 * bırakmaz. Bu use case o olayı kaydeder; `CookingModeViewModel` oluşurken
 * çağırır.
 *
 * Yazma birleşimlidir ([UserPreferencesRepository.latchKitchenReadinessSteps]),
 * yani daha önce kaydedilmiş adımlar korunur.
 */
class MarkKitchenReadinessStepUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    suspend operator fun invoke(step: KitchenReadinessStep) {
        userPreferencesRepository.latchKitchenReadinessSteps(setOf(step.name))
    }
}
