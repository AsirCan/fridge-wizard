package com.fridgewizard.app.domain.model

/**
 * Malzeme ekranından tarif ekranına taşınan oturum girdisi.
 * Route'a büyük nesne taşınmaz (ROADMAP 11.5); dil tercihi üretim
 * anında eklendiği için burada tutulmaz.
 */
data class PendingRecipeInput(
    val ingredients: List<Ingredient>,
    val servings: Int,
    val maxTimeMinutes: Int? = null,
)
