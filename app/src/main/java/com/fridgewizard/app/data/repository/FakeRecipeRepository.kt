package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.app.core.common.UuidIdGenerator
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeRequest
import com.fridgewizard.app.core.model.RecipeStep
import com.fridgewizard.app.domain.repository.RecipeRepository
import kotlinx.coroutines.delay

/**
 * Deterministik tarif üreticisi (ROADMAP 18 "Demo verisi" ilkesi).
 * Çıktı biçimi, TestSprite koşusu №1 ile doğrulanan backend kontratıyla
 * aynıdır; Faz 4'te gerçek backend istemcisiyle değiştirilecektir.
 *
 * [failureMode] test ve demo amaçlı hata senaryosu simülasyonu sağlar.
 */
class FakeRecipeRepository(
    private val simulatedDelayMillis: Long = 600L,
    private val idGenerator: IdGenerator = UuidIdGenerator(),
) : RecipeRepository {

    var failureMode: AppError? = null

    override suspend fun generateRecipe(request: RecipeRequest): AppResult<Recipe> {
        delay(simulatedDelayMillis)
        failureMode?.let { return AppResult.failure(it) }

        val mainIngredient = request.ingredients.first().name.trim()
        val turkish = request.language == RecipeLanguage.TURKISH
        return AppResult.success(
            Recipe(
                // Aynı ana malzemeyle üretilen farklı tariflerin Room'da
                // birbirini ezmemesi için kimlik her üretimde benzersiz üretilir.
                id = "rcp-fake-${idGenerator.newId()}",
                title = if (turkish) "Pratik $mainIngredient Tava" else "Quick $mainIngredient Skillet",
                description = if (turkish) {
                    "$mainIngredient ve mevcut malzemelerinizle hazırlanan basit bir tarif."
                } else {
                    "A simple recipe built around $mainIngredient and your available ingredients."
                },
                language = request.language,
                servings = request.servings,
                prepTimeMinutes = 10,
                cookTimeMinutes = 15,
                usedIngredients = request.ingredients.map {
                    RecipeIngredient(id = it.id, name = it.name.trim(), quantity = it.quantity, unit = it.unit)
                },
                missingIngredients = listOf(
                    RecipeIngredient(
                        id = "ing-olive-oil",
                        name = if (turkish) "zeytinyağı" else "olive oil",
                        quantity = 2.0,
                        unit = MeasurementUnit.TABLESPOON,
                    ),
                ),
                steps = buildSteps(mainIngredient, turkish),
                difficulty = "easy",
                // Tercih edilen mutfak varsa yanıta yansıtılır (issue #23);
                // yoksa dile göre varsayılan mutfak adı kullanılır.
                cuisine = request.cuisine ?: if (turkish) "Türk mutfağı" else "International",
                dietTags = request.dietTags,
                allergenWarnings = request.allergens.map { allergen ->
                    if (turkish) {
                        "Bu tarif '$allergen' alerjeni açısından filtrelendi; yine de etiketleri kontrol edin."
                    } else {
                        "This recipe was filtered for the allergen '$allergen'; please still check labels."
                    }
                },
                safetyNotes = listOf(
                    if (turkish) {
                        "Tavuk ve yumurtanın servis öncesi iyice piştiğinden emin olun."
                    } else {
                        "Ensure poultry and eggs are cooked through before serving."
                    },
                ),
            ),
        )
    }

    private fun buildSteps(mainIngredient: String, turkish: Boolean): List<RecipeStep> {
        val texts = if (turkish) {
            listOf(
                "Tüm malzemeleri hazırlayıp yıkayın, $mainIngredient malzemesini doğrayın.",
                "Bir tavayı orta ateşte az yağ ile ısıtın.",
                "$mainIngredient malzemesini ara sıra karıştırarak 6–8 dakika pişirin.",
                "Kalan malzemeleri ekleyin ve damak zevkinize göre baharatlayın.",
                "5 dakika daha pişirip sıcak servis edin.",
            )
        } else {
            listOf(
                "Prepare and wash all ingredients, chop the $mainIngredient.",
                "Heat a skillet over medium heat with a little oil.",
                "Cook the $mainIngredient for 6–8 minutes, stirring occasionally.",
                "Add remaining ingredients and season to taste.",
                "Cook for another 5 minutes and serve warm.",
            )
        }
        return texts.mapIndexed { index, text -> RecipeStep(order = index + 1, text = text) }
    }
}
