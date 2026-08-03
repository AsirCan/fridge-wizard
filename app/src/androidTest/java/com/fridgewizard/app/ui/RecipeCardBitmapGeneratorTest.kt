package com.fridgewizard.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeIngredient
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.model.RecipeStep
import com.fridgewizard.app.presentation.common.RecipeCardBitmapGenerator
import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecipeCardBitmapGeneratorTest {

    @Test
    fun generateCardBitmapCreatesValidBitmapWithCorrectWidth() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val recipe = Recipe(
            id = "rcp-card-test",
            title = "Pratik Nefis Menemen",
            description = "Taze domates ve yumurta ile harika menemen.",
            language = RecipeLanguage.TURKISH,
            servings = 2,
            prepTimeMinutes = 10,
            cookTimeMinutes = 15,
            usedIngredients = listOf(
                RecipeIngredient(id = "ing-1", name = "domates", quantity = 2.0, unit = MeasurementUnit.PIECE),
                RecipeIngredient(id = "ing-2", name = "yumurta", quantity = 3.0, unit = MeasurementUnit.PIECE),
            ),
            missingIngredients = listOf(
                RecipeIngredient(id = "ing-3", name = "biber", quantity = 1.0, unit = MeasurementUnit.PIECE),
            ),
            steps = listOf(
                RecipeStep(order = 1, text = "Biberleri doğrayıp kavurun."),
                RecipeStep(order = 2, text = "Domatesleri ekleyin ve pişirin."),
                RecipeStep(order = 3, text = "Yumurtaları kırıp karıştırın."),
            ),
            difficulty = "easy",
            cuisine = "Türk mutfağı",
            dietTags = emptyList(),
            allergenWarnings = emptyList(),
            safetyNotes = emptyList(),
        )

        val bitmap = RecipeCardBitmapGenerator.generateCardBitmap(context, recipe)

        assertNotNull(bitmap)
        assertEquals(1080, bitmap.width)
        assertTrue("Bitmap height should be at least 1350px", bitmap.height >= 1350)
    }
}
