package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.domain.model.RecipeLanguage
import kotlinx.coroutines.flow.Flow

/**
 * Küçük kullanıcı tercihlerinin sözleşmesi (ROADMAP 8.2.4 — DataStore).
 * `null` tercih, cihaz diline göre davranmak anlamına gelir.
 */
interface UserPreferencesRepository {
    val preferredRecipeLanguage: Flow<RecipeLanguage?>
    suspend fun setPreferredRecipeLanguage(language: RecipeLanguage?)
}
