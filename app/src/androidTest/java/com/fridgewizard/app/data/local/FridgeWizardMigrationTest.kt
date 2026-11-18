package com.fridgewizard.app.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewizard.app.core.common.SearchText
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

    /**
     * v6: SQL seviyesinde arama için denormalize başlık (issue #34).
     *
     * Kritik nokta mevcut satırların doldurulmasıdır: kolon boş kalsaydı
     * yükseltmeden önce kaydedilmiş tarifler aramada **hiç** görünmezdi.
     * Katlama SQL ile üretilemediği için migration satırları okuyup
     * `SearchText.fold`'u uyguluyor; bu test o paritenin korunduğunu
     * doğrular (aksan ve İ/ı vakaları dahil).
     */
    @Test
    fun migrate5To6_backfillsSearchableTextForExistingRows() {
        helper.createDatabase(TEST_DB, 5).apply {
            listOf(
                "rcp-1" to "Sütlaç",
                "rcp-2" to "İncir Tatlısı",
                "rcp-3" to "Izgara Köfte",
            ).forEach { (id, title) ->
                execSQL(
                    """
                    INSERT INTO saved_recipes (
                        id, title, description, languageCode, servings,
                        prepTimeMinutes, cookTimeMinutes, difficulty, cuisine,
                        usedIngredientsJson, missingIngredientsJson, stepsJson,
                        dietTagsJson, allergenWarningsJson, safetyNotesJson,
                        savedAtEpochMillis, isFavorite
                    ) VALUES (
                        '$id', '$title', 'Açıklama', 'tr', 2,
                        10, 15, 'easy', 'Türk mutfağı',
                        '[]', '[]', '[]',
                        '[]', '[]', '[]', 1000, 0
                    )
                    """.trimIndent(),
                )
            }
            close()
        }

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            6,
            true,
            FridgeWizardDatabase.MIGRATION_5_6,
        )

        val backfilled = mutableMapOf<String, String>()
        db.query("SELECT id, title, searchableText FROM saved_recipes").use { cursor ->
            while (cursor.moveToNext()) {
                backfilled[cursor.getString(0)] = cursor.getString(2)
                // Başlık olduğu gibi korunmalı; yalnız yeni kolon eklendi.
                assertTrue("başlık kaybolmamalı", cursor.getString(1).isNotEmpty())
            }
        }

        assertEquals(3, backfilled.size)
        assertEquals("sutlac", backfilled["rcp-1"])
        assertEquals(SearchText.fold("İncir Tatlısı"), backfilled["rcp-2"])
        assertEquals(SearchText.fold("Izgara Köfte"), backfilled["rcp-3"])

        // Doldurulan değer aramada gerçekten eşleşmeli: aksansız yazım tutmalı.
        db.query(
            "SELECT id FROM saved_recipes WHERE searchableText LIKE '%' || ? || '%' ESCAPE '\\'",
            arrayOf(SearchText.fold("sutlac")),
        ).use { cursor ->
            assertTrue("aksansız arama migration sonrası eşleşmeli", cursor.moveToFirst())
            assertEquals("rcp-1", cursor.getString(0))
        }
    }

    /** Kayıt yokken de migration çalışmalı (temiz kurulumdan yükseltme). */
    @Test
    fun migrate5To6_worksWithNoExistingRows() {
        helper.createDatabase(TEST_DB, 5).apply { close() }

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            6,
            true,
            FridgeWizardDatabase.MIGRATION_5_6,
        )

        db.query("SELECT COUNT(*) FROM saved_recipes").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
    }

    /**
     * v7: reyon sütunu eklenir ve alışveriş listesi kalemleri yerinde kalır
     * (issue #151).
     *
     * Yeni sütunun mevcut satırlarda `NULL` kalması **kasıtlıdır**: sütun yalnız
     * kullanıcının elle verdiği kararı taşır. Migration sırasında sınıflandırıcı
     * ile doldurulsaydı o günkü sözlük satırlara donar ve kullanıcı hiç vermediği
     * bir kararla baş başa kalırdı.
     */
    @Test
    fun migrate6To7_preservesShoppingItemsAndAddsAisleColumn() {
        helper.createDatabase(TEST_DB, 6).apply {
            execSQL(
                """
                INSERT INTO shopping_list_items (
                    id, name, quantity, unit, isChecked, sourceRecipeTitle, addedAtEpochMillis
                ) VALUES ('sli-1', 'domates', 2.0, 'adet', 0, NULL, 2000)
                """.trimIndent(),
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            7,
            true,
            FridgeWizardDatabase.MIGRATION_6_7,
        )

        db.query("SELECT name, aisleOverride FROM shopping_list_items WHERE id = 'sli-1'").use { cursor ->
            assertTrue("alışveriş kalemi migration sonrası durmalı", cursor.moveToFirst())
            assertEquals("domates", cursor.getString(0))
            assertTrue("mevcut satırın reyonu NULL kalmalı", cursor.isNull(1))
        }

        // Sütun gerçekten yazılabilir olmalı; yalnız şemada görünmesi yetmez.
        db.execSQL("UPDATE shopping_list_items SET aisleOverride = 'DRY_GOODS' WHERE id = 'sli-1'")
        db.query("SELECT aisleOverride FROM shopping_list_items WHERE id = 'sli-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("DRY_GOODS", cursor.getString(0))
        }
    }

    /**
     * v8: reyon tablosu eklenir ve **`aisleOverride` sütununa dokunulmaz**
     * (issue #154).
     *
     * Bu testin asıl konusu ikinci cümle. #151'de o sütun enum adı saklıyordu;
     * #154'te anlamı "reyon kimliği"ne genişledi ve yerleşik reyonların kimliği
     * enum adının aynısı seçildiği için saklanan değerler **olduğu gibi**
     * geçerli kaldı. Kimlikler farklı seçilseydi burada satır satır çeviri
     * gerekirdi; çevirinin ıskaladığı her satır da kullanıcının elle verdiği
     * kararın sessizce kaybolması demek olurdu.
     */
    @Test
    fun migrate7To8_createsAisleTableAndKeepsExistingOverrides() {
        helper.createDatabase(TEST_DB, 7).apply {
            execSQL(
                """
                INSERT INTO shopping_list_items (
                    id, name, quantity, unit, isChecked, sourceRecipeTitle,
                    addedAtEpochMillis, aisleOverride
                ) VALUES ('sli-1', 'domates', 2.0, 'adet', 0, NULL, 2000, 'DRY_GOODS')
                """.trimIndent(),
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            8,
            true,
            FridgeWizardDatabase.MIGRATION_7_8,
        )

        // Kullanıcının #151'de verdiği karar yükseltmeden sağ çıktı.
        db.query("SELECT aisleOverride FROM shopping_list_items WHERE id = 'sli-1'").use { cursor ->
            assertTrue("alışveriş kalemi migration sonrası durmalı", cursor.moveToFirst())
            assertEquals("DRY_GOODS", cursor.getString(0))
        }

        // Yeni tablo yazılabilir; tohumlama migration'da değil depoda yapılıyor,
        // bu yüzden tablo burada bilerek **boş** doğuyor.
        db.query("SELECT COUNT(*) FROM grocery_aisles").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        db.execSQL(
            "INSERT INTO grocery_aisles (id, customName, ordering) VALUES ('PRODUCE', NULL, 0)",
        )
        db.query("SELECT id, customName, ordering FROM grocery_aisles").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("PRODUCE", cursor.getString(0))
            assertTrue("kullanıcı adı vermemişse NULL kalmalı", cursor.isNull(1))
            assertEquals(0, cursor.getInt(2))
        }
    }

    /**
     * v9: içe aktarılan tarifin kaynak adresi (issue #150).
     *
     * Sütun **nullable ve varsayılansız** ve bu testin asıl konusu o: var olan
     * satırların hiçbiri içe aktarılmadı, yani doldurulacak bir değer yok.
     * `DEFAULT ''` verilseydi *"kaynağı boş"* ile *"kaynağı yok"* ayrımı
     * kaybolurdu ve ekran, üretilmiş bir tarifin altında boş bir kaynak satırı
     * çizmeye çalışırdı.
     */
    @Test
    fun migrate8To9_addsNullableSourceUrlAndKeepsExistingRecipes() {
        helper.createDatabase(TEST_DB, 8).apply {
            execSQL(
                """
                INSERT INTO saved_recipes (
                    id, title, description, languageCode, servings,
                    prepTimeMinutes, cookTimeMinutes, difficulty, cuisine,
                    usedIngredientsJson, missingIngredientsJson, stepsJson,
                    dietTagsJson, allergenWarningsJson, safetyNotesJson,
                    savedAtEpochMillis, isFavorite, searchableText
                ) VALUES (
                    'rcp-uretilen', 'Menemen', 'Açıklama', 'tr', 2,
                    5, 10, 'easy', 'Türk mutfağı',
                    '[]', '[]', '[]',
                    '[]', '[]', '[]', 1000, 1, 'menemen'
                )
                """.trimIndent(),
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            9,
            true,
            FridgeWizardDatabase.MIGRATION_8_9,
        )

        db.query("SELECT title, isFavorite, sourceUrl FROM saved_recipes WHERE id = 'rcp-uretilen'")
            .use { cursor ->
                assertTrue("kayıtlı tarif migration sonrası durmalı", cursor.moveToFirst())
                assertEquals("Menemen", cursor.getString(0))
                assertEquals("favori işareti korunmalı", 1, cursor.getInt(1))
                assertTrue(
                    "üretilen tarifin kaynağı NULL kalmalı, boş dize değil",
                    cursor.isNull(2),
                )
            }

        // Yeni sütun yazılabilir ve okunan değer aynen geri geliyor.
        db.execSQL(
            """
            INSERT INTO saved_recipes (
                id, title, description, languageCode, servings,
                prepTimeMinutes, cookTimeMinutes, difficulty, cuisine,
                usedIngredientsJson, missingIngredientsJson, stepsJson,
                dietTagsJson, allergenWarningsJson, safetyNotesJson,
                savedAtEpochMillis, isFavorite, searchableText, sourceUrl
            ) VALUES (
                'rcp-ice-aktarilan', 'Kek', '', 'tr', 4,
                15, 45, '', '',
                '[]', '[]', '[]',
                '[]', '[]', '[]', 2000, 0, 'kek', 'https://ornek.com/kek'
            )
            """.trimIndent(),
        )
        db.query("SELECT sourceUrl FROM saved_recipes WHERE id = 'rcp-ice-aktarilan'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("https://ornek.com/kek", cursor.getString(0))
        }
    }

    /**
     * v10: sahiplenme sütunları ve pişirme sayacı (issue #202).
     *
     * **Backfill yok ve bu testin asıl konusu o.** `userTitle` mevcut
     * satırlarda `NULL` kalıyor; `searchableText` yalnız AI başlığını
     * katladığı için değeri değişmiyor ve satır aramada bulunmaya devam
     * ediyor. Mevcut satırlara ad uydurulsaydı arama, kullanıcının hiç
     * yazmadığı bir metinle eşleşirdi. `cookCount` `0` ve son pişirme
     * zamanı `NULL` çünkü eski kayıtların pişirildiğine dair kanıt yok.
     */
    @Test
    fun migrate9To10_addsPersonalizationColumnsWithNoBackfill() {
        helper.createDatabase(TEST_DB, 9).apply {
            execSQL(
                """
                INSERT INTO saved_recipes (
                    id, title, description, languageCode, servings,
                    prepTimeMinutes, cookTimeMinutes, difficulty, cuisine,
                    usedIngredientsJson, missingIngredientsJson, stepsJson,
                    dietTagsJson, allergenWarningsJson, safetyNotesJson,
                    savedAtEpochMillis, isFavorite, searchableText, sourceUrl
                ) VALUES (
                    'rcp-v9', 'Sütlaç', 'Açıklama', 'tr', 2,
                    10, 15, 'easy', 'Türk mutfağı',
                    '[]', '[]', '[]',
                    '[]', '[]', '[]', 1000, 1, 'sutlac', 'https://ornek.com/sutlac'
                )
                """.trimIndent(),
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            10,
            true,
            FridgeWizardDatabase.MIGRATION_9_10,
        )

        db.query(
            """
            SELECT title, isFavorite, searchableText, sourceUrl,
                   userTitle, userNote, cookCount, lastCookedAtEpochMillis
            FROM saved_recipes WHERE id = 'rcp-v9'
            """.trimIndent(),
        ).use { cursor ->
            assertTrue("v9 satırı migration sonrası durmalı", cursor.moveToFirst())
            assertEquals("Sütlaç", cursor.getString(0))
            assertEquals("favori işareti korunmalı", 1, cursor.getInt(1))
            assertEquals("searchableText değişmemeli", "sutlac", cursor.getString(2))
            assertEquals("https://ornek.com/sutlac", cursor.getString(3))
            assertTrue("kullanıcı adı yok, boş dize değil", cursor.isNull(4))
            assertTrue("kullanıcı notu yok", cursor.isNull(5))
            assertEquals("sayaç sıfırdan başlar", 0, cursor.getInt(6))
            assertTrue("geçmişe dönük pişirme zamanı uydurulmamalı", cursor.isNull(7))
        }

        // Backfill yapılmadığı halde eski satır aramada bulunuyor.
        db.query(
            "SELECT id FROM saved_recipes WHERE searchableText LIKE '%' || ? || '%' ESCAPE '\\'",
            arrayOf(SearchText.fold("sutlac")),
        ).use { cursor ->
            assertTrue("backfill'siz de arama eşleşmeli", cursor.moveToFirst())
            assertEquals("rcp-v9", cursor.getString(0))
        }

        // Dört sütun da yazılabilir olmalı; yalnız şemada görünmesi yetmez.
        db.execSQL(
            """
            UPDATE saved_recipes
            SET userTitle = 'Anne Sütlacı', userNote = 'Annemin ölçüsü',
                cookCount = 3, lastCookedAtEpochMillis = 4242
            WHERE id = 'rcp-v9'
            """.trimIndent(),
        )
        db.query(
            "SELECT userTitle, userNote, cookCount, lastCookedAtEpochMillis FROM saved_recipes WHERE id = 'rcp-v9'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Anne Sütlacı", cursor.getString(0))
            assertEquals("Annemin ölçüsü", cursor.getString(1))
            assertEquals(3, cursor.getInt(2))
            assertEquals(4242L, cursor.getLong(3))
        }
    }

    /**
     * **Tam zincir**: v1'de kurulmuş bir veritabanı, aradaki her adım sırayla
     * uygulanarak bugünkü sürüme çıkar (issue #28).
     *
     * Adımların tek tek yeşil olması zincirin yeşil olduğunu göstermez: her
     * test kendi başlangıç şemasını `createDatabase(n)` ile Room'a kurdurur,
     * yani bir önceki migration'ın **gerçekte ürettiği** şemayı değil, Room'un
     * o sürüm için beklediği şemayı görür. İkisi ayrışırsa — bir migration
     * şemayı doğru ama farklı kurarsa — bunu yalnız zincir yakalar. Gerçek
     * kullanıcı yolu da budur: v1'den kurup bugüne gelen cihaz.
     */
    @Test
    fun migrate1To10_appliesEveryStepInOrder() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL(
                """
                INSERT INTO saved_recipes (
                    id, title, description, languageCode, servings,
                    prepTimeMinutes, cookTimeMinutes, difficulty, cuisine,
                    usedIngredientsJson, missingIngredientsJson, stepsJson,
                    dietTagsJson, allergenWarningsJson, safetyNotesJson, savedAtEpochMillis
                ) VALUES (
                    'rcp-zincir', 'Sütlaç', 'Açıklama', 'tr', 2,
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
            10,
            true,
            *FridgeWizardDatabase.ALL_MIGRATIONS,
        )

        // v1'deki satır dokuz sürüm sonra hâlâ yerinde.
        db.query(
            "SELECT title, userTitle, cookCount FROM saved_recipes WHERE id = 'rcp-zincir'",
        ).use { cursor ->
            assertTrue("v1'de yazılan satır zincir sonunda kaybolmamalı", cursor.moveToFirst())
            assertEquals("Sütlaç", cursor.getString(0))
            assertTrue("zincir kullanıcı adı uydurmamalı", cursor.isNull(1))
            assertEquals("zincir pişirme geçmişi uydurmamalı", 0, cursor.getInt(2))
        }

        // v6'nın denormalize sütunu zincir boyunca da dolduruluyor.
        db.query(
            "SELECT id FROM saved_recipes WHERE searchableText LIKE '%' || ? || '%'",
            arrayOf(SearchText.fold("sutlac")),
        ).use { cursor ->
            assertTrue("aksansız arama zincir sonunda da eşleşmeli", cursor.moveToFirst())
            assertEquals("rcp-zincir", cursor.getString(0))
        }

        // Yol boyunca eklenen tabloların hepsi ayakta.
        listOf("shopping_list_items", "recipe_history", "pantry_items", "grocery_aisles").forEach { table ->
            db.query("SELECT COUNT(*) FROM $table").use { cursor ->
                assertTrue("$table zincir sonunda var olmalı", cursor.moveToFirst())
            }
        }
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
