package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.ThemeMode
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

    /**
     * Alışveriş listesi reyonlara göre mi gruplansın (issue #151).
     *
     * Varsayılan **açık**: gruplama özelliğin kendisidir ve kapalı başlarsa
     * kullanıcı onu hiç görmez. Düz listeye dönmek isteyen tek dokunuşla döner
     * ve tercih burada kalıcıdır.
     */
    val isShoppingGroupedByAisle: Flow<Boolean>

    /**
     * Tema tercihi; varsayılan [ThemeMode.SYSTEM] — yani kullanıcı bir şey
     * seçmediği sürece sistem temasına uyulur.
     */
    val themeMode: Flow<ThemeMode>

    /**
     * Alışveriş sırası işaretleme davranışından öğrenilsin mi (issue #155).
     *
     * Varsayılan **kapalı**. Gerekçe #154: kullanıcıya reyon sırasını elle
     * düzenleme yeni verildi; onu istatistiksel bir tahminle sessizce ezmek,
     * "kullanıcının hiç vermediği kararı vermiş gibi göstermek" olurdu.
     * Öğrenme bir öneridir, kullanıcı açar.
     */
    val isAisleOrderLearningEnabled: Flow<Boolean>

    suspend fun setPreferredRecipeLanguage(language: RecipeLanguage?)
    suspend fun setDietTags(tags: Set<String>)
    suspend fun setAllergens(allergens: List<String>)
    suspend fun setPreferredCuisine(cuisine: String?)
    suspend fun setShoppingGroupedByAisle(grouped: Boolean)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setAisleOrderLearningEnabled(enabled: Boolean)

    /** Tüm tercihleri varsayılana döndürür ("tüm verilerimi sil" akışı — issue #18). */
    suspend fun clear()
}
