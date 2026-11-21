package com.fridgewizard.backend.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmResponseValidatorTest {

    @Test
    fun `valid JSON maps successfully to RecipeResponse`() {
        val json = """
            {
                "title": "Nefis Menemen",
                "description": "Pratik ve lezzetli",
                "servings": 2,
                "prepTimeMinutes": 10,
                "cookTimeMinutes": 15,
                "usedIngredients": [
                    { "id": "ing-1", "name": "domates", "quantity": 2.0, "unit": "su bardağı" }
                ],
                "steps": [
                    { "order": 1, "text": "Doğrayın." }
                ]
            }
        """.trimIndent()

        val result = LlmResponseValidator.validateAndMap(json, "gemini-2.5-flash", "prompt-v1.0")

        assertTrue(result is LlmResponseValidator.ValidationResult.Success)
        val response = (result as LlmResponseValidator.ValidationResult.Success).response
        assertEquals("Nefis Menemen", response.title)
        assertEquals("cup", response.usedIngredients.first().unit)
    }

    @Test
    fun `invalid JSON returns Failure`() {
        val json = "{ broken json"
        val result = LlmResponseValidator.validateAndMap(json, "gemini-2.5-flash", "prompt-v1.0")

        assertTrue(result is LlmResponseValidator.ValidationResult.Failure)
    }

    @Test
    fun `empty title returns Failure`() {
        val json = """
            {
                "title": "",
                "servings": 2,
                "usedIngredients": [{ "name": "tuz" }],
                "steps": [{ "order": 1, "text": "Pişirin" }]
            }
        """.trimIndent()

        val result = LlmResponseValidator.validateAndMap(json, "gemini-2.5-flash", "prompt-v1.0")
        assertTrue(result is LlmResponseValidator.ValidationResult.Failure)
    }

    @Test
    fun `model bos alerjen uyarisi donse de TR es anlamli ve buyuk I eslesmesinde deterministik uyari eklenir`() {
        val json = """
            {
                "title": "İRMİKLİ TEREYAĞLI HELVA",
                "description": "Geleneksel tatlı",
                "language": "tr",
                "servings": 4,
                "prepTimeMinutes": 10,
                "cookTimeMinutes": 20,
                "usedIngredients": [
                    { "id": "ing-1", "name": "İRMİK", "quantity": 200.0, "unit": "g" },
                    { "id": "ing-2", "name": "tereyağı", "quantity": 50.0, "unit": "g" }
                ],
                "steps": [
                    { "order": 1, "text": "Tereyağını eritin ve irmiği kavurun." }
                ],
                "allergenWarnings": []
            }
        """.trimIndent()

        val result = LlmResponseValidator.validateAndMap(
            jsonString = json,
            provider = "gemini-3.8-flash",
            promptVersion = "prompt-v1.0",
            requestLanguage = "tr",
            requestedAllergens = listOf("süt", "gluten"),
        )

        assertTrue(result is LlmResponseValidator.ValidationResult.Success)
        val response = (result as LlmResponseValidator.ValidationResult.Success).response
        assertEquals(2, response.allergenWarnings.size)
        assertTrue(response.allergenWarnings.any { it.contains("süt") })
        assertTrue(response.allergenWarnings.any { it.contains("gluten") })
    }

    @Test
    fun `model bos alerjen uyarisi donse de EN es anlamli eslesmesinde ingilizce uyari eklenir`() {
        val json = """
            {
                "title": "Peanut Noodles",
                "description": "Quick dinner",
                "language": "en",
                "servings": 2,
                "prepTimeMinutes": 5,
                "cookTimeMinutes": 10,
                "usedIngredients": [
                    { "id": "ing-1", "name": "PEANUT BUTTER", "quantity": 30.0, "unit": "g" },
                    { "id": "ing-2", "name": "rice noodles", "quantity": 150.0, "unit": "g" }
                ],
                "steps": [
                    { "order": 1, "text": "Whisk peanut butter with warm water." }
                ],
                "allergenWarnings": []
            }
        """.trimIndent()

        val result = LlmResponseValidator.validateAndMap(
            jsonString = json,
            provider = "gemini-3.8-flash",
            promptVersion = "prompt-v1.0",
            requestLanguage = "en",
            requestedAllergens = listOf("peanut"),
        )

        assertTrue(result is LlmResponseValidator.ValidationResult.Success)
        val response = (result as LlmResponseValidator.ValidationResult.Success).response
        assertEquals(1, response.allergenWarnings.size)
        assertTrue(response.allergenWarnings.single().startsWith("Automatic check:"))
        assertTrue(response.allergenWarnings.single().contains("peanut"))
    }

    @Test
    fun `ilgisiz malzeme ve Antep fistigi yer fistigi alerjisinde yanlis pozitif uretmez`() {
        val json = """
            {
                "title": "Antep Fıstıklı Kabak Salatası",
                "description": "Hafif salata",
                "language": "tr",
                "servings": 2,
                "prepTimeMinutes": 10,
                "cookTimeMinutes": 0,
                "usedIngredients": [
                    { "id": "ing-1", "name": "Antep fıstığı", "quantity": 30.0, "unit": "g" },
                    { "id": "ing-2", "name": "eggplant", "quantity": 2.0, "unit": "piece" }
                ],
                "steps": [
                    { "order": 1, "text": "Kabuğu soyun ve tuzunu ayarlamayı unutmayın." }
                ],
                "allergenWarnings": []
            }
        """.trimIndent()

        val result = LlmResponseValidator.validateAndMap(
            jsonString = json,
            provider = "gemini-3.8-flash",
            promptVersion = "prompt-v1.0",
            requestLanguage = "tr",
            requestedAllergens = listOf("yer fıstığı", "egg", "soya", "gluten"),
        )

        assertTrue(result is LlmResponseValidator.ValidationResult.Success)
        val response = (result as LlmResponseValidator.ValidationResult.Success).response
        assertTrue("Yanlış pozitif uyarı üretilmemeli: ${response.allergenWarnings}", response.allergenWarnings.isEmpty())
    }

    @Test
    fun `EN istekte cuisine ve disclaimer yedekleri ingilizce secilir`() {
        val json = """
            {
                "title": "Simple Tomato Salad",
                "description": "Fresh salad",
                "servings": 2,
                "prepTimeMinutes": 5,
                "cookTimeMinutes": 0,
                "usedIngredients": [
                    { "id": "ing-1", "name": "tomato", "quantity": 2.0, "unit": "piece" }
                ],
                "steps": [
                    { "order": 1, "text": "Slice the tomatoes and serve." }
                ],
                "cuisine": "   ",
                "disclaimer": ""
            }
        """.trimIndent()

        val result = LlmResponseValidator.validateAndMap(
            jsonString = json,
            provider = "gemini-3.8-flash",
            promptVersion = "prompt-v1.0",
            requestLanguage = "en",
        )

        assertTrue(result is LlmResponseValidator.ValidationResult.Success)
        val response = (result as LlmResponseValidator.ValidationResult.Success).response
        assertEquals("en", response.language)
        assertEquals("International", response.cuisine)
        assertEquals("This app does not provide medical or dietary advice.", response.disclaimer)
    }

    @Test
    fun `TR istekte cuisine ve disclaimer yedekleri turkce secilir`() {
        val json = """
            {
                "title": "Domates Salatası",
                "description": "Taze salata",
                "servings": 2,
                "prepTimeMinutes": 5,
                "cookTimeMinutes": 0,
                "usedIngredients": [
                    { "id": "ing-1", "name": "domates", "quantity": 2.0, "unit": "adet" }
                ],
                "steps": [
                    { "order": 1, "text": "Domatesleri doğrayıp servis edin." }
                ]
            }
        """.trimIndent()

        val result = LlmResponseValidator.validateAndMap(
            jsonString = json,
            provider = "gemini-3.8-flash",
            promptVersion = "prompt-v1.0",
            requestLanguage = "tr",
        )

        assertTrue(result is LlmResponseValidator.ValidationResult.Success)
        val response = (result as LlmResponseValidator.ValidationResult.Success).response
        assertEquals("tr", response.language)
        assertEquals("Türk mutfağı", response.cuisine)
        assertEquals("Bu uygulama tıbbi veya diyetetik tavsiye vermez.", response.disclaimer)
    }

    @Test
    fun `EN istekte bos malzeme adlari ingilizce yedek alir ve modelin hatali dil etiketi ezilir`() {
        val json = """
            {
                "title": "Butter Toast",
                "description": "Quick toast",
                "language": "tr",
                "servings": 1,
                "prepTimeMinutes": 5,
                "cookTimeMinutes": 5,
                "usedIngredients": [
                    { "id": "ing-1" },
                    { "id": "ing-2", "name": "butter" }
                ],
                "missingIngredients": [
                    { "id": "ing-m1", "name": "   " }
                ],
                "steps": [
                    { "order": 1, "text": "Spread butter on bread." }
                ],
                "allergenWarnings": []
            }
        """.trimIndent()

        val result = LlmResponseValidator.validateAndMap(
            jsonString = json,
            provider = "gemini-3.8-flash",
            promptVersion = "prompt-v1.0",
            requestLanguage = "en",
            requestedAllergens = listOf("milk"),
        )

        assertTrue(result is LlmResponseValidator.ValidationResult.Success)
        val response = (result as LlmResponseValidator.ValidationResult.Success).response
        assertEquals("en", response.language)
        assertEquals("Ingredient", response.usedIngredients[0].name)
        assertEquals("Missing Ingredient", response.missingIngredients[0].name)
        assertEquals(1, response.allergenWarnings.size)
        assertTrue(response.allergenWarnings.single().startsWith("Automatic check:"))
    }

    @Test
    fun `model bolge etiketli veya desteklenmeyen dil dondurse de kanonik dil uretilir`() {
        val enRegionJson = """
            {
                "title": "Toast",
                "language": "en-US",
                "servings": 1,
                "usedIngredients": [{ "name": "bread" }],
                "steps": [{ "order": 1, "text": "Toast the bread." }]
            }
        """.trimIndent()
        val unsupportedJson = """
            {
                "title": "Salata",
                "language": "fr-FR",
                "servings": 1,
                "usedIngredients": [{ "name": "domates" }],
                "steps": [{ "order": 1, "text": "Doğrayın." }]
            }
        """.trimIndent()

        val enResult = LlmResponseValidator.validateAndMap(
            jsonString = enRegionJson,
            provider = "gemini-3.8-flash",
            promptVersion = "prompt-v1.0",
        ) as LlmResponseValidator.ValidationResult.Success
        val fallbackResult = LlmResponseValidator.validateAndMap(
            jsonString = unsupportedJson,
            provider = "gemini-3.8-flash",
            promptVersion = "prompt-v1.0",
        ) as LlmResponseValidator.ValidationResult.Success

        assertEquals("en", enResult.response.language)
        assertEquals("tr", fallbackResult.response.language)
    }

    @Test
    fun `model olumsuz beyan dondurse de deterministik uyari ustte enjekte edilir`() {
        val trJson = """
            {
                "title": "Tereyağlı Sos",
                "description": "Klasik sos",
                "language": "tr",
                "servings": 2,
                "usedIngredients": [{ "name": "tereyağı", "quantity": 30.0, "unit": "g" }],
                "steps": [{ "order": 1, "text": "Tereyağını eritin." }],
                "allergenWarnings": ["Bu tarifte süt kullanılmamıştır."]
            }
        """.trimIndent()
        val enJson = """
            {
                "title": "Butter Sauce",
                "description": "Classic sauce",
                "language": "en",
                "servings": 2,
                "usedIngredients": [{ "name": "butter", "quantity": 30.0, "unit": "g" }],
                "steps": [{ "order": 1, "text": "Melt the butter." }],
                "allergenWarnings": ["Milk was omitted from this recipe."]
            }
        """.trimIndent()

        val trResult = LlmResponseValidator.validateAndMap(
            jsonString = trJson,
            provider = "gemini-3.8-flash",
            promptVersion = "prompt-v1.0",
            requestLanguage = "tr",
            requestedAllergens = listOf("süt"),
        ) as LlmResponseValidator.ValidationResult.Success
        val enResult = LlmResponseValidator.validateAndMap(
            jsonString = enJson,
            provider = "gemini-3.8-flash",
            promptVersion = "prompt-v1.0",
            requestLanguage = "en",
            requestedAllergens = listOf("milk"),
        ) as LlmResponseValidator.ValidationResult.Success

        assertEquals(2, trResult.response.allergenWarnings.size)
        assertTrue(trResult.response.allergenWarnings[0].startsWith("Otomatik kontrol:"))
        assertEquals("Bu tarifte süt kullanılmamıştır.", trResult.response.allergenWarnings[1])

        assertEquals(2, enResult.response.allergenWarnings.size)
        assertTrue(enResult.response.allergenWarnings[0].startsWith("Automatic check:"))
        assertEquals("Milk was omitted from this recipe.", enResult.response.allergenWarnings[1])
    }
}
