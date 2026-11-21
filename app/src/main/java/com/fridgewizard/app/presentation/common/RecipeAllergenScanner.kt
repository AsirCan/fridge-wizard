package com.fridgewizard.app.presentation.common

import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.shared.allergen.AllergenMatcher

/**
 * Bir tarifin kullanıcının güncel alerjen listesine göre istemci tarafında
 * yeniden taranması sonucu (issue #233, ADR-0024).
 *
 * @property warnings Tarifin kayıtlı/sunucu uyarıları ile yerel [AllergenMatcher]
 *   eşleşmelerinin tekilleştirilmiş birleşimi.
 * @property unmatchedAllergens Kullanıcının güncel alerjenlerinden bu taramada
 *   eşleşme üretmeyen ve mevcut olumlu uyarılarda da kapsanmayan girdiler;
 *   manuel kontrol hatırlatmasında kullanıcıya gösterilir.
 */
internal data class RecipeAllergenEvaluation(
    val warnings: List<String>,
    val unmatchedAllergens: List<String>,
)

internal object RecipeAllergenScanner {

    /**
     * Tarifi kullanıcının güncel [userAllergens] listesine karşı `:shared`
     * [AllergenMatcher] ile yeniden tarar ve sonuçları tarifin mevcut
     * [Recipe.allergenWarnings] listesiyle birleştirip tekilleştirir.
     *
     * Bu sayede #233 öncesi kaydedilmiş/geçmiş tariflerde veya üretimden sonra
     * ayarlara yeni alerjen eklendiğinde bilinen eş anlamlılar anında yakalanır
     * ve eşleşmeyen diğer alerjenler sessizce kapsam dışı bırakılmaz.
     */
    fun evaluate(
        recipe: Recipe,
        userAllergens: List<String>,
        language: String = recipe.language.code,
        displayTitle: String = recipe.title,
        personalNote: String? = null,
    ): RecipeAllergenEvaluation {
        val cleanAllergens = userAllergens.map(String::trim).filter(String::isNotEmpty)
        val existingWarnings = recipe.allergenWarnings.map(String::trim).filter(String::isNotEmpty)
        if (cleanAllergens.isEmpty()) {
            return RecipeAllergenEvaluation(
                warnings = existingWarnings,
                unmatchedAllergens = emptyList(),
            )
        }

        val extraTexts = buildList {
            val trimmedTitle = displayTitle.trim()
            if (trimmedTitle.isNotEmpty() && trimmedTitle != recipe.title.trim()) {
                add(trimmedTitle)
            }
            personalNote?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
        }

        val matches = AllergenMatcher.findMatches(
            allergens = cleanAllergens,
            title = recipe.title,
            description = recipe.description,
            ingredients = (recipe.usedIngredients + recipe.missingIngredients).map { it.name },
            steps = recipe.steps.map { it.text },
            extraTexts = extraTexts,
        )
        val mergedWarnings = AllergenMatcher.mergeWarnings(
            existingWarnings = existingWarnings,
            matches = matches,
            language = language,
        )

        val matchedKeys = matches.mapTo(HashSet()) { AllergenMatcher.normalize(it.userAllergen) }
        // Deterministik taramada doğrudan eşleşen ya da modelden gelen olumlu
        // bir uyarı satırında kapsanan alerjenler hatırlatma listesinden çıkarılır;
        // bir grubun deterministik uyarısı başka bir grubu hatırlatmadan düşürmez.
        val unmatched = cleanAllergens.filterNot { allergen ->
            AllergenMatcher.normalize(allergen) in matchedKeys ||
                AllergenMatcher.isCoveredByWarnings(allergen, existingWarnings)
        }

        return RecipeAllergenEvaluation(
            warnings = mergedWarnings,
            unmatchedAllergens = unmatched,
        )
    }
}
