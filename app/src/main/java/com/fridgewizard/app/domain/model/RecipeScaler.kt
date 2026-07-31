package com.fridgewizard.app.domain.model

import com.fridgewizard.shared.contract.RecipeRequestLimits
import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Tarif miktarlarını hedef porsiyona oransal ölçekler (Faz 6b F4).
 * Yalnız gösterim amaçlıdır; süreler ve adımlar değişmez (pişirme süresi
 * porsiyonla doğrusal ölçeklenmez). Sayılabilir birimler mutfak
 * gerçekliğine uygun olarak 0,5 adımına, ölçülü birimler 2 ondalığa
 * yuvarlanır; miktarlar sıfıra düşürülmez.
 */
object RecipeScaler {

    private val COUNT_UNITS = setOf(
        MeasurementUnit.PIECE,
        MeasurementUnit.CLOVE,
        MeasurementUnit.SLICE,
        MeasurementUnit.BUNCH,
    )

    fun scale(recipe: Recipe, targetServings: Int): Recipe {
        if (recipe.servings <= 0) return recipe
        val target = targetServings.coerceIn(RecipeRequestLimits.SERVINGS_RANGE)
        if (target == recipe.servings) return recipe
        val factor = target.toDouble() / recipe.servings
        return recipe.copy(
            servings = target,
            usedIngredients = recipe.usedIngredients.map { it.scaled(factor) },
            missingIngredients = recipe.missingIngredients.map { it.scaled(factor) },
        )
    }

    private fun RecipeIngredient.scaled(factor: Double): RecipeIngredient {
        val quantity = quantity ?: return this
        val raw = quantity * factor
        val rounded = if (unit in COUNT_UNITS) {
            max(0.5, (raw * 2).roundToLong() / 2.0)
        } else {
            max(0.01, (raw * 100).roundToLong() / 100.0)
        }
        return copy(quantity = rounded)
    }
}
