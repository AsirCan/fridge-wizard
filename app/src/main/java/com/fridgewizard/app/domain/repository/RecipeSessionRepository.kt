package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.domain.model.PendingRecipeInput
import kotlinx.coroutines.flow.StateFlow

/**
 * Ekranlar arası paylaşılan, bellek içi tarif oturumu. Malzeme ekranı
 * doğrulanmış girdiyi yazar; tarif ekranı üretim isteğini buradan okur.
 */
interface RecipeSessionRepository {
    val pendingInput: StateFlow<PendingRecipeInput?>

    fun setPendingInput(input: PendingRecipeInput)

    fun clear()
}
