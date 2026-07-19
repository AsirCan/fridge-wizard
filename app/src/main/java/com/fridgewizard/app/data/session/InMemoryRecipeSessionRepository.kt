package com.fridgewizard.app.data.session

import com.fridgewizard.app.domain.model.PendingRecipeInput
import com.fridgewizard.app.domain.repository.RecipeSessionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Süreç ömürlü oturum durumu; kalıcılık gerektirmediği için bellek içidir. */
class InMemoryRecipeSessionRepository : RecipeSessionRepository {

    private val _pendingInput = MutableStateFlow<PendingRecipeInput?>(null)
    override val pendingInput: StateFlow<PendingRecipeInput?> = _pendingInput.asStateFlow()

    override fun setPendingInput(input: PendingRecipeInput) {
        _pendingInput.value = input
    }

    override fun clear() {
        _pendingInput.value = null
    }
}
