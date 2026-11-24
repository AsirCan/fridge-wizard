package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeRequest
import com.fridgewizard.app.core.model.RecipeStep
import com.fridgewizard.app.domain.repository.RecipeRepository
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResilientRecipeRepositoryTest {

    private class ScriptedRecipeRepository(
        vararg results: AppResult<Recipe>,
    ) : RecipeRepository {
        private val queue = ArrayDeque(results.toList())
        var callCount = 0
            private set
        var lastRequest: RecipeRequest? = null
            private set

        override suspend fun generateRecipe(request: RecipeRequest): AppResult<Recipe> {
            callCount++
            lastRequest = request
            return queue.removeFirst()
        }
    }

    private val request = RecipeRequest(
        ingredients = listOf(
            Ingredient(id = "ing-1", name = "yumurta", quantity = 3.0, unit = MeasurementUnit.PIECE),
        ),
        language = RecipeLanguage.TURKISH,
        servings = 2,
    )

    private val recipe = Recipe(
        id = "rcp-1",
        title = "Tarif",
        description = "Açıklama",
        language = RecipeLanguage.TURKISH,
        servings = 2,
        prepTimeMinutes = 10,
        cookTimeMinutes = 15,
        usedIngredients = listOf(
            RecipeIngredient(id = "ing-1", name = "yumurta", quantity = 3.0, unit = MeasurementUnit.PIECE),
        ),
        missingIngredients = emptyList(),
        steps = listOf(RecipeStep(order = 1, text = "Pişir.")),
        difficulty = "easy",
        cuisine = "Türk mutfağı",
        dietTags = emptyList(),
        allergenWarnings = emptyList(),
        safetyNotes = emptyList(),
    )

    private fun resilient(
        delegate: RecipeRepository,
        jitterMillis: Long = 100L,
    ) = ResilientRecipeRepository(
        delegate = delegate,
        baseRetryDelayMillis = 500L,
        maxRetryDelayMillis = 2_000L,
        jitterMillis = { jitterMillis },
    )

    @Test
    fun `first attempt success does not retry or delay`() = runTest {
        val delegate = ScriptedRecipeRepository(AppResult.success(recipe))
        val repository = resilient(delegate)

        val result = repository.generateRecipe(request)

        assertEquals(AppResult.success(recipe), result)
        assertEquals(1, delegate.callCount)
        assertEquals(0L, currentTime)
    }

    @Test
    fun `network error is retried once with backoff and jitter`() = runTest {
        val delegate = ScriptedRecipeRepository(
            AppResult.failure(AppError.Network),
            AppResult.success(recipe),
        )
        val repository = resilient(delegate, jitterMillis = 100L)

        val result = repository.generateRecipe(request)

        assertEquals(AppResult.success(recipe), result)
        assertEquals(2, delegate.callCount)
        assertEquals(600L, currentTime)
    }

    @Test
    fun `timeout error is retried once`() = runTest {
        val delegate = ScriptedRecipeRepository(
            AppResult.failure(AppError.Timeout),
            AppResult.success(recipe),
        )
        val repository = resilient(delegate)

        val result = repository.generateRecipe(request)

        assertEquals(AppResult.success(recipe), result)
        assertEquals(2, delegate.callCount)
    }

    @Test
    fun `invalid response is repaired with a single retry`() = runTest {
        val delegate = ScriptedRecipeRepository(
            AppResult.failure(AppError.InvalidResponse),
            AppResult.success(recipe),
        )
        val repository = resilient(delegate)

        val result = repository.generateRecipe(request)

        assertEquals(AppResult.success(recipe), result)
        assertEquals(2, delegate.callCount)
    }

    @Test
    fun `second failure is surfaced without a third attempt`() = runTest {
        val delegate = ScriptedRecipeRepository(
            AppResult.failure(AppError.Network),
            AppResult.failure(AppError.Timeout),
        )
        val repository = resilient(delegate)

        val result = repository.generateRecipe(request)

        assertEquals(AppResult.failure(AppError.Timeout), result)
        assertEquals(2, delegate.callCount)
    }

    @Test
    fun `validation error is not retried`() = runTest {
        val delegate = ScriptedRecipeRepository(
            AppResult.failure(AppError.Validation(ValidationCode.EMPTY_INGREDIENTS)),
        )
        val repository = resilient(delegate)

        val result = repository.generateRecipe(request)

        assertTrue(result is AppResult.Failure)
        assertEquals(1, delegate.callCount)
        assertEquals(0L, currentTime)
    }

    /**
     * Pin uyuşmazlığı (issue #37) yeniden denenmez: deterministik bir rettir,
     * ikinci deneme yalnız araya giren tarafa ikinci bir el sıkışma sunar.
     */
    @Test
    fun `insecure connection is not retried`() = runTest {
        val delegate = ScriptedRecipeRepository(AppResult.failure(AppError.InsecureConnection))
        val repository = resilient(delegate)

        val result = repository.generateRecipe(request)

        assertEquals(AppResult.failure(AppError.InsecureConnection), result)
        assertEquals(1, delegate.callCount)
        assertEquals(0L, currentTime)
    }

    @Test
    fun `unauthorized error is not retried`() = runTest {
        val delegate = ScriptedRecipeRepository(AppResult.failure(AppError.Unauthorized))
        val repository = resilient(delegate)

        repository.generateRecipe(request)

        assertEquals(1, delegate.callCount)
    }

    @Test
    fun `unknown error is not retried`() = runTest {
        val delegate = ScriptedRecipeRepository(AppResult.failure(AppError.Unknown()))
        val repository = resilient(delegate)

        repository.generateRecipe(request)

        assertEquals(1, delegate.callCount)
    }

    @Test
    fun `short retry-after is honored before retrying`() = runTest {
        val delegate = ScriptedRecipeRepository(
            AppResult.failure(AppError.RateLimited(retryAfterSeconds = 1)),
            AppResult.success(recipe),
        )
        val repository = resilient(delegate)

        val result = repository.generateRecipe(request)

        assertEquals(AppResult.success(recipe), result)
        assertEquals(2, delegate.callCount)
        assertEquals(1_000L, currentTime)
    }

    @Test
    fun `long retry-after is surfaced instead of blocking the user`() = runTest {
        val delegate = ScriptedRecipeRepository(
            AppResult.failure(AppError.RateLimited(retryAfterSeconds = 30)),
        )
        val repository = resilient(delegate)

        val result = repository.generateRecipe(request)

        assertEquals(AppResult.failure(AppError.RateLimited(30)), result)
        assertEquals(1, delegate.callCount)
        assertEquals(0L, currentTime)
    }

    @Test
    fun `rate limit without retry-after is not retried`() = runTest {
        val delegate = ScriptedRecipeRepository(
            AppResult.failure(AppError.RateLimited(retryAfterSeconds = null)),
        )
        val repository = resilient(delegate)

        repository.generateRecipe(request)

        assertEquals(1, delegate.callCount)
    }

    /**
     * Küresel günlük LLM tavanı (`SERVICE_CAPACITY_EXHAUSTED`, issue #232)
     * kişi başı hız sınırı değildir; yeniden deneme yapmadan tek istekte
     * kullanıcıya döndürülür.
     */
    @Test
    fun `service capacity exhausted is not retried`() = runTest {
        val delegate = ScriptedRecipeRepository(
            AppResult.failure(AppError.ServiceCapacityExhausted),
        )
        val repository = resilient(delegate)

        val result = repository.generateRecipe(request)

        assertEquals(AppResult.failure(AppError.ServiceCapacityExhausted), result)
        assertEquals(1, delegate.callCount)
        assertEquals(0L, currentTime)
    }

    @Test
    fun `zorunlu guncelleme hatasi yeniden denenmez`() = runTest {
        val delegate = ScriptedRecipeRepository(
            AppResult.failure(AppError.UpdateRequired),
        )
        val repository = resilient(delegate)

        val result = repository.generateRecipe(request)

        assertEquals(AppResult.failure(AppError.UpdateRequired), result)
        assertEquals(1, delegate.callCount)
        assertEquals(0L, currentTime)
    }

    @Test
    fun `gecici olarak kapali ozellik hatasi yeniden denenmez`() = runTest {
        val delegate = ScriptedRecipeRepository(
            AppResult.failure(AppError.FeatureTemporarilyUnavailable),
        )
        val repository = resilient(delegate)

        val result = repository.generateRecipe(request)

        assertEquals(AppResult.failure(AppError.FeatureTemporarilyUnavailable), result)
        assertEquals(1, delegate.callCount)
        assertEquals(0L, currentTime)
    }

    @Test
    fun `request is passed to the delegate unchanged`() = runTest {
        val delegate = ScriptedRecipeRepository(AppResult.success(recipe))
        val repository = resilient(delegate)

        repository.generateRecipe(request)

        assertEquals(request, delegate.lastRequest)
    }
}
