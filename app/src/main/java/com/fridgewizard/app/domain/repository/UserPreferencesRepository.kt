package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.domain.model.RecipeLanguage
import kotlinx.coroutines.flow.Flow

/**
 * Küçük kullanıcı tercihlerinin sözleşmesi (ROADMAP 8.2.4 — DataStore).
 * `null` dil tercihi, cihaz diline göre davranmak anlamına gelir.
 * Diyet etiketleri ve alerjenler her tarif isteğine yansıtılır (Faz 6b F1).
 */
interface UserPreferencesRepository {
    val preferredRecipeLanguage: Flow<RecipeLanguage?>
    val dietTags: Flow<Set<String>>
    val allergens: Flow<List<String>>

    /** Tercih edilen mutfak; null = tercih yok. Her tarif isteğine yansır (issue #23). */
    val preferredCuisine: Flow<String?>

    suspend fun setPreferredRecipeLanguage(language: RecipeLanguage?)
    suspend fun setDietTags(tags: Set<String>)
    suspend fun setAllergens(allergens: List<String>)
    suspend fun setPreferredCuisine(cuisine: String?)

    /** Tüm tercihleri varsayılana döndürür ("tüm verilerimi sil" akışı — issue #18). */
    suspend fun clear()
}
