package com.fridgewizard.app.presentation.importrecipe

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.model.ImportedRecipe
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.domain.repository.RecipeImportRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.afterProcessDeath
import com.fridgewizard.shared.measurement.MeasurementUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Bağlantıdan içe aktarma önizlemesi (issue #150, #195, ADR-0023).
 *
 * Testlerin ortak konusu ADR-0023'ün kararı: sunucu malzemeleri **ham dize**
 * döndürüyor ve kanonik birime çevirme burada, **kullanıcının
 * düzeltebileceği** yerde yapılıyor. Bu yüzden buradaki kapılar
 * "ayrıştırıcı doğru mu" değil — o `ImportedIngredientParserTest`'in işi —
 * "kullanıcının düzeltmesi kaydedilene kadar hayatta kalıyor mu" sorusunu
 * sorar.
 *
 * Robolectric ile koşar (`CookingModeViewModelTest` ile aynı kalıp): rota
 * argümanları (`ImportPreviewRoute`) `SavedStateHandle.toRoute` üzerinden
 * gerçek `Bundle` ile çözülür.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ImportPreviewViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    /** Çağrılan adresi kaydeder; sonuç testten teste değiştiği için `var`. */
    private class FakeImportRepository : RecipeImportRepository {
        var result: AppResult<ImportedRecipe> = AppResult.failure(AppError.NoRecipeAtLink)
        var requestedUrl: String? = null

        override suspend fun import(url: String): AppResult<ImportedRecipe> {
            requestedUrl = url
            return result
        }
    }

    private lateinit var importRepository: FakeImportRepository
    private lateinit var savedRepository: FakeSavedRecipeRepository
    private lateinit var userPreferences: FakeUserPreferencesRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        importRepository = FakeImportRepository()
        savedRepository = FakeSavedRecipeRepository()
        userPreferences = FakeUserPreferencesRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class TestDispatcherProvider(dispatcher: TestDispatcher) : DispatcherProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
    }

    private fun viewModel(
        language: RecipeLanguage = RecipeLanguage.TURKISH,
        savedState: SavedStateHandle = SavedStateHandle(),
    ) = ImportPreviewViewModel(
        importRepository = importRepository,
        savedRecipeRepository = savedRepository,
        userPreferences = userPreferences,
        languageProvider = { language },
        dispatchers = TestDispatcherProvider(testDispatcher),
        savedState = savedState,
    )

    private fun routeHandle(
        sharedUrl: String? = null,
        sharedWithoutUrl: Boolean = false,
    ): SavedStateHandle {
        val args = buildMap<String, Any?> {
            if (sharedUrl != null) put("sharedUrl", sharedUrl)
            if (sharedWithoutUrl) put("sharedWithoutUrl", true)
        }
        return SavedStateHandle(args)
    }

    private fun importedRecipe(
        ingredients: List<String> = listOf("2 su bardağı un", "bir tutam tuz"),
        steps: List<String> = listOf("Unu eleyin.", "Tuzu ekleyin."),
        servings: Int? = 4,
        prepTimeMinutes: Int? = 10,
        cookTimeMinutes: Int? = 25,
        totalTimeMinutes: Int? = null,
    ) = ImportedRecipe(
        title = "Fırında Kabak Mücveri",
        sourceUrl = "https://ornek.com/mucver",
        description = "Kızartmadan pişen mücver.",
        servings = servings,
        prepTimeMinutes = prepTimeMinutes,
        cookTimeMinutes = cookTimeMinutes,
        totalTimeMinutes = totalTimeMinutes,
        ingredients = ingredients,
        steps = steps,
    )

    // ── Getirme ─────────────────────────────────────────────────────────────

    @Test
    fun `bos adresle getirme denenmez`() = runTest(testDispatcher) {
        val viewModel = viewModel()

        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()

        assertNull("boş adres sunucuya gitmemeli", importRepository.requestedUrl)
        assertFalse(viewModel.state.value.isImporting)
    }

    @Test
    fun `basarili getirme malzemeleri ayristirilmis satirlara cevirir`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()

        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("https://ornek.com/mucver", importRepository.requestedUrl)
        assertFalse(state.isImporting)
        assertEquals(2, state.ingredientLines.size)

        val flour = state.ingredientLines[0]
        assertEquals("2 su bardağı un", flour.raw)
        assertEquals(2.0, flour.parsed.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.CUP, flour.parsed.unit)
        assertFalse("anlaşılan satır gözden geçirme istemez", flour.parsed.needsReview)

        // "tutam" kanonik bir birim değil; ayrıştırıcı uydurmuyor ve satır
        // kullanıcının düzeltmesine bırakılıyor (ADR-0023).
        assertTrue("anlaşılmayan satır işaretlenmeli", state.ingredientLines[1].parsed.needsReview)
        assertEquals("gözden geçirilecek satır sayısı", 1, state.reviewCount)
    }

    /**
     * Başarısız ikinci getirme, ilk önizlemeyi **silmemeli**.
     *
     * Silseydi kullanıcının o ana kadar yazdığı bütün düzeltmeler, yalnızca
     * ikinci bir adresi denediği için kaybolurdu — ve geri alma yolu yok.
     */
    @Test
    fun `basarisiz getirme onceki onizlemeyi korur`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()
        viewModel.onAction(ImportPreviewAction.LineEdited(1, "1 çay kaşığı tuz"))

        importRepository.result = AppResult.failure(AppError.NoRecipeAtLink)
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/blog"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(AppError.NoRecipeAtLink, state.error)
        assertEquals("önizleme durmalı", "Fırında Kabak Mücveri", state.recipe?.title)
        assertEquals("düzeltme durmalı", "1 çay kaşığı tuz", state.ingredientLines[1].raw)
    }

    @Test
    fun `adres degisince hata temizlenir`() = runTest(testDispatcher) {
        importRepository.result = AppResult.failure(AppError.NoRecipeAtLink)
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/blog"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()
        assertEquals(AppError.NoRecipeAtLink, viewModel.state.value.error)

        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))

        assertNull("yeni adres yazılırken eski hata durmamalı", viewModel.state.value.error)
    }

    // ── Düzeltme ────────────────────────────────────────────────────────────

    @Test
    fun `satir duzenlenince yeniden ayristirilir`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()

        viewModel.onAction(ImportPreviewAction.LineEdited(1, "1 çay kaşığı tuz"))

        val corrected = viewModel.state.value.ingredientLines[1]
        assertEquals("1 çay kaşığı tuz", corrected.raw)
        assertEquals(1.0, corrected.parsed.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.TEASPOON, corrected.parsed.unit)
        assertEquals("tuz", corrected.parsed.name)
        assertEquals("düzeltilen satır listeden çıkmalı", 0, viewModel.state.value.reviewCount)
    }

    /** Çıkarılan satır **silinmiyor**: yanlışlıkla çıkarmak geri alınabilmeli. */
    @Test
    fun `cikarilan satir listede kalir ve geri alinabilir`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()

        viewModel.onAction(ImportPreviewAction.LineToggled(0))
        assertEquals(2, viewModel.state.value.ingredientLines.size)
        assertFalse(viewModel.state.value.ingredientLines[0].isIncluded)

        viewModel.onAction(ImportPreviewAction.LineToggled(0))
        assertTrue(viewModel.state.value.ingredientLines[0].isIncluded)
    }

    /**
     * Metni temizlenmiş satır **kaydedilmiyor**.
     *
     * Kullanıcı bir satırı temizleyip onay kutusunu işaretli bırakabilir;
     * ayrıştırıcı boş girdiye boş ad döndürüyor
     * (`ImportedIngredientParser.parse("")`). Süzülmeseydi kaydedilen tarifte
     * **adsız bir malzeme** olurdu — listede boş bir satır.
     *
     * Sunucudan böyle bir satır gelemez (uç nokta malzemesiz sayfayı
     * reddediyor, istemci boş dizeleri ayıklıyor); tek kaynağı kullanıcının
     * kendi düzenlemesi.
     */
    @Test
    fun `temizlenen satir kaydedilmez ama listede kalir`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()

        viewModel.onAction(ImportPreviewAction.LineEdited(1, "   "))

        assertEquals(
            "temizlenen satır listeden silinmemeli; kullanıcı yeniden yazabilir",
            2,
            viewModel.state.value.ingredientLines.size,
        )

        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()

        val recipe = savedRepository.saved.single().recipe
        assertEquals("yalnız dolu satır kaydedilmeli", 1, recipe.usedIngredients.size)
        assertEquals("un", recipe.usedIngredients.single().name)
        assertTrue(
            "adsız malzeme kaydedilmemeli",
            recipe.usedIngredients.none { it.name.isBlank() },
        )
    }

    /** Bütün satırlar temizlenirse kaydedilecek bir şey kalmaz. */
    @Test
    fun `tum satirlar temizlenince kaydetme kapanir`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.canSave)

        viewModel.onAction(ImportPreviewAction.LineEdited(0, ""))
        viewModel.onAction(ImportPreviewAction.LineEdited(1, ""))

        assertFalse(
            "adsız malzemelerden ibaret tarif kaydedilmemeli",
            viewModel.state.value.canSave,
        )
    }

    @Test
    fun `tum satirlar cikarilinca kaydetme kapanir`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.canSave)

        viewModel.onAction(ImportPreviewAction.LineToggled(0))
        viewModel.onAction(ImportPreviewAction.LineToggled(1))

        assertFalse("malzemesiz tarif kaydedilmemeli", viewModel.state.value.canSave)
    }

    // ── Kaydetme ────────────────────────────────────────────────────────────

    @Test
    fun `kaydetme yalniz secili satirlari ve kaynak adresi yazar`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()

        viewModel.onAction(ImportPreviewAction.LineEdited(1, "1 çay kaşığı tuz"))
        viewModel.onAction(ImportPreviewAction.LineToggled(0))
        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()

        val saved = savedRepository.saved.single()
        assertEquals("Fırında Kabak Mücveri", saved.recipe.title)
        assertEquals(
            "kaynak adresi kayda yazılmalı (issue #150)",
            "https://ornek.com/mucver",
            saved.sourceUrl,
        )
        assertEquals("yalnız seçili satır kaydedilmeli", 1, saved.recipe.usedIngredients.size)
        assertEquals("tuz", saved.recipe.usedIngredients.single().name)
        assertEquals(1.0, saved.recipe.usedIngredients.single().quantity!!, 0.0001)
        assertEquals(MeasurementUnit.TEASPOON, saved.recipe.usedIngredients.single().unit)
        assertEquals(2, saved.recipe.steps.size)
        assertEquals(1, saved.recipe.steps.first().order)
    }

    @Test
    fun `kaydetme tamamlaninca ekran kapanir`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()

        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()

        assertEquals(ImportPreviewEffect.Saved, viewModel.effects.first())
        assertFalse(viewModel.state.value.isSaving)
    }

    /**
     * Yabancı bir sayfadan gelen tarife alerjen uyarısı, diyet etiketi veya
     * güvenlik notu **yazılmaz**. Yazılsaydı, yapmadığımız bir denetimi yapmış
     * gibi görünürdük — alerjen söz konusu olduğunda bu, mağaza metnindeki
     * feragat cümlesini yalancı çıkarır (issue #10 ile aynı gerekçe).
     */
    @Test
    fun `ice aktarilan tarifte uyari alanlari uydurulmaz`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()
        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()

        val recipe = savedRepository.saved.single().recipe
        assertTrue("alerjen uyarısı uydurulmamalı", recipe.allergenWarnings.isEmpty())
        assertTrue("diyet etiketi uydurulmamalı", recipe.dietTags.isEmpty())
        assertTrue("güvenlik notu uydurulmamalı", recipe.safetyNotes.isEmpty())
        assertEquals("zorluk uydurulmamalı", "", recipe.difficulty)
        assertEquals("mutfak uydurulmamalı", "", recipe.cuisine)
        assertTrue(
            "eksik malzeme hesabı içe aktarma anında yapılmadı",
            recipe.missingIngredients.isEmpty(),
        )
    }

    /**
     * Porsiyon yazmayan sayfada taban değer kullanılır: `servings` bir `Int` ve
     * porsiyon ölçekleyici sıfıra bölemez.
     */
    @Test
    fun `porsiyon yoksa taban deger kullanilir`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe(servings = null))
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()
        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()

        val recipe = savedRepository.saved.single().recipe
        assertEquals(4, recipe.servings)
    }

    /**
     * Sayfa yalnız **toplam** süre veriyorsa (schema.org'da yaygın), kalan
     * kısım pişirmeye yazılır. Hazırlık/pişirme ayrımını uydurmak, pişirme
     * modundaki sayaçları yanlış kurardı.
     */
    @Test
    fun `yalniz toplam sure varsa kalan sure pisirmeye yazilir`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(
            importedRecipe(prepTimeMinutes = 15, cookTimeMinutes = null, totalTimeMinutes = 50),
        )
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()
        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()

        val recipe = savedRepository.saved.single().recipe
        assertEquals(15, recipe.prepTimeMinutes)
        assertEquals(35, recipe.cookTimeMinutes)
    }

    /** Toplam süre hazırlıktan **kısaysa** negatif süre üretilmemeli. */
    @Test
    fun `tutarsiz sureler negatif pisirme suresi uretmez`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(
            importedRecipe(prepTimeMinutes = 40, cookTimeMinutes = null, totalTimeMinutes = 20),
        )
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()
        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()

        val recipe = savedRepository.saved.single().recipe
        assertEquals(0, recipe.cookTimeMinutes)
    }

    /**
     * Kalıcılık hatası **çökme üretmemeli**.
     *
     * İlk hâl `viewModelScope.launch`'tı ve Room yazması düştüğünde istisna
     * yakalanmadan kaçıyordu — `viewModelScope`'ta yakalanmayan istisna
     * uygulamayı çökertir. Kullanıcının o ana kadar düzelttiği bütün satırlar
     * da onunla giderdi: hem çökme hem veri kaybı.
     *
     * Bu testin ölçtüğü üç şey: çökme yok, düzeltmeler duruyor, düğme yeniden
     * kullanılabilir.
     */
    @Test
    fun `kalicilik hatasi cokme uretmez ve duzeltmeler durur`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()
        viewModel.onAction(ImportPreviewAction.LineEdited(1, "1 çay kaşığı tuz"))

        savedRepository.failOnWrite = true
        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue("hiçbir şey kaydedilmemeli", savedRepository.saved.isEmpty())
        assertFalse("isSaving sıfırlanmalı, yoksa düğme kilitli kalır", state.isSaving)
        assertTrue("kaydetme yeniden denenebilmeli", state.canSave)
        assertEquals("düzeltme durmalı", "1 çay kaşığı tuz", state.ingredientLines[1].raw)
        assertEquals("önizleme durmalı", "Fırında Kabak Mücveri", state.recipe?.title)
    }

    /** Hata kullanıcıya bildirilmeli; sessizce yutulan yazma en kötüsü olurdu. */
    @Test
    fun `kalicilik hatasi SaveFailed etkisi gonderir`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()

        savedRepository.failOnWrite = true
        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()

        assertEquals(ImportPreviewEffect.SaveFailed, viewModel.effects.first())
    }

    /**
     * Hatadan sonra ikinci deneme başarılı olmalı: kullanıcı düğmeye yeniden
     * basabildiğini görüyorsa, basınca gerçekten kaydedilmeli.
     */
    @Test
    fun `hatadan sonra yeniden deneme kaydeder`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()

        savedRepository.failOnWrite = true
        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()

        savedRepository.failOnWrite = false
        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()

        assertEquals(1, savedRepository.saved.size)
        assertEquals("Fırında Kabak Mücveri", savedRepository.saved.single().recipe.title)
    }

    // ── Süreç ölümü (issue #16, ADR-0014) ───────────────────────────────────

    /**
     * Adres süreç ölümünden sağ çıkar; önizleme **bilinçli olarak** çıkmaz.
     *
     * Yabancı bir sayfanın başlık/adım uzunluğuna dair üst sınırımız yok;
     * Bundle'a serileştirmek ADR-0014 Karar 3'ün ~1 MB'lık Binder bütçesini
     * sınırı bilinmeyen bir veriye açardı. Kaybın telafisi tek dokunuş ve
     * **belirleyici**: sayfa değişmediyse aynı tarif gelir.
     */
    @Test
    fun `surec olumunde adres korunur onizleme korunmaz`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val handle = SavedStateHandle()
        val viewModel = viewModel(savedState = handle)
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()
        viewModel.onAction(ImportPreviewAction.LineEdited(1, "1 çay kaşığı tuz"))

        // `afterProcessDeath` her değerin Bundle'a sığdığını da doğrular.
        val restored = viewModel(savedState = handle.afterProcessDeath())

        val state = restored.state.value
        assertEquals("adres korunmalı", "https://ornek.com/mucver", state.url)
        assertNull("önizleme taşınmamalı", state.recipe)
        assertTrue("düzeltmeler taşınmamalı", state.ingredientLines.isEmpty())
        assertFalse("uçan iş süreçle öldü", state.isImporting)
        assertNull("geçmiş bir denemenin hatası taşınmamalı", state.error)
        assertTrue("adres duruyorsa yeniden getirme açık olmalı", state.canImport)
    }

    @Test
    fun `kayit dili saglayicidan gelir`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel(language = RecipeLanguage.ENGLISH)
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/mucver"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()
        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()

        val recipe = savedRepository.saved.single().recipe
        assertEquals(RecipeLanguage.ENGLISH, recipe.language)
    }

    // ── Paylaş menüsü rota argümanları ve başlangıç önceliği (issue #195) ──

    @Test
    fun `uygulama ici giriste adres bos ve uyari kapali baslar`() = runTest(testDispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("", state.url)
        assertFalse(state.showSharedWithoutUrlNotice)
        assertFalse(state.canImport)
        assertFalse(state.isImporting)
        assertNull(state.error)
        assertNull(importRepository.requestedUrl)
    }

    @Test
    fun `rota sharedUrl adres alanini doldurur ama otomatik getirme yapmaz`() = runTest(testDispatcher) {
        importRepository.result = AppResult.success(importedRecipe())
        val viewModel = viewModel(
            savedState = routeHandle(sharedUrl = "https://ornek.com/paylasilan-tarif"),
        )
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("https://ornek.com/paylasilan-tarif", state.url)
        assertTrue("dolu adresle getirme düğmesi etkin olmalı", state.canImport)
        assertFalse(state.showSharedWithoutUrlNotice)
        assertFalse("init'te otomatik getirme başlamamalı", state.isImporting)
        assertNull("kullanıcı Getir'e basmadan sunucuya istek gitmemeli", importRepository.requestedUrl)
    }

    @Test
    fun `savedStateHandle icindeki duzenlenmis adres rota argumanina baskindir`() = runTest(testDispatcher) {
        val handle = routeHandle(sharedUrl = "https://ornek.com/ilk-paylasilan")
        val viewModel = viewModel(savedState = handle)
        assertEquals("https://ornek.com/ilk-paylasilan", viewModel.state.value.url)

        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/kullanicinin-duzelttigi"))

        val restored = viewModel(savedState = handle.afterProcessDeath())
        advanceUntilIdle()

        assertEquals(
            "süreç ölümünde kullanıcının düzelttiği adres ilk paylaşılan adrese geri dönmemeli",
            "https://ornek.com/kullanicinin-duzelttigi",
            restored.state.value.url,
        )
        assertNull("süreç ölümünden dönüşte de otomatik getirme yapılmamalı", importRepository.requestedUrl)
    }

    @Test
    fun `kullanici paylasilan adresi temizlerse surec olumunden sonra da bos kalir`() = runTest(testDispatcher) {
        val handle = routeHandle(sharedUrl = "https://ornek.com/ilk-paylasilan")
        val viewModel = viewModel(savedState = handle)

        viewModel.onAction(ImportPreviewAction.UrlChanged(""))

        val restored = viewModel(savedState = handle.afterProcessDeath())
        advanceUntilIdle()

        assertEquals(
            "kullanıcının sildiği adres süreç ölümünde ilk paylaşılan adrese geri dönmemeli",
            "",
            restored.state.value.url,
        )
    }

    @Test
    fun `sharedWithoutUrl true iken uyari gosterilir ve hata alani bos kalir`() = runTest(testDispatcher) {
        val viewModel = viewModel(savedState = routeHandle(sharedWithoutUrl = true))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.showSharedWithoutUrlNotice)
        assertEquals("", state.url)
        assertNull("uyarı bir AppError değildir", state.error)
        assertNull(importRepository.requestedUrl)
    }

    @Test
    fun `adres degisince sharedWithoutUrl uyarisi kapanir ve yeniden yaratilan viewmodelde geri gelmez`() =
        runTest(testDispatcher) {
            val handle = routeHandle(sharedWithoutUrl = true)
            val viewModel = viewModel(savedState = handle)
            assertTrue(viewModel.state.value.showSharedWithoutUrlNotice)

            viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/yapistirilan"))

            assertFalse(
                "kullanıcı adres alanını değiştirdiğinde uyarı kapanmalı",
                viewModel.state.value.showSharedWithoutUrlNotice,
            )

            // Aynı SavedStateHandle ile yeniden yaratılan ViewModel (ör. rotasyon)
            val recreated = viewModel(savedState = handle)
            assertFalse(
                "aynı SavedStateHandle ile yeniden yaratılan ViewModel uyarıyı tekrar göstermemeli",
                recreated.state.value.showSharedWithoutUrlNotice,
            )
            assertEquals("https://ornek.com/yapistirilan", recreated.state.value.url)

            // Süreç ölümünden sonra yeniden yaratılan ViewModel
            val afterDeath = viewModel(savedState = handle.afterProcessDeath())
            assertFalse(
                "süreç ölümünden sonra da kapatılan uyarı geri gelmemeli",
                afterDeath.state.value.showSharedWithoutUrlNotice,
            )
            assertEquals("https://ornek.com/yapistirilan", afterDeath.state.value.url)
        }

    // ── Deterministik alerjen taraması (issue #233, ADR-0024) ──────────────

    @Test
    fun `ice aktarilan tarif kullanici alerjeninin es anlamlisini iceriyorsa onizleme ve kayitta uyari uretir`() =
        runTest(testDispatcher) {
            userPreferences.setAllergens(listOf("süt", "yer fıstığı"))
            importRepository.result = AppResult.success(
                importedRecipe(
                    ingredients = listOf("2 yemek kaşığı tereyağı", "50 g fıstık ezmesi"),
                    steps = listOf("Tereyağını eritin ve fıstık ezmesiyle karıştırın."),
                ),
            )
            val viewModel = viewModel()
            viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/fistikli"))
            viewModel.onAction(ImportPreviewAction.ImportClicked)
            advanceUntilIdle()

            val previewWarnings = viewModel.state.value.allergenWarnings
            assertEquals(2, previewWarnings.size)
            assertTrue(previewWarnings.any { it.contains("süt") })
            assertTrue(previewWarnings.any { it.contains("yer fıstığı") })

            viewModel.onAction(ImportPreviewAction.SaveClicked)
            advanceUntilIdle()

            val savedWarnings = savedRepository.saved.single().recipe.allergenWarnings
            assertEquals(previewWarnings, savedWarnings)
        }

    @Test
    fun `alerjen iceren malzeme satiri cikarilinca uyari guncellenir`() = runTest(testDispatcher) {
        userPreferences.setAllergens(listOf("süt"))
        importRepository.result = AppResult.success(
            importedRecipe(
                ingredients = listOf("2 yemek kaşığı tereyağı", "1 çay kaşığı tuz"),
                steps = listOf("Malzemeleri karıştırın."),
            ),
        )
        val viewModel = viewModel()
        viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/tuzlu"))
        viewModel.onAction(ImportPreviewAction.ImportClicked)
        advanceUntilIdle()
        assertEquals(1, viewModel.state.value.allergenWarnings.size)

        viewModel.onAction(ImportPreviewAction.LineToggled(0))
        advanceUntilIdle()
        assertTrue(viewModel.state.value.allergenWarnings.isEmpty())

        viewModel.onAction(ImportPreviewAction.SaveClicked)
        advanceUntilIdle()
        assertTrue(savedRepository.saved.single().recipe.allergenWarnings.isEmpty())
    }

    @Test
    fun `ice aktarilan tarifte Antep fistigi yer fistigi alerjisinde yanlis pozitif uretmez`() =
        runTest(testDispatcher) {
            userPreferences.setAllergens(listOf("yer fıstığı"))
            importRepository.result = AppResult.success(
                importedRecipe(
                    ingredients = listOf("50 g Antep fıstığı", "1 su bardağı pirinç"),
                    steps = listOf("Antep fıstıklarını hafifçe kavurun."),
                ),
            )
            val viewModel = viewModel()
            viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/pilav"))
            viewModel.onAction(ImportPreviewAction.ImportClicked)
            advanceUntilIdle()

            assertTrue(viewModel.state.value.allergenWarnings.isEmpty())
            assertEquals(listOf("yer fıstığı"), viewModel.state.value.reminderAllergens)
        }

    @Test
    fun `kismi eslesmede uyari ile birlikte eslesmeyen alerjen hatirlatma listesinde kalir`() =
        runTest(testDispatcher) {
            userPreferences.setAllergens(listOf("süt", "yer fıstığı"))
            importRepository.result = AppResult.success(
                importedRecipe(
                    ingredients = listOf("2 yemek kaşığı tereyağı", "1 çay kaşığı tuz"),
                    steps = listOf("Karıştırın."),
                ),
            )
            val viewModel = viewModel()
            viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/tereyagli"))
            viewModel.onAction(ImportPreviewAction.ImportClicked)
            advanceUntilIdle()

            assertEquals(1, viewModel.state.value.allergenWarnings.size)
            assertEquals(listOf("yer fıstığı"), viewModel.state.value.reminderAllergens)

            // Tereyağı satırı çıkarıldığında uyarı kalkar ve iki alerjen de hatırlatmaya döner.
            viewModel.onAction(ImportPreviewAction.LineToggled(0))
            advanceUntilIdle()
            assertTrue(viewModel.state.value.allergenWarnings.isEmpty())
            assertEquals(listOf("süt", "yer fıstığı"), viewModel.state.value.reminderAllergens)
        }

    @Test
    fun `satir duzenleme alerjen taramasi debounce ile calisir ve son degeri esas alir`() =
        runTest(testDispatcher) {
            userPreferences.setAllergens(listOf("süt", "peanut"))
            importRepository.result = AppResult.success(
                importedRecipe(
                    ingredients = listOf("1 çay kaşığı tuz"),
                    steps = listOf("Karıştırın."),
                ),
            )
            val viewModel = viewModel()
            viewModel.onAction(ImportPreviewAction.UrlChanged("https://ornek.com/sade"))
            viewModel.onAction(ImportPreviewAction.ImportClicked)
            advanceUntilIdle()
            assertTrue(viewModel.state.value.allergenWarnings.isEmpty())

            // Hızlı tuş vuruşlarında debounce dolmadan tarama tetiklenmez.
            viewModel.onAction(ImportPreviewAction.LineEdited(0, "1 yemek kaşığı tere"))
            advanceTimeBy(100)
            assertTrue(viewModel.state.value.allergenWarnings.isEmpty())

            viewModel.onAction(ImportPreviewAction.LineEdited(0, "1 yemek kaşığı tereyağı"))
            advanceUntilIdle()
            assertEquals(1, viewModel.state.value.allergenWarnings.size)
            assertTrue(viewModel.state.value.allergenWarnings.single().contains("süt"))
            assertEquals(listOf("peanut"), viewModel.state.value.reminderAllergens)

            // İngilizce satır düzenlemesinde de debounce sonrası son değer taranır.
            viewModel.onAction(ImportPreviewAction.LineEdited(0, "2 tbsp peanut butter"))
            advanceUntilIdle()
            assertEquals(1, viewModel.state.value.allergenWarnings.size)
            assertTrue(viewModel.state.value.allergenWarnings.single().contains("peanut"))
            assertEquals(listOf("süt"), viewModel.state.value.reminderAllergens)
        }
}
