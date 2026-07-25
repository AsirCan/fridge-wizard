package com.fridgewizard.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * "Tüm verilerimi sil" akışının veri tabanı seviyesindeki karşılığını gerçek
 * SQLite üzerinde doğrular (issue #18): yeni [SavedRecipeDao.deleteAll] ve
 * [ShoppingListDao.deleteAll] tabloları tam olarak boşaltır — dosya düzeyinde
 * doğrulama. (Geçmiş için [RecipeHistoryDaoTest] ayrıca clear'ı kapsar.)
 */
@RunWith(AndroidJUnit4::class)
class DeleteAllDaoTest {

    private lateinit var database: FridgeWizardDatabase
    private lateinit var savedDao: SavedRecipeDao
    private lateinit var shoppingDao: ShoppingListDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FridgeWizardDatabase::class.java,
        ).build()
        savedDao = database.savedRecipeDao()
        shoppingDao = database.shoppingListDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun savedEntity(id: String) = SavedRecipeEntity(
        id = id,
        title = "Tarif $id",
        description = "Açıklama",
        languageCode = "tr",
        servings = 2,
        prepTimeMinutes = 10,
        cookTimeMinutes = 15,
        difficulty = "easy",
        cuisine = "Türk mutfağı",
        usedIngredientsJson = "[]",
        missingIngredientsJson = "[]",
        stepsJson = "[]",
        dietTagsJson = "[]",
        allergenWarningsJson = "[]",
        safetyNotesJson = "[]",
        savedAtEpochMillis = 1L,
    )

    private fun shoppingEntity(id: String) = ShoppingListItemEntity(
        id = id,
        name = "yumurta",
        quantity = 3.0,
        unit = "piece",
        isChecked = false,
        sourceRecipeTitle = null,
        addedAtEpochMillis = 1L,
    )

    @Test
    fun savedRecipeDao_deleteAll_removesEverything() = runBlocking {
        savedDao.upsert(savedEntity("rcp-1"))
        savedDao.upsert(savedEntity("rcp-2"))
        assertEquals(2, savedDao.observeAll().first().size)

        savedDao.deleteAll()

        assertTrue(savedDao.observeAll().first().isEmpty())
    }

    @Test
    fun shoppingListDao_deleteAll_removesCheckedAndUnchecked() = runBlocking {
        shoppingDao.insertAll(
            listOf(
                shoppingEntity("i1"),
                shoppingEntity("i2").copy(isChecked = true),
            ),
        )
        assertEquals(2, shoppingDao.observeAll().first().size)

        shoppingDao.deleteAll()

        assertTrue(shoppingDao.observeAll().first().isEmpty())
    }
}
