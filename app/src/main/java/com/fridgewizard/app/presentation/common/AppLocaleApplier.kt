package com.fridgewizard.app.presentation.common

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.fridgewizard.app.domain.model.RecipeLanguage
import javax.inject.Inject

/** Uygulama arayüz dilini değiştirir; testlerde kayıt tutan fake ile değiştirilir. */
fun interface AppLocaleApplier {
    /** null = cihaz dilini takip et. Ana thread'den çağrılmalıdır. */
    fun apply(language: RecipeLanguage?)
}

/**
 * AppCompat per-app locale API'si: seçim aktiviteyi yeni dille yeniden oluşturur,
 * API 33+'ta sistem, altında AppCompat (autoStoreLocales) kalıcılığı üstlenir.
 */
class AppCompatLocaleApplier @Inject constructor() : AppLocaleApplier {
    override fun apply(language: RecipeLanguage?) {
        val locales = if (language == null) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(language.code)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
