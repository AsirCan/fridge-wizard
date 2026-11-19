package com.fridgewizard.app.domain.usecase

import com.fridgewizard.shared.measurement.MeasurementUnit
import com.fridgewizard.app.core.model.AccountSession
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.core.model.PendingRecipeInput
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.ShoppingListItem
import com.fridgewizard.app.data.session.InMemoryRecipeSessionRepository
import com.fridgewizard.app.testing.FakeAccountRepository
import com.fridgewizard.app.testing.FakePantryRepository
import com.fridgewizard.app.testing.FakeRecipeHistoryRepository
import com.fridgewizard.app.testing.FakeSavedRecipeRepository
import com.fridgewizard.app.testing.FakeShoppingListRepository
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.testing.sampleRecipe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #18: tek akışla tüm yerel kullanıcı verisinin silindiğini sabitler. */
class ClearAllUserDataUseCaseTest {

    private val saved = FakeSavedRecipeRepository()
    private val history = FakeRecipeHistoryRepository()
    private val shopping = FakeShoppingListRepository()
    private val pantry = FakePantryRepository()
    private val prefs = FakeUserPreferencesRepository(
        initialLanguage = RecipeLanguage.ENGLISH,
        initialDietTags = setOf("vegan"),
        initialAllergens = listOf("fındık"),
    )
    private val recipeSession = InMemoryRecipeSessionRepository()
    private val account = FakeAccountRepository(initialSession = AccountSession("ornek@gmail.com"))
    private val useCase =
        ClearAllUserDataUseCase(saved, history, shopping, pantry, prefs, recipeSession, account)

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

        pantry.upsert(
            PantryItem(
                id = "pnt-1",
                name = "süt",
                quantity = 1.0,
                unit = MeasurementUnit.LITER,
                addedAtEpochMillis = 1L,
            ),
        )

        useCase()

        assertTrue("kayıtlı tarifler silinmeli", saved.saved.isEmpty())
        assertTrue("geçmiş silinmeli", history.entries.isEmpty())
        assertTrue("alışveriş listesi silinmeli", shopping.items.isEmpty())
        // Kiler issue #18 kapandıktan sonra eklendi (issue #21) ve bu akışa
        // bağlanmamıştı: `PantryDao.deleteAll()` "tüm verilerimi sil" için
        // yazılmış olmasına rağmen çağrılmıyordu. Kısmi silme, Play
        // politikasının silme şartını karşılamaz (issue #106).
        assertTrue("kiler silinmeli", pantry.items.value.isEmpty())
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
    /**
     * Akıllı varsayılanlar da sıfırlanır (issue #199 kabul ölçütü).
     *
     * Silme sonrası kullanıcı, **sildiği** varsayılanlarla değil ürünün
     * başlangıç değerleriyle (2 porsiyon, 30 dk, kiler bilgi satırı kapalı)
     * karşılaşmalı; aksi hâlde "tüm verilerimi sil" kısmi silme olurdu.
     */
    @Test
    fun `akilli varsayilanlar da sifirlanir`() = runTest {
        prefs.setDefaultServings(4)
        prefs.setDefaultMaxTimeMinutes(null)
        prefs.setPantrySeedNoticePending(true)

        useCase()

        assertEquals(2, prefs.defaultServings.first())
        assertEquals(30, prefs.defaultMaxTimeMinutes.first())
        assertFalse(prefs.isPantrySeedNoticePending.first())
    }

    /**
     * Hazırlık durumu da "tüm verilerimi sil" kapsamındadır (issue #200):
     * mandal temizlenmezse silme sonrası kart, silinen verilerle kazanılmış
     * ilerlemeyi göstermeye devam ederdi.
     */
    @Test
    fun `hazirlik durumu da sifirlanir`() = runTest {
        prefs.setDefaultServings(4)
        prefs.latchKitchenReadinessSteps(setOf("ONBOARDING"))
        prefs.setKitchenReadinessCardDismissed(true)

        useCase()

        assertFalse("porsiyon seçimi sıfırlanmalı", prefs.hasChosenDefaultServings.first())
        assertTrue("mandal boşalmalı", prefs.kitchenReadinessLatchedSteps.first().isEmpty())
        assertFalse("kart yeniden görünür olmalı", prefs.isKitchenReadinessCardDismissed.first())
    }

    /**
     * Bellek içi tarif oturumu da silinmeli (issue #106).
     *
     * Temizlenmezse silmeden sonra tarif ekranına dönen kullanıcı, **az önce
     * sildiği** malzemelerden tarif üretebilirdi. Verinin kalıcı olmaması
     * silinmemesini haklı çıkarmaz: kullanıcı "sil" dediği anda o veri hâlâ
     * oradadır ve Play politikası "silme talebinde ilişkili kullanıcı verisi de
     * silinir" diyor.
     */
    @Test
    fun `bellek ici tarif oturumu da silinir`() = runTest {
        recipeSession.setPendingInput(
            PendingRecipeInput(
                ingredients = listOf(
                    Ingredient(
                        id = "ing-1",
                        name = "Domates",
                        quantity = 3.0,
                        unit = MeasurementUnit.PIECE,
                    ),
                ),
                servings = 4,
                maxTimeMinutes = 45,
            ),
        )
        assertNotNull("ön koşul: oturum dolu olmalı", recipeSession.pendingInput.value)

        useCase()

        assertNull(
            "silme sonrası bekleyen tarif girdisi kalmamalı",
            recipeSession.pendingInput.value,
        )
    }

    /**
     * Hesap oturumu da silinir (issue #103).
     *
     * Cihazda duran e-posta kullanıcı verisidir; bırakılırsa "tüm verilerimi
     * sil" kısmi bir silme olur ve Play politikasının "ilişkili kullanıcı
     * verisi de silinir" şartı karşılanmaz (issue #106).
     */
    @Test
    fun `hesap oturumu da silinir`() = runTest {
        assertNotNull("ön koşul: oturum dolu olmalı", account.currentSession)

        useCase()

        assertNull("silme sonrası oturum kalmamalı", account.currentSession)
    }

    /** Kayıptan kaçınma reddetme tercihleri de "tüm verilerimi sil" ile sıfırlanır (issue #203). */
    @Test
    fun `kayiptan kacinma bildirim tercihleri de sifirlanir`() = runTest {
        prefs.dismissUnsavedRecipeNotice("rcp-1")
        prefs.markBackupPromptDismissed()

        useCase()

        assertTrue(prefs.dismissedUnsavedRecipeIds.first().isEmpty())
        assertFalse(prefs.isBackupPromptDismissed.first())
    }
}
