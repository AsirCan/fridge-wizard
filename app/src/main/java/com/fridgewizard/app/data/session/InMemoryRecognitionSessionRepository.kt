package com.fridgewizard.app.data.session

import com.fridgewizard.app.domain.model.Ingredient
import com.fridgewizard.app.domain.repository.RecognitionSessionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Süreç ömürlü tanıma sonucu köprüsü; kalıcılık gerektirmez. */
class InMemoryRecognitionSessionRepository : RecognitionSessionRepository {

    private val _recognizedIngredients = MutableStateFlow<List<Ingredient>>(emptyList())
    override val recognizedIngredients: StateFlow<List<Ingredient>> = _recognizedIngredients.asStateFlow()

    override fun publish(ingredients: List<Ingredient>) {
        _recognizedIngredients.value = ingredients
    }

    override fun consume(): List<Ingredient> {
        val current = _recognizedIngredients.value
        _recognizedIngredients.value = emptyList()
        return current
    }
}
