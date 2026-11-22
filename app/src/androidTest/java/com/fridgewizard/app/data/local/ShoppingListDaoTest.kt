package com.fridgewizard.app.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * [ShoppingListDao.updateItem] SQL sorgusunun yalnız ad, miktar ve birimi
 * güncelleyip işaretli durumu, reyon geçersiz kılmasını ve tarif kaynağını
 * koruduğunu gerçek SQLite üzerinde doğrular (issue #239).
 */
@RunWith(AndroidJUnit4::class)
class ShoppingListDaoTest {

    private lateinit var database: FridgeWizardDatabase
    private lateinit var dao: ShoppingListDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            FridgeWizardDatabase::class.java,
        ).build()
        dao = database.shoppingListDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun updateItemPreservesCheckedStateAndAisleOverride() = runTest {
        val target = ShoppingListItemEntity(
            id = "item-1",
            name = "Domates",
            quantity = 2.0,
            unit = "piece",
            isChecked = true,
            sourceRecipeTitle = "Menemen",
            addedAtEpochMillis = 5_000L,
            aisleOverride = "OTHER",
        )
        val other = ShoppingListItemEntity(
            id = "item-2",
            name = "Ekmek",
            quantity = 1.0,
            unit = "piece",
            isChecked = false,
            sourceRecipeTitle = null,
            addedAtEpochMillis = 6_000L,
            aisleOverride = null,
        )
        dao.insertAll(listOf(target, other))

        dao.updateItem(id = "item-1", name = "Çeri domates", quantity = 500.0, unit = "g")

        val all = dao.getAll().associateBy { it.id }
        val updated = all.getValue("item-1")
        assertEquals("Çeri domates", updated.name)
        assertEquals(500.0, updated.quantity!!, 0.0001)
        assertEquals("g", updated.unit)
        assertTrue(updated.isChecked)
        assertEquals("OTHER", updated.aisleOverride)
        assertEquals("Menemen", updated.sourceRecipeTitle)
        assertEquals(5_000L, updated.addedAtEpochMillis)
        assertEquals(other, all.getValue("item-2"))
    }

    @Test
    fun updateItemClearsOptionalQuantityAndUnitToNull() = runTest {
        dao.insertAll(
            listOf(
                ShoppingListItemEntity(
                    id = "item-1",
                    name = "Ekmek",
                    quantity = 2.0,
                    unit = "piece",
                    isChecked = true,
                    sourceRecipeTitle = null,
                    addedAtEpochMillis = 1_000L,
                    aisleOverride = "BAKERY",
                ),
            ),
        )

        dao.updateItem(id = "item-1", name = "Ekşi mayalı ekmek", quantity = null, unit = null)

        val updated = dao.getAll().single()
        assertEquals("Ekşi mayalı ekmek", updated.name)
        assertNull(updated.quantity)
        assertNull(updated.unit)
        assertTrue(updated.isChecked)
        assertEquals("BAKERY", updated.aisleOverride)
    }
}
