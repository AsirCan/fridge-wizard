package com.fridgewizard.app.core.model

import com.fridgewizard.app.testing.sampleRecipe
import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeStepIngredientsTest {

    private fun ingredient(id: String, name: String, quantity: Double? = 1.0) =
        RecipeIngredient(id = id, name = name, quantity = quantity, unit = MeasurementUnit.PIECE)

    private fun recipe(
        used: List<RecipeIngredient> = emptyList(),
        missing: List<RecipeIngredient> = emptyList(),
        stepText: String,
    ) = sampleRecipe(
        usedIngredients = used,
        missingIngredients = missing,
        steps = listOf(RecipeStep(order = 1, text = stepText)),
    )

    private fun namesForFirstStep(recipe: Recipe): List<String> =
        RecipeStepIngredients.forStep(recipe, recipe.steps.first()).map { it.name }

    @Test
    fun `adimda gecen malzeme bulunur`() {
        val recipe = recipe(
            used = listOf(ingredient("i1", "Domates"), ingredient("i2", "Kekik")),
            stepText = "Domates dilimleyin.",
        )

        assertEquals(listOf("Domates"), namesForFirstStep(recipe))
    }

    /**
     * Asıl sebep bu: Türkçede ünsüz yumuşaması adın **son harfini** değiştirir
     * ("kekik" → "kekiği"). Düz `contains` ile hiçbir malzeme bulunamıyordu.
     */
    @Test
    fun `cekim eki almis ad da eslesir`() {
        val recipe = recipe(
            used = listOf(ingredient("i1", "Kekik")),
            stepText = "Zeytinyağı, tuz ve kekiği ekleyip harmanlayın.",
        )

        assertEquals(listOf("Kekik"), namesForFirstStep(recipe))
    }

    @Test
    fun `aksan ve buyuk harf farki eslesmeyi bozmaz`() {
        val recipe = recipe(
            used = listOf(ingredient("i1", "Kaşar peyniri")),
            stepText = "KASARI rendeleyin.",
        )

        assertEquals(listOf("Kaşar peyniri"), namesForFirstStep(recipe))
    }

    @Test
    fun `cok kelimeli adin herhangi bir parcasi yeter`() {
        val recipe = recipe(
            used = listOf(ingredient("i1", "Sızma zeytinyağı")),
            stepText = "Tavaya zeytinyağını dökün.",
        )

        assertEquals(listOf("Sızma zeytinyağı"), namesForFirstStep(recipe))
    }

    @Test
    fun `noktalama kelimeyi bolmez`() {
        val recipe = recipe(
            used = listOf(ingredient("i1", "Zeytinyağı")),
            stepText = "Zeytinyağı, tuz ve karabiber ekleyin.",
        )

        assertEquals(listOf("Zeytinyağı"), namesForFirstStep(recipe))
    }

    @Test
    fun `eksik malzemeler de rozete girer`() {
        val recipe = recipe(
            used = listOf(ingredient("i1", "Domates")),
            missing = listOf(ingredient("i2", "Kekik")),
            stepText = "Domates ve kekik ekleyin.",
        )

        assertEquals(listOf("Domates", "Kekik"), namesForFirstStep(recipe))
    }

    /** Kısa adlarda önek araması yanlış eşleşme üretirdi ("un" → "unutmayın"). */
    @Test
    fun `kisa adlar tam kelime olarak aranir`() {
        val yanlis = recipe(
            used = listOf(ingredient("i1", "un")),
            stepText = "Karıştırmayı unutmayın.",
        )
        assertTrue(namesForFirstStep(yanlis).isEmpty())

        val dogru = recipe(
            used = listOf(ingredient("i1", "un")),
            stepText = "Kaseye un ekleyin.",
        )
        assertEquals(listOf("un"), namesForFirstStep(dogru))
    }

    @Test
    fun `adimda gecmeyen malzeme rozete girmez`() {
        val recipe = recipe(
            used = listOf(ingredient("i1", "Domates"), ingredient("i2", "Kaşar peyniri")),
            stepText = "Fırını 200 dereceye ısıtın.",
        )

        assertTrue(namesForFirstStep(recipe).isEmpty())
    }

    /**
     * Rozet ölçeklenmiş miktarı gösterir: eşleştirme adı okur, miktarı
     * çağıranın verdiği tariften alır. İkisi ayrık olduğu için `RecipeScaler`
     * ile birlikte kendiliğinden doğru çalışır (issue #149 kabul ölçütü).
     */
    @Test
    fun `olceklenmis miktar rozete yansir`() {
        val original = recipe(
            used = listOf(
                RecipeIngredient(id = "i1", name = "Domates", quantity = 3.0, unit = MeasurementUnit.PIECE),
            ),
            stepText = "Domates dilimleyin.",
        ).copy(servings = 2)

        val scaled = RecipeScaler.scale(original, targetServings = 4)
        val matched = RecipeStepIngredients.forStep(scaled, scaled.steps.first()).single()

        assertEquals(6.0, matched.quantity!!, 0.0)
    }

    @Test
    fun `bos adim metni bos liste doner`() {
        val recipe = recipe(
            used = listOf(ingredient("i1", "Domates")),
            stepText = "   ",
        )

        assertTrue(namesForFirstStep(recipe).isEmpty())
    }
}
