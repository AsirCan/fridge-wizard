package com.fridgewizard.app.domain.usecase

import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.model.ShoppingListItem
import com.fridgewizard.app.testing.FakeRecipeHistoryRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
import com.fridgewizard.app.testing.FakeShoppingListRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.sampleRecipe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #18: tek akışla tüm yerel kullanıcı verisinin silindiğini sabitler. */
class ClearAllUserDataUseCaseTest {

    private val saved = FakeSavedRecipeRepository()
    private val history = FakeRecipeHistoryRepository()
    private val shopping = FakeShoppingListRepository()
    private val prefs = FakeUserPreferencesRepository(
        initialLanguage = RecipeLanguage.ENGLISH,
        initialDietTags = setOf("vegan"),
        initialAllergens = listOf("fındık"),
    )
    private val useCase = ClearAllUserDataUseCase(saved, history, shopping, prefs)

    @Test
    fun `invoke clears every local data source and resets preferences`() = runTest {
        saved.save(sampleRecipe(id = "rcp-1"))
        history.record(sampleRecipe(id = "rcp-1"))
        shopping.addItemsMerging(
            listOf(
                ShoppingListItem(
                    id = "i1",
                    name = "yumurta",
                    quantity = 3.0,
                    unit = MeasurementUnit.PIECE,
                    addedAtEpochMillis = 1L,
                ),
            ),
        )

        useCase()

        assertTrue("kayıtlı tarifler silinmeli", saved.saved.isEmpty())
        assertTrue("geçmiş silinmeli", history.entries.isEmpty())
        assertTrue("alışveriş listesi silinmeli", shopping.items.isEmpty())
        assertNull("dil tercihi varsayılana dönmeli", prefs.preferredRecipeLanguage.first())
        assertTrue("diyet etiketleri boşalmalı", prefs.dietTags.first().isEmpty())
        assertTrue("alerjenler boşalmalı", prefs.allergens.first().isEmpty())
    }

    @Test
    fun `failure in a repository propagates to the caller`() = runTest {
        saved.failOnWrite = true

        var threw = false
        try {
            useCase()
        } catch (e: Exception) {
            threw = true
        }

        assertTrue("depo hatası çağırana iletilmeli", threw)
    }
}
