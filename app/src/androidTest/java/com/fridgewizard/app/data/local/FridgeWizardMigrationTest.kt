package com.fridgewizard.app.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Şema yükseltmelerinin veri kaybetmediğini doğrular (ROADMAP 13.7.1). */
@RunWith(AndroidJUnit4::class)
class FridgeWizardMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FridgeWizardDatabase::class.java,
    )

    @Test
    fun migrate1To2_preservesSavedRecipesAndCreatesShoppingList() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL(
                """
                INSERT INTO saved_recipes (
                    id, title, description, languageCode, servings,
                    prepTimeMinutes, cookTimeMinutes, difficulty, cuisine,
                    usedIngredientsJson, missingIngredientsJson, stepsJson,
                    dietTagsJson, allergenWarningsJson, safetyNotesJson, savedAtEpochMillis
                ) VALUES (
                    'rcp-1', 'Pratik Tava', 'Açıklama', 'tr', 2,
                    10, 15, 'easy', 'Türk mutfağı',
                    '[]', '[]', '[]',
                    '[]', '[]', '[]', 1000
                )
                """.trimIndent(),
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            2,
            true,
            FridgeWizardDatabase.MIGRATION_1_2,
        )

        db.query("SELECT id, title FROM saved_recipes").use { cursor ->
            assertTrue("saved recipe should survive the migration", cursor.moveToFirst())
            assertEquals("rcp-1", cursor.getString(0))
            assertEquals("Pratik Tava", cursor.getString(1))
        }

        db.execSQL(
            """
            INSERT INTO shopping_list_items (
                id, name, quantity, unit, isChecked, sourceRecipeTitle, addedAtEpochMillis
            ) VALUES ('sli-1', 'un', 1.5, 'kg', 0, NULL, 2000)
            """.trimIndent(),
        )
        db.query("SELECT COUNT(*) FROM shopping_list_items").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
    }

    @Test
    fun migrate2To3_preservesExistingDataAndCreatesHistory() {
        helper.createDatabase(TEST_DB, 2).apply {
            execSQL(
                """
                INSERT INTO saved_recipes (
                    id, title, description, languageCode, servings,
                    prepTimeMinutes, cookTimeMinutes, difficulty, cuisine,
                    usedIngredientsJson, missingIngredientsJson, stepsJson,
                    dietTagsJson, allergenWarningsJson, safetyNotesJson, savedAtEpochMillis
                ) VALUES (
                    'rcp-1', 'Pratik Tava', 'Açıklama', 'tr', 2,
                    10, 15, 'easy', 'Türk mutfağı',
                    '[]', '[]', '[]',
                    '[]', '[]', '[]', 1000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO shopping_list_items (
                    id, name, quantity, unit, isChecked, sourceRecipeTitle, addedAtEpochMillis
                ) VALUES ('sli-1', 'un', 1.5, 'kg', 0, NULL, 2000)
                """.trimIndent(),
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            3,
            true,
            FridgeWizardDatabase.MIGRATION_2_3,
        )

        db.query("SELECT COUNT(*) FROM saved_recipes").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM shopping_list_items").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }

        db.execSQL(
            """
            INSERT INTO recipe_history (id, payloadJson, generatedAtEpochMillis)
            VALUES ('rcp-h1', '{}', 3000)
            """.trimIndent(),
        )
        db.query("SELECT id FROM recipe_history").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("rcp-h1", cursor.getString(0))
        }
    }

    @Test
    fun migrate3To4_addsFavoriteColumnWithZeroDefault() {
        helper.createDatabase(TEST_DB, 3).apply {
            execSQL(
                """
                INSERT INTO saved_recipes (
                    id, title, description, languageCode, servings,
                    prepTimeMinutes, cookTimeMinutes, difficulty, cuisine,
                    usedIngredientsJson, missingIngredientsJson, stepsJson,
                    dietTagsJson, allergenWarningsJson, safetyNotesJson, savedAtEpochMillis
                ) VALUES (
                    'rcp-1', 'Pratik Tava', 'Açıklama', 'tr', 2,
                    10, 15, 'easy', 'Türk mutfağı',
                    '[]', '[]', '[]',
                    '[]', '[]', '[]', 1000
                )
                """.trimIndent(),
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            4,
            true,
            FridgeWizardDatabase.MIGRATION_3_4,
        )

        db.query("SELECT id, isFavorite FROM saved_recipes").use { cursor ->
            assertTrue("existing row should survive the migration", cursor.moveToFirst())
            assertEquals("rcp-1", cursor.getString(0))
            assertEquals("existing rows default to non-favorite", 0, cursor.getInt(1))
        }
    }

    /** v5: kalıcı kiler tablosu (issue #21). */
    @Test
    fun migrate4To5_createsPantryTableAndPreservesExistingData() {
        helper.createDatabase(TEST_DB, 4).apply {
            execSQL(
                """
                INSERT INTO shopping_list_items (
                    id, name, quantity, unit, isChecked, sourceRecipeTitle, addedAtEpochMillis
                ) VALUES ('sl-1', 'domates', 2.0, 'piece', 0, 'Pratik Tava', 5000)
                """.trimIndent(),
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            5,
            true,
            FridgeWizardDatabase.MIGRATION_4_5,
        )

        // Mevcut veri korunmalı: kiler tablosu eklemek başka tabloya dokunmaz.
        db.query("SELECT id, name FROM shopping_list_items").use { cursor ->
            assertTrue("existing shopping list row should survive", cursor.moveToFirst())
            assertEquals("sl-1", cursor.getString(0))
            assertEquals("domates", cursor.getString(1))
        }

        // Yeni tablo yazılabilir olmalı; SKT ve miktar null kabul eder.
        db.execSQL(
            """
            INSERT INTO pantry_items (id, name, quantity, unit, expiryEpochDay, addedAtEpochMillis)
            VALUES ('p-1', 'tuz', NULL, NULL, NULL, 6000)
            """.trimIndent(),
        )
        db.query("SELECT id, name, expiryEpochDay FROM pantry_items").use { cursor ->
            assertTrue("pantry row should be readable", cursor.moveToFirst())
            assertEquals("p-1", cursor.getString(0))
            assertEquals("tuz", cursor.getString(1))
            assertTrue("expiry is optional", cursor.isNull(2))
        }
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
