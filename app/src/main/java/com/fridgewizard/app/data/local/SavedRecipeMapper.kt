package com.fridgewizard.app.data.local

import com.fridgewizard.app.core.common.SearchText
import com.fridgewizard.app.data.remote.dto.RecipeIngredientDto
import com.fridgewizard.app.data.remote.dto.RecipeStepDto
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeStep
import com.fridgewizard.app.core.model.SavedRecipe
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * `searchableText` sütununun tek üreticisi (issue #34, #202).
 *
 * Kullanıcı adı varsa AI başlığından **önce** katlanır; arama ikisini de
 * bulmalı çünkü kullanıcı listede gördüğü adı yazar. Fonksiyonun tek yerde
 * durması bilinçli: migration, yazım ve yeniden kayıt aynı ifadeyi
 * kullanmazsa arama sonuçları yazma yoluna göre değişir.
 */
fun searchableTextOf(title: String, userTitle: String?): String =
    SearchText.fold(
        listOfNotNull(userTitle?.takeIf { it.isNotBlank() }, title).joinToString(" "),
    )

/** Boş/boşluk metni `null`'a indirger; "ad verilmedi" ile "ad temizlendi" aynı anlama gelir. */
internal fun String?.normalizedOrNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

/** Recipe ↔ SavedRecipeEntity dönüşümü; liste alanları JSON sütunlarına yazılır. */
class SavedRecipeMapper(
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private val ingredientListSerializer = ListSerializer(RecipeIngredientDto.serializer())
    private val stepListSerializer = ListSerializer(RecipeStepDto.serializer())
    private val stringListSerializer = ListSerializer(String.serializer())

    fun toEntity(
        recipe: Recipe,
        savedAtEpochMillis: Long,
        sourceUrl: String? = null,
        userTitle: String? = null,
        userNote: String? = null,
    ): SavedRecipeEntity {
        val normalizedTitle = userTitle.normalizedOrNull()
        return SavedRecipeEntity(
            id = recipe.id,
            title = recipe.title,
            description = recipe.description,
            languageCode = recipe.language.code,
            servings = recipe.servings,
            prepTimeMinutes = recipe.prepTimeMinutes,
            cookTimeMinutes = recipe.cookTimeMinutes,
            difficulty = recipe.difficulty,
            cuisine = recipe.cuisine,
            usedIngredientsJson = json.encodeToString(ingredientListSerializer, recipe.usedIngredients.map { it.toDto() }),
            missingIngredientsJson = json.encodeToString(ingredientListSerializer, recipe.missingIngredients.map { it.toDto() }),
            stepsJson = json.encodeToString(stepListSerializer, recipe.steps.map { RecipeStepDto(it.order, it.text) }),
            dietTagsJson = json.encodeToString(stringListSerializer, recipe.dietTags),
            allergenWarningsJson = json.encodeToString(stringListSerializer, recipe.allergenWarnings),
            safetyNotesJson = json.encodeToString(stringListSerializer, recipe.safetyNotes),
            savedAtEpochMillis = savedAtEpochMillis,
            // Arama SQL'de çalıştığı için katlama yazım anında yapılır (issue #34).
            searchableText = searchableTextOf(recipe.title, normalizedTitle),
            sourceUrl = sourceUrl,
            userTitle = normalizedTitle,
            userNote = userNote.normalizedOrNull(),
        )
    }

    fun toDomain(entity: SavedRecipeEntity): SavedRecipe = SavedRecipe(
        recipe = Recipe(
            id = entity.id,
            title = entity.title,
            description = entity.description,
            language = RecipeLanguage.entries.firstOrNull { it.code == entity.languageCode }
                ?: RecipeLanguage.ENGLISH,
            servings = entity.servings,
            prepTimeMinutes = entity.prepTimeMinutes,
            cookTimeMinutes = entity.cookTimeMinutes,
            usedIngredients = json.decodeFromString(ingredientListSerializer, entity.usedIngredientsJson).map { it.toDomainIngredient() },
            missingIngredients = json.decodeFromString(ingredientListSerializer, entity.missingIngredientsJson).map { it.toDomainIngredient() },
            steps = json.decodeFromString(stepListSerializer, entity.stepsJson).map { RecipeStep(it.order, it.text) },
            difficulty = entity.difficulty,
            cuisine = entity.cuisine,
            dietTags = json.decodeFromString(stringListSerializer, entity.dietTagsJson),
            allergenWarnings = json.decodeFromString(stringListSerializer, entity.allergenWarningsJson),
            safetyNotes = json.decodeFromString(stringListSerializer, entity.safetyNotesJson),
        ),
        isFavorite = entity.isFavorite,
        sourceUrl = entity.sourceUrl,
        userTitle = entity.userTitle,
        userNote = entity.userNote,
        cookCount = entity.cookCount,
        lastCookedAtEpochMillis = entity.lastCookedAtEpochMillis,
    )

    private fun RecipeIngredient.toDto() = RecipeIngredientDto(
        id = id,
        name = name,
        quantity = quantity,
        unit = unit?.canonical,
    )

    private fun RecipeIngredientDto.toDomainIngredient() = RecipeIngredient(
        id = id ?: "ing-${name.lowercase().hashCode()}",
        name = name,
        quantity = quantity,
        unit = unit?.let { MeasurementUnit.fromRaw(it) },
    )
}
