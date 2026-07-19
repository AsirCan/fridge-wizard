package com.fridgewizard.app.domain.model

/** Üretilmiş bir tarifin geçmiş kaydı (Faz 6b F2). */
data class RecipeHistoryEntry(
    val recipe: Recipe,
    val generatedAtEpochMillis: Long,
)
