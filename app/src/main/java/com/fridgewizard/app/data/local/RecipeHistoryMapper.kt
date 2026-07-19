package com.fridgewizard.app.data.local

import com.fridgewizard.app.data.remote.dto.RecipeDto
import com.fridgewizard.app.data.remote.toDomain
import com.fridgewizard.app.data.remote.toDto
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeHistoryEntry
import kotlinx.serialization.json.Json

/**
 * Recipe ↔ RecipeHistoryEntity dönüşümü. Payload, API kontratının
 * [RecipeDto] şemasıyla saklanır; bozuk/uyumsuz satırlar `null` döner ve
 * çağıran tarafından atlanır (geçmiş, ana akışı asla bozmamalıdır).
 */
class RecipeHistoryMapper(
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    fun toEntity(recipe: Recipe, generatedAtEpochMillis: Long): RecipeHistoryEntity =
        RecipeHistoryEntity(
            id = recipe.id,
            payloadJson = json.encodeToString(RecipeDto.serializer(), recipe.toDto()),
            generatedAtEpochMillis = generatedAtEpochMillis,
        )

    fun toDomain(entity: RecipeHistoryEntity): RecipeHistoryEntry? = runCatching {
        RecipeHistoryEntry(
            recipe = json.decodeFromString(RecipeDto.serializer(), entity.payloadJson).toDomain(),
            generatedAtEpochMillis = entity.generatedAtEpochMillis,
        )
    }.getOrNull()
}
