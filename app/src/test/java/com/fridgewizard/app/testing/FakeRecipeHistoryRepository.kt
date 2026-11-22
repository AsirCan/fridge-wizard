package com.fridgewizard.app.testing

import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeHistoryEntry
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Bellek içi tarif geçmişi; gerçek uygulamayla aynı kuralları taklit eder:
 * kimliğe göre upsert, [RecipeHistoryRepository.MAX_ENTRIES] sınırı ve
 * en yeniden eskiye sıralama. [failOnWrite] kalıcılık hatası simüle eder.
 */
class FakeRecipeHistoryRepository(
    private val clock: () -> Long = System::currentTimeMillis,
) : RecipeHistoryRepository {

    var failOnWrite: Boolean = false
    var recordCallCount: Int = 0
        private set

    private val _entries = MutableStateFlow<List<RecipeHistoryEntry>>(emptyList())
    val entries: List<RecipeHistoryEntry> get() = _entries.value

    override fun observeHistory(): Flow<List<RecipeHistoryEntry>> = _entries

    override suspend fun record(recipe: Recipe) {
        recordCallCount++
        if (failOnWrite) throw IOException("simulated history persistence failure")
        val updated = _entries.value.filterNot { it.recipe.id == recipe.id } +
            RecipeHistoryEntry(recipe = recipe, generatedAtEpochMillis = clock())
        _entries.value = updated
            .sortedByDescending { it.generatedAtEpochMillis }
            .take(RecipeHistoryRepository.MAX_ENTRIES)
    }

    override suspend fun delete(recipeId: String) {
        if (failOnWrite) throw IOException("simulated history persistence failure")
        _entries.value = _entries.value.filterNot { it.recipe.id == recipeId }
    }

    override suspend fun clear() {
        if (failOnWrite) throw IOException("simulated history persistence failure")
        _entries.value = emptyList()
    }

    fun seed(entries: List<RecipeHistoryEntry>) {
        _entries.value = entries.sortedByDescending { it.generatedAtEpochMillis }
    }
}
