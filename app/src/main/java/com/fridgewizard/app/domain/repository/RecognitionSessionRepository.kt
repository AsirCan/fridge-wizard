package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.domain.model.Ingredient
import kotlinx.coroutines.flow.StateFlow

/**
 * Tanıma ekranında kullanıcı onayından geçen malzemeleri malzeme
 * ekranına taşıyan oturum köprüsü. Tüketen taraf [consume] ile hem
 * okur hem temizler; böylece aynı sonuç iki kez eklenmez.
 */
interface RecognitionSessionRepository {
    val recognizedIngredients: StateFlow<List<Ingredient>>

    fun publish(ingredients: List<Ingredient>)

    fun consume(): List<Ingredient>
}
