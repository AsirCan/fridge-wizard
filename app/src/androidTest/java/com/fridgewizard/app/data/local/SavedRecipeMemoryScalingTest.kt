package com.fridgewizard.app.data.local

import android.util.Log
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewizard.app.core.common.SearchText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Issue #34 kabul ölçütü: "1000 tohum kayıtla bellek kullanımı liste
 * boyutundan bağımsız".
 *
 * Ölçüm eski ve yeni okuma yolunu aynı veriyle karşılaştırır:
 * `observeAll()` tüm tabloyu tek listeye alır (önceki davranış),
 * `pagingSource(...)` yalnız bir pencere döndürür (yeni davranış).
 *
 * Yığın (heap) deltası cihaz ve GC zamanlamasına bağlı olduğundan **iddia
 * edilmez**, yalnız logcat'e yazılır ve TEST_LOG'a işlenir. Asıl iddia
 * deterministik olandır: pencere, tablo büyüdükçe büyümez. Tam
 * macrobenchmark/PSS ölçümü issue #13'ün kapsamındadır.
 */
@RunWith(AndroidJUnit4::class)
class SavedRecipeMemoryScalingTest {

    private lateinit var database: FridgeWizardDatabase
    private lateinit var dao: SavedRecipeDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            FridgeWizardDatabase::class.java,
        ).build()
        dao = database.savedRecipeDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun seed(count: Int) {
        // Gerçekçi gövde: adımlar ve malzemeler JSON kolonlarında taşınır,
        // tam liste yüklendiğinde bellekte duran da budur.
        val steps = (1..8).joinToString(",") { """{"order":$it,"text":"Adım $it açıklaması."}""" }
        val ingredients = (1..10).joinToString(",") {
            """{"id":"ing-$it","name":"malzeme $it","quantity":1.5,"unit":"g"}"""
        }
        repeat(count) { index ->
            val title = "Tarif $index Sütlaç"
            dao.upsert(
                SavedRecipeEntity(
                    id = "rcp-$index",
                    title = title,
                    description = "Bu tarifin açıklaması yeterince uzun olsun diye yazılmıştır.",
                    languageCode = "tr",
                    servings = 4,
                    prepTimeMinutes = 15,
                    cookTimeMinutes = 30,
                    difficulty = "easy",
                    cuisine = "Türk mutfağı",
                    usedIngredientsJson = "[$ingredients]",
                    missingIngredientsJson = "[]",
                    stepsJson = "[$steps]",
                    dietTagsJson = """["vegetarian"]""",
                    allergenWarningsJson = """["süt"]""",
                    safetyNotesJson = """["Pişirme sıcaklığına dikkat edin."]""",
                    savedAtEpochMillis = index.toLong(),
                    isFavorite = index % 10 == 0,
                    searchableText = SearchText.fold(title),
                ),
            )
        }
    }

    private fun usedHeapBytes(): Long {
        Runtime.getRuntime().gc()
        Thread.sleep(120)
        val runtime = Runtime.getRuntime()
        return runtime.totalMemory() - runtime.freeMemory()
    }

    @Test
    fun pagedWindowStaysConstantWhileFullLoadGrowsWithTheTable() = runTest {
        seed(SEED_COUNT)
        assertEquals(SEED_COUNT, dao.observeCount().first())

        // ── Önceki davranış: tüm tablo tek listede ──
        val beforeFullLoad = usedHeapBytes()
        val allRows = dao.observeAll().first()
        val afterFullLoad = usedHeapBytes()
        val fullLoadBytes = afterFullLoad - beforeFullLoad

        assertEquals("eski yol tüm tabloyu yüklüyordu", SEED_COUNT, allRows.size)

        // ── Yeni davranış: yalnız bir pencere ──
        val beforePage = usedHeapBytes()
        val page = dao.pagingSource("", false).load(
            PagingSource.LoadParams.Refresh(
                key = null,
                loadSize = PAGE_SIZE,
                placeholdersEnabled = false,
            ),
        ) as PagingSource.LoadResult.Page
        val afterPage = usedHeapBytes()
        val pageBytes = afterPage - beforePage

        assertEquals("pencere sayfa boyutunda kalmalı", PAGE_SIZE, page.data.size)

        // Deterministik iddia: pencere tablo büyüklüğünden bağımsızdır.
        assertTrue(
            "pencere tablonun %5'inden küçük olmalı (${page.data.size}/$SEED_COUNT)",
            page.data.size <= SEED_COUNT / 20,
        )

        Log.i(
            TAG,
            "issue #34 bellek ölçümü — $SEED_COUNT kayıt | " +
                "tam yükleme: ${allRows.size} satır, ${fullLoadBytes / 1024} KB | " +
                "pencere: ${page.data.size} satır, ${pageBytes / 1024} KB",
        )
    }

    /** Filtreli sorgu da pencerelenir: 1000 kayıtta arama tüm tabloyu çekmez. */
    @Test
    fun filteredQueryIsAlsoWindowed() = runTest {
        seed(SEED_COUNT)

        val page = dao.pagingSource(SearchText.fold("sutlac"), false).load(
            PagingSource.LoadParams.Refresh(
                key = null,
                loadSize = PAGE_SIZE,
                placeholdersEnabled = false,
            ),
        ) as PagingSource.LoadResult.Page

        // Tüm kayıtlar "Sütlaç" içeriyor ama yalnız bir sayfa döner.
        assertEquals(PAGE_SIZE, page.data.size)
    }

    private companion object {
        const val TAG = "SavedRecipeMemoryScaling"
        const val SEED_COUNT = 1000
        const val PAGE_SIZE = 30
    }
}
