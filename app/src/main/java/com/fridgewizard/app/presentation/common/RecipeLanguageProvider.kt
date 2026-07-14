package com.fridgewizard.app.presentation.common

import com.fridgewizard.app.domain.model.RecipeLanguage
import java.util.Locale
import javax.inject.Inject

/** Tarif içerik dilini belirler; testlerde sabit dille değiştirilir. */
fun interface RecipeLanguageProvider {
    fun current(): RecipeLanguage
}

/** Cihaz diline göre tarif dili seçer; Türkçe dışındaki dillerde İngilizce'ye düşer. */
class DeviceRecipeLanguageProvider @Inject constructor() : RecipeLanguageProvider {
    override fun current(): RecipeLanguage =
        if (Locale.getDefault().language == "tr") RecipeLanguage.TURKISH else RecipeLanguage.ENGLISH
}
