package com.fridgewizard.app.domain.model

/** Kalıcı kayıttaki tarif ve kayda özgü meta veriler (Faz 6b F3). */
data class SavedRecipe(
    val recipe: Recipe,
    val isFavorite: Boolean = false,
)
