package com.fridgewizard.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fridgewizard.app.core.common.SearchText

@Database(
    entities = [
        SavedRecipeEntity::class,
        ShoppingListItemEntity::class,
        RecipeHistoryEntity::class,
        PantryItemEntity::class,
        GroceryAisleEntity::class,
    ],
    version = 10,
    exportSchema = true,
)
abstract class FridgeWizardDatabase : RoomDatabase() {
    abstract fun savedRecipeDao(): SavedRecipeDao
    abstract fun shoppingListDao(): ShoppingListDao
    abstract fun recipeHistoryDao(): RecipeHistoryDao
    abstract fun pantryDao(): PantryDao
    abstract fun groceryAisleDao(): GroceryAisleDao

    companion object {
        const val NAME = "fridge_wizard.db"

        /** v2: çevrimdışı alışveriş listesi tablosu (ROADMAP 12.6.4). */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `shopping_list_items` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `quantity` REAL,
                        `unit` TEXT,
                        `isChecked` INTEGER NOT NULL,
                        `sourceRecipeTitle` TEXT,
                        `addedAtEpochMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        /** v3: üretilen tariflerin geçmişi (Faz 6b F2). */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recipe_history` (
                        `id` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `generatedAtEpochMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        /** v4: kayıtlı tariflerde favori işareti (Faz 6b F3). */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `saved_recipes` ADD COLUMN `isFavorite` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        /** v5: kalıcı kiler tablosu (ROADMAP §12a F6, issue #21). */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pantry_items` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `quantity` REAL,
                        `unit` TEXT,
                        `expiryEpochDay` INTEGER,
                        `addedAtEpochMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        /**
         * v6: kayıtlı tariflerde SQL seviyesinde arama için denormalize
         * başlık (issue #34).
         *
         * Mevcut satırlar SQL ile doldurulamaz: [SearchText.fold] NFD
         * ayrıştırıp kombine işaretleri atıyor ve Türkçe `ı`'yı `i`'ye
         * çeviriyor. SQLite'ın `lower()`/`replace()` zinciriyle bunu taklit
         * etmek, aksan tablosunu elle yazmak ve davranış paritesini kaybetmek
         * demekti. Bunun yerine satırlar okunup katlama aynı fonksiyonla
         * uygulanıyor — tek kaynak korunuyor.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `saved_recipes` ADD COLUMN `searchableText` TEXT NOT NULL DEFAULT ''",
                )

                val titlesById = mutableListOf<Pair<String, String>>()
                db.query("SELECT `id`, `title` FROM `saved_recipes`").use { cursor ->
                    while (cursor.moveToNext()) {
                        titlesById += cursor.getString(0) to cursor.getString(1)
                    }
                }
                titlesById.forEach { (id, title) ->
                    db.execSQL(
                        "UPDATE `saved_recipes` SET `searchableText` = ? WHERE `id` = ?",
                        arrayOf(SearchText.fold(title), id),
                    )
                }
            }
        }

        /**
         * v7: alışveriş listesinde kullanıcının elle seçtiği reyon (issue #151).
         *
         * Sütun **yalnız geçersiz kılmayı** taşır, çözülmüş reyonu değil; bu
         * yüzden mevcut satırlar için doldurulacak bir değer yok ve
         * `NULL`'da bırakılıyorlar. Sınıflandırıcı ile hesaplanmış bir değer
         * yazılsaydı yükseltme anındaki sözlük satırlara **donardı**: sözlük
         * sonradan iyileştiğinde eski kalemler yanlış reyonlarında kalır,
         * üstelik kullanıcı hiç öyle bir seçim yapmamış olurdu.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `shopping_list_items` ADD COLUMN `aisleOverride` TEXT",
                )
            }
        }

        /**
         * v8: reyonlar kullanıcı verisine taşındı (issue #154).
         *
         * `shopping_list_items.aisleOverride` sütununa **dokunulmuyor** ve bu
         * işin en önemli ayrıntısı. #151'de o sütun enum adı saklıyordu;
         * yerleşik reyonların kimliği enum adının aynısı seçildiği için
         * sütunun anlamı "enum adı"ndan "reyon kimliği"ne genişlerken saklanan
         * her değer olduğu gibi geçerli kaldı. Kimlikler farklı seçilseydi
         * burada satır satır çeviri gerekirdi ve o çeviri, yükseltme anında
         * sessizce yanlış eşleşen her kalem için veri kaybı demek olurdu.
         *
         * Yerleşik reyonlar burada tohumlanmıyor: tohumlama
         * `RoomShoppingAisleRepository` içinde, temiz kurulumla **aynı** kodla
         * yapılıyor. İki ayrı tohumlama yolu (migration + onCreate) zamanla
         * ayrışır ve yalnız yükseltmeden gelen kullanıcıda görünen bir fark
         * üretirdi.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `grocery_aisles` (
                        `id` TEXT NOT NULL,
                        `customName` TEXT,
                        `ordering` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        /**
         * v9: içe aktarılan tarifin kaynak adresi (issue #150, ADR-0023).
         *
         * Sütun **nullable ve varsayılansız**: var olan satırların hiçbiri
         * içe aktarılmadı, yani doldurulacak bir değer yok. `DEFAULT ''`
         * verilseydi "kaynağı boş" ile "kaynağı yok" ayrımı kaybolurdu ve
         * ekran, üretilmiş bir tarifin altında boş bir kaynak satırı çizmeye
         * çalışırdı.
         *
         * ADR-0023 Karar 4 sunucunun adresi saklamamasını şart koşuyor; burası
         * kullanıcının kendi cihazı ve o karar cihaz üstü depolamayı
         * kapsamıyor — ayrım gizlilik politikasının dayandığı ayrımın aynısı.
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `saved_recipes` ADD COLUMN `sourceUrl` TEXT",
                )
            }
        }

        /**
         * v10: sahiplenme (kullanıcı adı, kişisel not) ve pişirme sayacı
         * (issue #202).
         *
         * Dört sütun birlikte ekleniyor çünkü aynı kullanıcı kararının
         * parçaları: ad/not "bu tarif benim" der, sayaç/zaman "kaç kez
         * pişirdim" der.
         *
         * **Backfill yok ve gerekmiyor.** `userTitle` mevcut satırlarda
         * `NULL` kalıyor; `searchableText` yalnız AI başlığını katladığı
         * için değeri değişmiyor. Mevcut satırlara ad uydurmak arama
         * sonuçlarını kullanıcının hiç yazmadığı bir metinle kirletirdi.
         * `cookCount` varsayılanı `0` çünkü eski kayıtların pişirildiğine
         * dair kanıt yok; `lastCookedAtEpochMillis` `NULL` çünkü geçmişe
         * dönük zaman uydurulamaz.
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `saved_recipes` ADD COLUMN `userTitle` TEXT",
                )
                db.execSQL(
                    "ALTER TABLE `saved_recipes` ADD COLUMN `userNote` TEXT",
                )
                db.execSQL(
                    "ALTER TABLE `saved_recipes` ADD COLUMN `cookCount` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE `saved_recipes` ADD COLUMN `lastCookedAtEpochMillis` INTEGER",
                )
            }
        }

        /**
         * Kayıtlı tüm migration'lar, sürüm sırasıyla.
         *
         * Liste tek yerde tutulur çünkü iki ayrı yer onu bilmek zorunda: Room
         * yapılandırması (`DataModule`) ve zincir testi. Ayrı ayrı sayıldığında
         * yeni bir migration'ın yalnız birine eklenmesi mümkün olur — ve o
         * hatanın bedeli yükseltmede çöken bir uygulamadır, hatayı ilk gören
         * de cihazdaki kullanıcı olur.
         */
        val ALL_MIGRATIONS: Array<Migration>
            get() = arrayOf(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
            )
    }
}
