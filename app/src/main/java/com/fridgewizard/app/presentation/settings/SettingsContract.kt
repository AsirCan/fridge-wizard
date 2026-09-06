package com.fridgewizard.app.presentation.settings

import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Ayarlar ekranının MVI sözleşmesi. [preferredLanguage] null ise
 * tarif dili cihaz diline göre seçilir. Diyet etiketleri ve alerjenler
 * her tarif isteğine yansıtılır (Faz 6b F1).
 */
data class SettingsUiState(
    val isLoading: Boolean = true,
    val preferredLanguage: RecipeLanguage? = null,
    val dietTags: Set<String> = emptySet(),
    val allergens: List<String> = emptyList(),
    val allergenDraft: String = "",
    val isAllergenLimitReached: Boolean = false,
    // Tercih edilen mutfak; null = tercih yok (issue #23).
    val preferredCuisine: String? = null,
    /** Tema tercihi; varsayılan sistem teması. */
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Alışveriş sırası öğrenilsin mi (issue #155); varsayılan kapalı. */
    val isAisleOrderLearningEnabled: Boolean = false,
    // "Tüm verilerimi sil" akışı (issue #18): onay diyaloğu ve silme ilerlemesi.
    val isClearDataDialogVisible: Boolean = false,
    val isClearingData: Boolean = false,
    /** Google ile giriş yapıldıysa hesabın e-postası (issue #103); null = giriş yok. */
    val accountEmail: String? = null,

    /**
     * Gizlilik politikasının herkese açık adresi (issue #9); `null` = adres
     * henüz yapılandırılmadı ve bağlantı satırı çizilmez. Kullanıcıya
     * çalışmayan bir bağlantı göstermek, hiç göstermemekten kötüdür.
     */
    val privacyPolicyUrl: String? = null,
) : UiState

sealed interface SettingsAction : UiAction {
    data class SetPreferredLanguage(val language: RecipeLanguage?) : SettingsAction
    data class ToggleDietTag(val tag: String) : SettingsAction
    data class UpdateAllergenDraft(val value: String) : SettingsAction
    data object AddAllergen : SettingsAction
    data class RemoveAllergen(val allergen: String) : SettingsAction

    /** Mutfak tercihi (issue #23); null = tercihi kaldır. */
    data class SetPreferredCuisine(val cuisine: String?) : SettingsAction

    /** Tema tercihi (sistem / açık / koyu). */
    data class SetThemeMode(val mode: ThemeMode) : SettingsAction

    /** Alışveriş sırası öğrenmesini aç/kapa (issue #155). */
    data class SetAisleOrderLearning(val enabled: Boolean) : SettingsAction

    /** Öğrenileni sil; sıra kullanıcının elle düzenine döner. */
    data object ResetAisleOrderLearning : SettingsAction

    /** "Tüm verilerimi sil" akışı (issue #18). */
    data object RequestClearAllData : SettingsAction
    data object ConfirmClearAllData : SettingsAction
    data object DismissClearDataDialog : SettingsAction
}

sealed interface SettingsEffect : UiEffect {
    /** Silme başarıyla tamamlandı; kullanıcıya yerelleştirilmiş onay gösterilir. */
    data object UserDataCleared : SettingsEffect

    /** Silme sırasında hata oluştu; kısmi silme olabilir. */
    data object ClearDataFailed : SettingsEffect
}
