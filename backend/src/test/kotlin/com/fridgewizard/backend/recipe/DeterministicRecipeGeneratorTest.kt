package com.fridgewizard.backend.recipe

import com.fridgewizard.backend.validation.ValidatedIngredient
import com.fridgewizard.backend.validation.ValidatedRecipeRequest
import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Deterministik üreticinin gövde sözleşmesi.
 *
 * Kontrat parite testleri yalnız `tr` yolunu HTTP üzerinden koşuyordu; İngilizce
 * metin kümesi ve nötrleştirme/normalizasyon kuralları hiç doğrulanmıyordu.
 * Saat enjekte edilir — `generatedAt` gerçek zamana bağlanırsa test flaky olur.
 */
class DeterministicRecipeGeneratorTest {

    private val clock = Instant.parse("2026-08-01T12:00:00Z")
    private val generator = DeterministicRecipeGenerator { clock }

    private fun request(
        ingredients: List<ValidatedIngredient> = listOf(ValidatedIngredient("domates", 2.0, MeasurementUnit.PIECE)),
        language: String = "tr",
        servings: Int = 2,
        allergens: List<String> = emptyList(),
        dietTags: List<String> = emptyList(),
        cuisine: String? = null,
    ) = ValidatedRecipeRequest(
        ingredients = ingredients,
        language = language,
        servings = servings,
        maxTimeMinutes = null,
        allergens = allergens,
        dietTags = dietTags,
        cuisine = cuisine,
    )

    @Test
    fun `turkce istek turkce metin kumesini kullanir`() = runTest {
        val response = generator.generate(request(language = "tr"))

        assertEquals("tr", response.language)
        assertEquals("Pratik domates Tava", response.title)
        assertEquals("Türk mutfağı", response.cuisine)
        assertEquals(listOf("zeytinyağı"), response.missingIngredients.map { it.name })
        assertTrue("feragat hiçbir dilde boş olamaz", response.disclaimer.isNotBlank())
        assertTrue("güvenlik notu zorunludur", response.safetyNotes.isNotEmpty())
    }

    @Test
    fun `ingilizce istek ingilizce metin kumesini kullanir`() = runTest {
        val response = generator.generate(
            request(
                ingredients = listOf(ValidatedIngredient("tomato", 2.0, MeasurementUnit.PIECE)),
                language = "en",
            ),
        )

        assertEquals("en", response.language)
        assertEquals("Quick tomato Skillet", response.title)
        assertEquals("International", response.cuisine)
        assertEquals(listOf("olive oil"), response.missingIngredients.map { it.name })
        assertTrue("adımlar İngilizce olmalı: ${response.steps}", response.steps.first().text.startsWith("Prepare"))
        assertEquals("This app does not provide medical or dietary advice.", response.disclaimer)
        assertEquals(
            listOf("Ensure poultry and eggs are cooked through before serving."),
            response.safetyNotes,
        )
    }

    @Test
    fun `bilinmeyen dil ingilizce metinlere duser`() {
        val texts = RecipeTexts.forLanguage("de")

        assertEquals(RecipeTexts.English, texts)
    }

    @Test
    fun `alerjen uyarilari istek diline gore uretilir`() = runTest {
        val turkish = generator.generate(request(language = "tr", allergens = listOf("fındık")))
        val english = generator.generate(
            request(
                ingredients = listOf(ValidatedIngredient("tomato", null, null)),
                language = "en",
                allergens = listOf("nuts"),
            ),
        )

        assertTrue(turkish.allergenWarnings.single().contains("'fındık' alerjeni"))
        assertTrue(english.allergenWarnings.single().contains("the allergen 'nuts'"))
    }

    @Test
    fun `yanit her zaman kanonik birimi tasir`() = runTest {
        val response = generator.generate(
            request(
                ingredients = listOf(
                    ValidatedIngredient("un", 1.0, MeasurementUnit.KILOGRAM),
                    ValidatedIngredient("tuz", null, null),
                ),
            ),
        )

        assertEquals(listOf("kg", null), response.usedIngredients.map { it.unit })
        assertEquals(listOf("ing-0", "ing-1"), response.usedIngredients.map { it.id })
        assertNull(response.usedIngredients[1].quantity)
    }

    @Test
    fun `yanitta yankilanan kullanici metni notrlestirilir`() = runTest {
        val response = generator.generate(
            request(ingredients = listOf(ValidatedIngredient("kırmızı\tbiber ", null, null))),
        )

        assertEquals("kırmızı biber", response.usedIngredients.single().name)
        assertFalse("başlıkta kontrol karakteri kalmamalı", response.title.contains('\t'))
    }

    @Test
    fun `istek tercihleri yanita yansir`() = runTest {
        val response = generator.generate(
            request(servings = 6, dietTags = listOf("vegan"), cuisine = "İtalyan"),
        )

        assertEquals(6, response.servings)
        assertEquals(listOf("vegan"), response.dietTags)
        assertEquals("İtalyan", response.cuisine)
    }

    @Test
    fun `sureler ve ai ustverisi deterministiktir`() = runTest {
        val first = generator.generate(request())
        val second = generator.generate(request())

        assertEquals(first, second)
        assertEquals(first.prepTimeMinutes + first.cookTimeMinutes, first.totalTimeMinutes)
        assertEquals(DeterministicRecipeGenerator.PROVIDER, first.ai.provider)
        assertEquals(DeterministicRecipeGenerator.PROMPT_VERSION, first.ai.promptVersion)
        assertEquals(DeterministicRecipeGenerator.SCHEMA_VERSION, first.ai.schemaVersion)
        assertEquals(clock.toString(), first.ai.generatedAt)
        assertEquals(listOf(1, 2, 3, 4, 5), first.steps.map { it.order })
    }
}
