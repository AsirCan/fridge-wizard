package com.fridgewizard.app.presentation.shopping

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.domain.repository.AisleOrderLearningRepository
import com.fridgewizard.app.testing.FakeAisleOrderLearningRepository
import com.fridgewizard.app.testing.FakeShoppingAisleRepository
import com.fridgewizard.app.testing.FakeShoppingListRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.afterProcessDeath
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ShoppingListViewModelTest {

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private class SequentialIdGenerator : IdGenerator {
        private var counter = 0
        override fun newId(): String = "manual-${++counter}"
    }

    private val testDispatcher = StandardTestDispatcher()
    private val repository = FakeShoppingListRepository()
    private val preferences = FakeUserPreferencesRepository()
    private val aisleRepository = FakeShoppingAisleRepository()
    private val learningRepository = FakeAisleOrderLearningRepository()
    private val idGenerator = SequentialIdGenerator()
    private var now: Long = 1_000_000L

    private fun createViewModel(savedState: SavedStateHandle = SavedStateHandle()) = ShoppingListViewModel(
        shoppingListRepository = repository,
        shoppingAisleRepository = aisleRepository,
        aisleOrderLearningRepository = learningRepository,
        clock = { now },
        idGenerator = idGenerator,
        userPreferencesRepository = preferences,
        dispatchers = TestDispatcherProvider(testDispatcher),
        savedState = savedState,
    )

    private fun item(
        id: String,
        name: String,
        checked: Boolean = false,
        aisleOverrideId: String? = null,
    ) = ShoppingListItem(
        id = id,
        name = name,
        quantity = 1.0,
        unit = MeasurementUnit.PIECE,
        isChecked = checked,
        sourceRecipeTitle = null,
        addedAtEpochMillis = 1_000L,
        aisleOverrideId = aisleOverrideId,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state is loading then reflects repository`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates")))
        val viewModel = createViewModel()
        assertTrue(viewModel.state.value.isLoading)

        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(1, state.items.size)
    }

    @Test
    fun `checking an item updates the repository`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.SetChecked("a", true))
        advanceUntilIdle()

        assertTrue(viewModel.state.value.items.single().isChecked)
    }

    @Test
    fun `deleting an item removes it`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "biber")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.Delete("a"))
        advanceUntilIdle()

        assertEquals(listOf("b"), viewModel.state.value.items.map { it.id })
    }

    @Test
    fun `clear checked removes only checked items`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates", checked = true), item("b", "biber")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.ClearChecked)
        advanceUntilIdle()

        assertEquals(listOf("b"), viewModel.state.value.items.map { it.id })
    }

    @Test
    fun `write failure emits operation failed effect and keeps list`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        repository.failOnWrite = true
        viewModel.onAction(ShoppingListAction.Delete("a"))
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.items.size)
        assertEquals(ShoppingListEffect.OperationFailed, viewModel.effects.first())
    }

    // --- Öğrenilen sıra (issue #155) ---

    /** İşaretleme öğrenmenin girdisi; işaretin kaldırılması değil. */
    @Test
    fun `isaretleme tura kaydedilir isaretin kaldirilmasi kaydedilmez`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "süt")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.SetChecked("a", true))
        advanceUntilIdle()
        viewModel.onAction(ShoppingListAction.SetChecked("b", true))
        advanceUntilIdle()
        viewModel.onAction(ShoppingListAction.SetChecked("a", false))
        advanceUntilIdle()

        assertEquals(
            listOf(listOf(GroceryAisle.PRODUCE.name, GroceryAisle.DAIRY_DELI.name)),
            learningRepository.trips.map { it.aisleIdsInOrder },
        )
    }

    /** Eşiği aşan zaman farkı yeni tur açar. */
    @Test
    fun `zaman farki esigi asinca yeni tur acilir`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "süt")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.SetChecked("a", true))
        advanceUntilIdle()
        now += AisleOrderLearningRepository.TRIP_GAP_MILLIS + 1
        viewModel.onAction(ShoppingListAction.SetChecked("b", true))
        advanceUntilIdle()

        assertEquals(2, learningRepository.trips.size)
    }

    /**
     * Öğrenme **kapalıyken** sıra kullanıcının elle düzeninde kalır — veri
     * birikiyor olsa bile. #154'te verilen elle düzen sessizce ezilmemeli.
     */
    @Test
    fun `ogrenme kapaliyken sira elle duzende kalir`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "süt")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Süt her turda önce işaretlenmiş: öğrenme açık olsaydı öne geçerdi.
        repeat(4) {
            learningRepository.recordCheck(GroceryAisle.DAIRY_DELI.name, now)
            learningRepository.recordCheck(GroceryAisle.PRODUCE.name, now)
            now += AisleOrderLearningRepository.TRIP_GAP_MILLIS + 1
        }
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isAisleOrderLearningEnabled)
        assertEquals(
            listOf(GroceryAisle.PRODUCE.name, GroceryAisle.DAIRY_DELI.name),
            viewModel.state.value.groups.map { it.aisle.id },
        )
    }

    @Test
    fun `ogrenme acikken sira isaretleme davranisini izler`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "süt")))
        preferences.setAisleOrderLearningEnabled(true)
        val viewModel = createViewModel()
        advanceUntilIdle()

        repeat(4) {
            learningRepository.recordCheck(GroceryAisle.DAIRY_DELI.name, now)
            learningRepository.recordCheck(GroceryAisle.PRODUCE.name, now)
            now += AisleOrderLearningRepository.TRIP_GAP_MILLIS + 1
        }
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isAisleOrderLearningEnabled)
        assertEquals(
            listOf(GroceryAisle.DAIRY_DELI.name, GroceryAisle.PRODUCE.name),
            viewModel.state.value.groups.map { it.aisle.id },
        )
    }

    /** Veri azken öğrenme açık olsa bile sıra değişmez. */
    @Test
    fun `veri azken ogrenme aciksa bile sira degismez`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "süt")))
        preferences.setAisleOrderLearningEnabled(true)
        val viewModel = createViewModel()
        advanceUntilIdle()

        learningRepository.recordCheck(GroceryAisle.DAIRY_DELI.name, now)
        learningRepository.recordCheck(GroceryAisle.PRODUCE.name, now)
        advanceUntilIdle()

        assertEquals(
            listOf(GroceryAisle.PRODUCE.name, GroceryAisle.DAIRY_DELI.name),
            viewModel.state.value.groups.map { it.aisle.id },
        )
    }

    // --- Reyon gruplaması (issue #151) ---

    /**
     * Gruplama sözlükten çıkar: hiçbir kalem elle sınıflandırılmamışken bile
     * doğru reyonların altına düşer. Boş reyon hiç görünmez.
     */
    @Test
    fun `kalemler reyonlarina gruplanir ve bos reyon cizilmez`() = runTest(testDispatcher) {
        repository.addItemsMerging(
            listOf(item("a", "domates"), item("b", "süt"), item("c", "ekmek")),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        val groups = viewModel.state.value.groups
        assertEquals(
            listOf(GroceryAisle.PRODUCE.name, GroceryAisle.BAKERY.name, GroceryAisle.DAIRY_DELI.name),
            groups.map { it.aisle.id },
        )
        assertEquals(listOf("a"), groups.first { it.aisle.id == GroceryAisle.PRODUCE.name }.items.map { it.id })
    }

    /** Grup sırası mağazada yürünen sıradır; ekleme sırası değil. */
    @Test
    fun `grup sirasi reyon sirasini izler`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "tuz"), item("b", "domates")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(
            listOf(GroceryAisle.PRODUCE.name, GroceryAisle.SPICES_SAUCES.name),
            viewModel.state.value.groups.map { it.aisle.id },
        )
    }

    /** Başlıktaki sayaç grup daraltıldığında da ilerlemeyi gösterir. */
    @Test
    fun `grup sayaci isaretli kalemleri sayar`() = runTest(testDispatcher) {
        repository.addItemsMerging(
            listOf(item("a", "domates", checked = true), item("b", "biber")),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        val produce = viewModel.state.value.groups.single()
        assertEquals(2, produce.totalCount)
        assertEquals(1, produce.checkedCount)
    }

    @Test
    fun `reyon basligina dokunmak grubu daraltir ve geri acar`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.ToggleAisleCollapsed(GroceryAisle.PRODUCE.name))
        assertTrue(viewModel.state.value.groups.single().isCollapsed)

        viewModel.onAction(ShoppingListAction.ToggleAisleCollapsed(GroceryAisle.PRODUCE.name))
        assertFalse(viewModel.state.value.groups.single().isCollapsed)
    }

    /**
     * Daraltılmış reyonlar süreç ölümünden sağ çıkar (issue #16, ADR-0014):
     * markette listesine dönen kullanıcı yedi reyonu tekrar kapatmak zorunda
     * kalmamalı.
     */
    @Test
    fun `daraltilmis reyonlar surec olumunden sag cikar`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates"), item("b", "süt")))
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState)
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.ToggleAisleCollapsed(GroceryAisle.PRODUCE.name))

        val restored = createViewModel(savedState.afterProcessDeath())
        advanceUntilIdle()

        assertEquals(setOf(GroceryAisle.PRODUCE.name), restored.state.value.collapsedAisleIds)
        assertTrue(restored.state.value.groups.single { it.aisle.id == GroceryAisle.PRODUCE.name }.isCollapsed)
    }

    /** Görünüm tercihi DataStore'dan akar; varsayılan gruplu. */
    @Test
    fun `gruplama tercihi depodan okunur ve yazilir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isGroupedByAisle)

        viewModel.onAction(ShoppingListAction.ToggleGrouping)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isGroupedByAisle)
        assertFalse(preferences.isShoppingGroupedByAisle.first())
    }

    /**
     * Tercih yazılamazsa ekran da değişmez: kullanıcı, kalıcı olmayan bir
     * görünüme bakıp bir dahaki açılışta eski hâli bulmaz.
     */
    @Test
    fun `gruplama yazilamazsa gorunum degismez ve etki gonderilir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        preferences.failOnWrite = true
        viewModel.onAction(ShoppingListAction.ToggleGrouping)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isGroupedByAisle)
        assertEquals(ShoppingListEffect.OperationFailed, viewModel.effects.first())
    }

    /** Elle seçilen reyon kaleme yazılır ve gruplama onu izler. */
    @Test
    fun `elle secilen reyon kalemi tasir`() = runTest(testDispatcher) {
        repository.addItemsMerging(listOf(item("a", "domates")))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.SetAisle("a", GroceryAisle.DRY_GOODS.name))
        advanceUntilIdle()

        assertEquals(GroceryAisle.DRY_GOODS.name, viewModel.state.value.items.single().rawAisleId)
        assertEquals(listOf(GroceryAisle.DRY_GOODS.name), viewModel.state.value.groups.map { it.aisle.id })
    }

    // --- Elle ekleme ve düzenleme (issue #239) ---

    @Test
    fun `elle eklenen kalem kaynaksiz ve otomatik reyonla kaydedilir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.OpenAddDialog)
        viewModel.onAction(ShoppingListAction.EditorNameChanged("  ekmek  "))
        viewModel.onAction(ShoppingListAction.EditorQuantityChanged("2"))
        viewModel.onAction(ShoppingListAction.EditorUnitChanged(MeasurementUnit.PIECE))
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        assertNull(viewModel.state.value.editor)
        val saved = repository.items.single()
        assertEquals("ekmek", saved.name)
        assertEquals(2.0, saved.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.PIECE, saved.unit)
        assertNull(saved.sourceRecipeTitle)
        assertNull(saved.aisleOverrideId)
        assertEquals(GroceryAisle.BAKERY.name, saved.rawAisleId)
        assertFalse(saved.isChecked)
    }

    @Test
    fun `miktar ve birim bos birakilarak da kalem eklenebilir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.OpenAddDialog)
        viewModel.onAction(ShoppingListAction.EditorNameChanged("ekmek"))
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        val saved = repository.items.single()
        assertEquals("ekmek", saved.name)
        assertNull(saved.quantity)
        assertNull(saved.unit)
        assertNull(saved.sourceRecipeTitle)
    }

    @Test
    fun `bos ad reddedilir ve depoya yazilmaz`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.OpenAddDialog)
        viewModel.onAction(ShoppingListAction.EditorNameChanged("   "))
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        val editor = viewModel.state.value.editor
        assertNotNull(editor)
        assertEquals(ShoppingNameError.REQUIRED, editor!!.nameError)
        assertFalse(editor.canSave)
        assertTrue(repository.items.isEmpty())
    }

    @Test
    fun `miktar virgul ve nokta ondalik ayracini ayristirir gecersizde hata verir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.OpenAddDialog)
        viewModel.onAction(ShoppingListAction.EditorNameChanged("süt"))
        viewModel.onAction(ShoppingListAction.EditorQuantityChanged("abc"))
        assertEquals(ShoppingQuantityError.INVALID, viewModel.state.value.editor?.quantityError)
        assertFalse(viewModel.state.value.editor!!.canSave)

        viewModel.onAction(ShoppingListAction.EditorQuantityChanged("1,5"))
        viewModel.onAction(ShoppingListAction.EditorUnitChanged(MeasurementUnit.LITER))
        assertNull(viewModel.state.value.editor?.quantityError)
        assertTrue(viewModel.state.value.editor!!.canSave)
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        assertEquals(1.5, repository.items.single().quantity!!, 0.0001)

        viewModel.onAction(ShoppingListAction.OpenAddDialog)
        viewModel.onAction(ShoppingListAction.EditorNameChanged("peynir"))
        viewModel.onAction(ShoppingListAction.EditorQuantityChanged("1.5"))
        viewModel.onAction(ShoppingListAction.EditorUnitChanged(MeasurementUnit.KILOGRAM))
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        val cheese = repository.items.single { it.name == "peynir" }
        assertEquals(1.5, cheese.quantity!!, 0.0001)
    }

    @Test
    fun `kalem duzenleme ad miktar ve birimi gunceller isaret ve reyonu korur`() = runTest(testDispatcher) {
        repository.addItemsMerging(
            listOf(
                ShoppingListItem(
                    id = "shp-1",
                    name = "domates",
                    quantity = 2.0,
                    unit = MeasurementUnit.PIECE,
                    isChecked = true,
                    sourceRecipeTitle = "Menemen",
                    addedAtEpochMillis = 5_000L,
                    aisleOverrideId = GroceryAisle.OTHER.name,
                ),
            ),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.OpenEditDialog("shp-1"))
        val editor = viewModel.state.value.editor
        assertNotNull(editor)
        assertTrue(editor!!.isEditing)
        assertEquals("domates", editor.nameDraft)
        assertEquals("2", editor.quantityDraft)
        assertEquals(MeasurementUnit.PIECE, editor.unit)

        viewModel.onAction(ShoppingListAction.EditorNameChanged("çeri domates"))
        viewModel.onAction(ShoppingListAction.EditorQuantityChanged("500"))
        viewModel.onAction(ShoppingListAction.EditorUnitChanged(MeasurementUnit.GRAM))
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        assertNull(viewModel.state.value.editor)
        val updated = repository.items.single()
        assertEquals("shp-1", updated.id)
        assertEquals("çeri domates", updated.name)
        assertEquals(500.0, updated.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.GRAM, updated.unit)
        assertTrue(updated.isChecked)
        assertEquals(GroceryAisle.OTHER.name, updated.aisleOverrideId)
        assertEquals("Menemen", updated.sourceRecipeTitle)
    }

    @Test
    fun `elle eklenen kalem ayni ad ve birimdeki tarif kalemiyle birlesir`() = runTest(testDispatcher) {
        repository.addItemsMerging(
            listOf(
                ShoppingListItem(
                    id = "rcp-item",
                    name = "Un",
                    quantity = 1.0,
                    unit = MeasurementUnit.KILOGRAM,
                    sourceRecipeTitle = "Kek",
                    addedAtEpochMillis = 1_000L,
                ),
            ),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.OpenAddDialog)
        viewModel.onAction(ShoppingListAction.EditorNameChanged("un"))
        viewModel.onAction(ShoppingListAction.EditorQuantityChanged("250"))
        viewModel.onAction(ShoppingListAction.EditorUnitChanged(MeasurementUnit.GRAM))
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        val merged = repository.items.single()
        assertEquals("rcp-item", merged.id)
        assertEquals(1.25, merged.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.KILOGRAM, merged.unit)
        assertEquals("Kek", merged.sourceRecipeTitle)
    }

    @Test
    fun `miktarsiz elle eklenen kalem ayni gruptaki bilinen miktari silmez`() = runTest(testDispatcher) {
        repository.addItemsMerging(
            listOf(
                ShoppingListItem(
                    id = "rcp-egg",
                    name = "Yumurta",
                    quantity = 6.0,
                    unit = MeasurementUnit.PIECE,
                    sourceRecipeTitle = "Omlet",
                    addedAtEpochMillis = 1_000L,
                ),
            ),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.OpenAddDialog)
        viewModel.onAction(ShoppingListAction.EditorNameChanged("yumurta"))
        viewModel.onAction(ShoppingListAction.EditorUnitChanged(MeasurementUnit.PIECE))
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        val merged = repository.items.single()
        assertEquals(6.0, merged.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.PIECE, merged.unit)
        assertEquals("Omlet", merged.sourceRecipeTitle)
    }

    @Test
    fun `acik ekleme veya duzenleme diyalogu surec olumunden sag cikar`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState)
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.OpenAddDialog)
        viewModel.onAction(ShoppingListAction.EditorNameChanged("ekmek"))
        viewModel.onAction(ShoppingListAction.EditorQuantityChanged("1,5"))
        viewModel.onAction(ShoppingListAction.EditorUnitChanged(MeasurementUnit.KILOGRAM))

        val restored = createViewModel(savedState.afterProcessDeath())
        advanceUntilIdle()

        val editor = restored.state.value.editor
        assertNotNull(editor)
        assertNull(editor!!.editingItemId)
        assertEquals("ekmek", editor.nameDraft)
        assertEquals("1,5", editor.quantityDraft)
        assertEquals(MeasurementUnit.KILOGRAM, editor.unit)
    }

    @Test
    fun `duzenleyici kayit hatasinda diyalog acik kalir ve etki gonderilir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        repository.failOnWrite = true
        viewModel.onAction(ShoppingListAction.OpenAddDialog)
        viewModel.onAction(ShoppingListAction.EditorNameChanged("ekmek"))
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        assertNotNull(viewModel.state.value.editor)
        assertFalse(viewModel.state.value.editor!!.isSaving)
        assertEquals("ekmek", viewModel.state.value.editor!!.nameDraft)
        assertEquals(ShoppingListEffect.OperationFailed, viewModel.effects.first())
    }

    @Test
    fun `surec olumunden sonra gecersiz miktar taslagi yeniden dogrulanir ve kaydet yazmaz`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle(
            mapOf(
                KEY_EDITOR_OPEN to true,
                KEY_EDITOR_NAME to "Süt",
                KEY_EDITOR_QUANTITY to "abc",
            ),
        )
        val viewModel = createViewModel(savedState)
        advanceUntilIdle()

        val editor = viewModel.state.value.editor
        assertNotNull(editor)
        assertFalse(editor!!.canSave)
        assertEquals(ShoppingQuantityError.INVALID, editor.quantityError)
        assertNull(editor.nameError)

        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        assertEquals(0, repository.addCallCount)
        assertEquals(0, repository.updateCallCount)
        assertTrue(repository.items.isEmpty())
    }

    @Test
    fun `surec olumunden sonra gecersiz ad taslagi yeniden dogrulanir ve kaydet yazmaz`() = runTest(testDispatcher) {
        val savedState = SavedStateHandle(
            mapOf(
                KEY_EDITOR_OPEN to true,
                KEY_EDITOR_NAME to "a".repeat(81),
                KEY_EDITOR_QUANTITY to "2",
            ),
        )
        val viewModel = createViewModel(savedState)
        advanceUntilIdle()

        val editor = viewModel.state.value.editor
        assertNotNull(editor)
        assertFalse(editor!!.canSave)
        assertEquals(ShoppingNameError.TOO_LONG, editor.nameError)
        assertNull(editor.quantityError)

        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        assertEquals(0, repository.addCallCount)
        assertEquals(0, repository.updateCallCount)
        assertTrue(repository.items.isEmpty())
    }

    @Test
    fun `duzenlemede yeniden adlandirilan kalem ayni ad ve birimdeki isaretsiz kalemle birlesir`() =
        runTest(testDispatcher) {
            repository.addItemsMerging(
                listOf(
                    ShoppingListItem(
                        id = "a",
                        name = "Domates",
                        quantity = 2.0,
                        unit = MeasurementUnit.PIECE,
                        addedAtEpochMillis = 1_000L,
                    ),
                    ShoppingListItem(
                        id = "b",
                        name = "Biber",
                        quantity = 1.0,
                        unit = MeasurementUnit.PIECE,
                        addedAtEpochMillis = 2_000L,
                    ),
                ),
            )
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onAction(ShoppingListAction.OpenEditDialog("b"))
            viewModel.onAction(ShoppingListAction.EditorNameChanged("Domates"))
            viewModel.onAction(ShoppingListAction.SaveEditor)
            advanceUntilIdle()

            assertNull(viewModel.state.value.editor)
            val merged = repository.items.single()
            assertEquals("Domates", merged.name)
            assertEquals(3.0, merged.quantity!!, 0.0001)
            assertEquals(MeasurementUnit.PIECE, merged.unit)
        }

    @Test
    fun `uc miktar sinirlari reddedilir ve en kucuk gecerli miktar geri bicimlenir`() {
        assertNull(parseShoppingQuantity("0,0004"))
        assertNull(parseShoppingQuantity("100001"))
        assertNull(parseShoppingQuantity("99999999999999999999"))

        val smallest = parseShoppingQuantity("0,001")
        assertNotNull(smallest)
        assertEquals(0.001, smallest!!, 0.000001)
        assertEquals("0,001", formatQuantityForDraft(smallest, Locale.forLanguageTag("tr-TR")))
        assertEquals("0.001", formatQuantityForDraft(smallest, Locale.US))

        val largest = parseShoppingQuantity("100000")
        assertNotNull(largest)
        assertEquals(100_000.0, largest!!, 0.000001)
        assertEquals("100000", formatQuantityForDraft(largest, Locale.forLanguageTag("tr-TR")))
    }

    @Test
    fun `uc miktarlar duzenleyicide aralik hatasi verir ve 0,001 yeniden kaydedilebilir`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(ShoppingListAction.OpenAddDialog)
        viewModel.onAction(ShoppingListAction.EditorNameChanged("Safran"))
        viewModel.onAction(ShoppingListAction.EditorQuantityChanged("0,0004"))
        assertEquals(ShoppingQuantityError.OUT_OF_RANGE, viewModel.state.value.editor?.quantityError)
        assertFalse(viewModel.state.value.editor!!.canSave)
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()
        assertEquals(0, repository.addCallCount)

        viewModel.onAction(ShoppingListAction.EditorQuantityChanged("100001"))
        assertEquals(ShoppingQuantityError.OUT_OF_RANGE, viewModel.state.value.editor?.quantityError)
        assertFalse(viewModel.state.value.editor!!.canSave)
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()
        assertEquals(0, repository.addCallCount)

        viewModel.onAction(ShoppingListAction.EditorQuantityChanged("0,001"))
        viewModel.onAction(ShoppingListAction.EditorUnitChanged(MeasurementUnit.KILOGRAM))
        assertNull(viewModel.state.value.editor?.quantityError)
        assertTrue(viewModel.state.value.editor!!.canSave)
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        val saved = repository.items.single()
        assertEquals(0.001, saved.quantity!!, 0.000001)

        // Yalnız ad değiştirilip yeniden kaydedildiğinde 0,001 taslağı reddedilmez.
        viewModel.onAction(ShoppingListAction.OpenEditDialog(saved.id))
        assertNull(viewModel.state.value.editor?.quantityError)
        viewModel.onAction(ShoppingListAction.EditorNameChanged("İran safranı"))
        viewModel.onAction(ShoppingListAction.SaveEditor)
        advanceUntilIdle()

        assertNull(viewModel.state.value.editor)
        val updated = repository.items.single()
        assertEquals("İran safranı", updated.name)
        assertEquals(0.001, updated.quantity!!, 0.000001)
    }
}
