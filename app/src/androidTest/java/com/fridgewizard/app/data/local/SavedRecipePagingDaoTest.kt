package com.fridgewizard.app.data.local

import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewizard.app.core.common.SearchText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Arama ve favori filtresi artık ViewModel'de değil **SQL'de** koşuyor
 * (issue #34). Bu test o SQL'i gerçek Room üzerinde doğrular:
 *
 * - `SearchTextTest`'teki katlama vakalarının (aksan, İ/ı) SQL karşılıkları,
 * - `LIKE` jokerlerinin kaçırılması,
 * - favori filtresi ve sıralama.
 *
 * Bellek içi fake ile değil gerçek SQLite ile koşar; aksi halde `LIKE` ve
 * `ESCAPE` davranışı hiç sınanmamış olurdu.
 */
@RunWith(AndroidJUnit4::class)
class SavedRecipePagingDaoTest {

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

    private suspend fun insert(
        id: String,
        title: String,
        savedAt: Long,
        isFavorite: Boolean = false,
        userTitle: String? = null,
    ) {
        dao.upsert(
            SavedRecipeEntity(
                id = id,
                title = title,
                description = "",
                languageCode = "tr",
                servings = 2,
                prepTimeMinutes = 5,
                cookTimeMinutes = 10,
                difficulty = "easy",
                cuisine = "Türk mutfağı",
                usedIngredientsJson = "[]",
                missingIngredientsJson = "[]",
                stepsJson = "[]",
                dietTagsJson = "[]",
                allergenWarningsJson = "[]",
                safetyNotesJson = "[]",
                savedAtEpochMillis = savedAt,
                isFavorite = isFavorite,
                searchableText = searchableTextOf(title, userTitle),
                userTitle = userTitle,
            ),
        )
    }

    /** Repository'nin uyguladığı dönüşümün aynısı; test de aynı yolu kullanır. */
    private fun pattern(raw: String): String =
        if (raw.isBlank()) "" else SearchText.escapeLike(SearchText.fold(raw.trim()))

    private suspend fun idsFor(query: String = "", favoritesOnly: Boolean = false): List<String> {
        val source = dao.pagingSource(pattern(query), favoritesOnly)
        val result = source.load(
            PagingSource.LoadParams.Refresh(
                key = null,
                loadSize = 50,
                placeholdersEnabled = false,
            ),
        )
        return (result as PagingSource.LoadResult.Page).data.map { it.id }
    }

    @Test
    fun emptyQueryReturnsEverythingNewestFirst() = runTest {
        insert("rcp-old", "Sütlaç", savedAt = 100)
        insert("rcp-new", "Izgara Köfte", savedAt = 300)
        insert("rcp-mid", "İncir Tatlısı", savedAt = 200)

        assertEquals(listOf("rcp-new", "rcp-mid", "rcp-old"), idsFor())
    }

    /** `SearchTextTest`'teki aksan katlamasının SQL karşılığı. */
    @Test
    fun accentInsensitiveSearchMatchesInSql() = runTest {
        insert("rcp-1", "Sütlaç", savedAt = 100)
        insert("rcp-2", "Izgara Köfte", savedAt = 200)

        assertEquals(listOf("rcp-1"), idsFor(query = "sutlac"))
        assertEquals(listOf("rcp-1"), idsFor(query = "Sütlaç"))
        assertEquals(listOf("rcp-1"), idsFor(query = "SUTLAC"))
    }

    /** Türkçe noktalı/noktasız I ayrımının SQL karşılığı. */
    @Test
    fun turkishDottedAndDotlessIAreFoldedInSql() = runTest {
        insert("rcp-incir", "İncir Tatlısı", savedAt = 100)
        insert("rcp-izgara", "Izgara Köfte", savedAt = 200)

        assertEquals(listOf("rcp-incir"), idsFor(query = "incir"))
        assertEquals(listOf("rcp-incir"), idsFor(query = "İncir"))
        assertEquals(listOf("rcp-izgara"), idsFor(query = "ızgara"))
        assertEquals(listOf("rcp-izgara"), idsFor(query = "Izgara"))
    }

    @Test
    fun partialMatchWorksAnywhereInTheTitle() = runTest {
        insert("rcp-1", "Fırında Tavuk", savedAt = 100)

        assertEquals(listOf("rcp-1"), idsFor(query = "tavuk"))
        assertEquals(listOf("rcp-1"), idsFor(query = "rında"))
    }

    /**
     * Kaçış olmasaydı `%` her şeyi, `_` herhangi bir karakteri eşleştirirdi;
     * arama sessizce yanlış sonuç verirdi.
     */
    @Test
    fun likeWildcardsAreTreatedAsLiteralCharacters() = runTest {
        insert("rcp-plain", "Sütlaç", savedAt = 100)
        insert("rcp-percent", "%50 indirimli tarif", savedAt = 200)
        insert("rcp-underscore", "a_b tarifi", savedAt = 300)

        // Joker olsaydı üç kayıt da dönerdi.
        assertEquals(listOf("rcp-percent"), idsFor(query = "%50"))
        assertEquals(listOf("rcp-underscore"), idsFor(query = "a_b"))
        // Düz `_` joker olsaydı her başlıkta eşleşirdi.
        assertEquals(listOf("rcp-underscore"), idsFor(query = "_"))
    }

    @Test
    fun favoritesOnlyFilterAppliesInSql() = runTest {
        insert("rcp-1", "Sütlaç", savedAt = 100)
        insert("rcp-2", "Süt Kokteyli", savedAt = 200, isFavorite = true)

        assertEquals(listOf("rcp-2", "rcp-1"), idsFor())
        assertEquals(listOf("rcp-2"), idsFor(favoritesOnly = true))
    }

    @Test
    fun searchAndFavoritesCombineInSql() = runTest {
        insert("rcp-1", "Sütlaç", savedAt = 100, isFavorite = true)
        insert("rcp-2", "Süt Kokteyli", savedAt = 200)
        insert("rcp-3", "Izgara Köfte", savedAt = 300, isFavorite = true)

        assertEquals(listOf("rcp-1"), idsFor(query = "sut", favoritesOnly = true))
    }

    @Test
    fun noMatchReturnsEmptyPage() = runTest {
        insert("rcp-1", "Sütlaç", savedAt = 100)

        assertEquals(emptyList<String>(), idsFor(query = "pizza"))
    }

    /** Sayaç filtreden bağımsızdır: "hiç kayıt yok" ayrımı buradan yapılır. */
    @Test
    fun countIsIndependentOfTheActiveFilter() = runTest {
        insert("rcp-1", "Sütlaç", savedAt = 100)
        insert("rcp-2", "Izgara Köfte", savedAt = 200)

        assertEquals(emptyList<String>(), idsFor(query = "pizza"))
        assertEquals(2, dao.observeCount().first())
    }

    /** Sayfalama gerçekten pencereleniyor: 100 kayıtta ilk sayfa 30 satır. */
    @Test
    fun loadReturnsOnlyTheRequestedWindow() = runTest {
        repeat(100) { index -> insert("rcp-$index", "Tarif $index", savedAt = index.toLong()) }

        val page = dao.pagingSource("", false).load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 30, placeholdersEnabled = false),
        ) as PagingSource.LoadResult.Page

        assertEquals(30, page.data.size)
        // En yeni kayıt başta olmalı (savedAtEpochMillis DESC).
        assertEquals("rcp-99", page.data.first().id)
    }

    /** Yazım anında katlama yapılır; kaydedilen satır aranabilir olmalı. */
    @Test
    fun searchableTextIsPopulatedOnWrite() = runTest {
        insert("rcp-1", "Sütlaç", savedAt = 100)

        assertEquals("sutlac", dao.getById("rcp-1")?.searchableText)
    }

    /**
     * Kullanıcının verdiği ad da katlanmış aramaya girer (issue #202):
     * liste kartında görünen ad "Sütlü..." ise kullanıcı "sut" yazar.
     * AI başlığı kayıtta kaldığı için o da aranabilir olmalı.
     */
    @Test
    fun userGivenTitleIsSearchableWithTurkishFolding() = runTest {
        insert("rcp-user", "Fırında Tavuk", savedAt = 100, userTitle = "Sütlü Anne Keki")
        insert("rcp-other", "Izgara Köfte", savedAt = 200)

        assertEquals(listOf("rcp-user"), idsFor(query = "sut"))
        assertEquals(listOf("rcp-user"), idsFor(query = "Sütlü"))
        assertEquals(listOf("rcp-user"), idsFor(query = "SUTLU"))
        // AI başlığı aramada dışlanmaz.
        assertEquals(listOf("rcp-user"), idsFor(query = "firinda"))
    }
}
