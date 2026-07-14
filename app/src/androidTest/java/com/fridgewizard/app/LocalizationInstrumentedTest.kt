package com.fridgewizard.app

import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalizationInstrumentedTest {
    @Test
    fun englishResourcesUseEnglishAppName() {
        assertEquals("Fridge Wizard", localizedAppName("en"))
    }

    @Test
    fun turkishResourcesUseTurkishAppName() {
        assertEquals("Buzdolabı Sihirbazı", localizedAppName("tr"))
    }

    private fun localizedAppName(languageTag: String): String {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(languageTag))
        }
        return context.createConfigurationContext(configuration).getString(R.string.app_name)
    }
}