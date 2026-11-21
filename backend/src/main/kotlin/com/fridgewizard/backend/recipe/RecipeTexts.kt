package com.fridgewizard.backend.recipe

import com.fridgewizard.backend.contract.UsedIngredient

/**
 * Dile göre tarif metinleri.
 *
 * `safetyNotes` ve `disclaimer` **hiçbir dilde boş olamaz**: feragat ve gıda
 * güvenliği uyarısı ürün gereğidir (ROADMAP §10.4.5, issue #10) ve kontrat
 * testi bunu her yanıtta doğrular.
 */
internal sealed class RecipeTexts(
    val defaultCuisine: String,
    val defaultIngredientName: String,
    val defaultMissingIngredientName: String,
    val missing: List<UsedIngredient>,
    val safetyNotes: List<String>,
    val disclaimer: String,
) {
    abstract fun title(main: String): String
    abstract fun description(main: String): String
    abstract fun steps(main: String): List<String>
    abstract fun allergenWarning(allergen: String): String

    object Turkish : RecipeTexts(
        defaultCuisine = "Türk mutfağı",
        defaultIngredientName = "Malzeme",
        defaultMissingIngredientName = "Eksik Malzeme",
        missing = listOf(UsedIngredient(id = "ing-olive-oil", name = "zeytinyağı", quantity = 2.0, unit = "tbsp")),
        safetyNotes = listOf("Tavuk ve yumurtanın servis öncesi iyice piştiğinden emin olun."),
        disclaimer = "Bu uygulama tıbbi veya diyetetik tavsiye vermez.",
    ) {
        override fun title(main: String) = "Pratik $main Tava"
        override fun description(main: String) =
            "$main ve mevcut malzemelerinizle hazırlanan basit ve hızlı bir tarif."

        override fun steps(main: String) = listOf(
            "Tüm malzemeleri hazırlayıp yıkayın, $main malzemesini doğrayın.",
            "Bir tavayı orta ateşte az yağ ile ısıtın.",
            "$main malzemesini ara sıra karıştırarak 6-8 dakika pişirin.",
            "Kalan malzemeleri ekleyin ve damak zevkinize göre baharatlayın.",
            "5 dakika daha pişirip sıcak servis edin.",
        )

        override fun allergenWarning(allergen: String) =
            "Bu tarif '$allergen' alerjeni açısından filtrelendi; yine de etiketleri kontrol edin."
    }

    object English : RecipeTexts(
        defaultCuisine = "International",
        defaultIngredientName = "Ingredient",
        defaultMissingIngredientName = "Missing Ingredient",
        missing = listOf(UsedIngredient(id = "ing-olive-oil", name = "olive oil", quantity = 2.0, unit = "tbsp")),
        safetyNotes = listOf("Ensure poultry and eggs are cooked through before serving."),
        disclaimer = "This app does not provide medical or dietary advice.",
    ) {
        override fun title(main: String) = "Quick $main Skillet"
        override fun description(main: String) =
            "A simple, fast recipe built around $main and your available ingredients."

        override fun steps(main: String) = listOf(
            "Prepare and wash all ingredients, chop the $main.",
            "Heat a skillet over medium heat with a little oil.",
            "Cook the $main for 6-8 minutes, stirring occasionally.",
            "Add remaining ingredients and season to taste.",
            "Cook for another 5 minutes and serve warm.",
        )

        override fun allergenWarning(allergen: String) =
            "This recipe was filtered for the allergen '$allergen'; please still check labels."
    }

    companion object {
        fun forLanguage(language: String): RecipeTexts =
            if (language.trim().lowercase().startsWith("tr")) Turkish else English
    }
}
