package com.fridgewizard.app.presentation.saved

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.model.SavedRecipe
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.screenshot.pagingItemsOf
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Kayıtlı tarifler ekranının **etkileşim** testleri (issue #28).
 *
 * İki bölüm (kayıtlı / geçmiş) tek ekranı paylaşıyor ve her birinin kendi
 * eylemleri var. Kapılar ikisini de çizer ama hangi bölümde hangi eylemin
 * **bulunmaması** gerektiğini görmez — geçmiş temizleme düğmesinin kayıtlı
 * sekmesinde çıkması, kullanıcının bambaşka bir veriyi silmesi demek olurdu.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
class SavedRecipesContentTest {

    private fun content(
        state: SavedRecipesUiState,
        recipes: List<SavedRecipe> = ScreenshotFixtures.savedRecipes,
        onAction: (SavedRecipesAction) -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                SavedRecipesContent(
                    state = state,
                    recipes = pagingItemsOf(recipes),
                    onAction = onAction,
                    onOpenRecipe = {},
                    onOpenHistoryRecipe = {},
                )
            }
        }
    }

    private fun saved(
        searchQuery: String = "",
        favoritesOnly: Boolean = false,
    ) = SavedRecipesUiState(
        isLoading = false,
        savedCount = ScreenshotFixtures.savedRecipes.size,
        searchQuery = searchQuery,
        favoritesOnly = favoritesOnly,
        section = SavedSection.SAVED,
    )

    private fun history() = SavedRecipesUiState(
        isLoading = false,
        section = SavedSection.HISTORY,
        history = ScreenshotFixtures.history,
    )

    // ── Arama ve filtre ─────────────────────────────────────────────────────

    @Test
    fun `arama metni aksiyona donusur`() = runComposeUiTest {
        val actions = mutableListOf<SavedRecipesAction>()
        setContent(content(saved(), onAction = actions::add))

        onNodeWithTag("saved_search_field").performTextInput("mercimek")

        assertEquals(listOf(SavedRecipesAction.UpdateSearchQuery("mercimek")), actions)
    }

    @Test
    fun `favori filtresi dokunusu aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<SavedRecipesAction>()
        setContent(content(saved(), onAction = actions::add))

        onNodeWithTag("saved_favorites_filter").performClick()

        assertEquals(listOf(SavedRecipesAction.ToggleFavoritesOnly), actions)
    }

    /**
     * Favori dokunuşu **mevcut** durumu gönderir, hedefi değil — tersini alma
     * işi ViewModel'de (`setFavorite(id, !isFavorite)`). İsim tuzaklı olduğu
     * için sözleşme burada sabitleniyor: fikstürdeki ilk tarif favori, o yüzden
     * gönderilen değer `true`.
     */
    @Test
    fun `favori dokunusu mevcut durumu gonderir`() = runComposeUiTest {
        val actions = mutableListOf<SavedRecipesAction>()
        val favorite = ScreenshotFixtures.savedRecipes.first()
        setContent(content(saved(), onAction = actions::add))

        onNodeWithTag("favorite_toggle_${favorite.recipe.id}").performClick()

        assertEquals(
            listOf(SavedRecipesAction.ToggleFavorite(favorite.recipe.id, favorite.isFavorite)),
            actions,
        )
    }

    // ── Bölüm geçişi ────────────────────────────────────────────────────────

    @Test
    fun `gecmis sekmesine gecis aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<SavedRecipesAction>()
        setContent(content(saved(), onAction = actions::add))

        onNodeWithTag("saved_section_history").performClick()

        assertEquals(listOf(SavedRecipesAction.SelectSection(SavedSection.HISTORY)), actions)
    }

    /**
     * Geçmiş temizleme düğmesi yalnız geçmiş bölümünde bulunur. Kayıtlı
     * sekmesinde görünseydi, kullanıcı kaydettiklerini sildiğini sanarak
     * geçmişini silerdi.
     */
    @Test
    fun `kayitli sekmesinde gecmis temizleme dugmesi cizilmez`() = runComposeUiTest {
        setContent(content(saved()))

        onNodeWithTag("history_clear_button").assertDoesNotExist()
    }

    @Test
    fun `gecmis sekmesinde temizleme dugmesi aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<SavedRecipesAction>()
        setContent(content(history(), recipes = emptyList(), onAction = actions::add))

        onNodeWithTag("history_clear_button").assertIsDisplayed().performClick()
        // Toplu silme geri alınamaz; önce onay istenir, eylem onaydan sonra gider.
        assertEquals(emptyList<SavedRecipesAction>(), actions)
        onNodeWithTag("clear_history_confirm").assertIsDisplayed().performClick()

        assertEquals(listOf(SavedRecipesAction.ClearHistory), actions)
    }

    // ── Boş sonuç ───────────────────────────────────────────────────────────

    /**
     * Hiç kayıt yokken arama alanı **hiç çizilmez**. Boş bir kütüphanede arama
     * kutusu sunmak, kullanıcıya sorgusunu düzeltirse sonuç bulacağını ima
     * ederdi; ekran bu ayrımı `savedCount` üzerinden yapıyor (issue #34).
     */
    @Test
    fun `hic kayit yokken arama alani cizilmez`() = runComposeUiTest {
        setContent(
            content(
                SavedRecipesUiState(isLoading = false, savedCount = 0, section = SavedSection.SAVED),
                recipes = emptyList(),
            ),
        )

        onNodeWithTag("saved_empty").assertIsDisplayed()
        onNodeWithTag("saved_search_field").assertDoesNotExist()
    }

    // ── Sahiplenme ve pişirme rozetleri (issue #202) ────────────────────────

    @Test
    fun `kullanici adi varken kart displayTitle ve a11y etiketlerini kullanir`() = runComposeUiTest {
        val personalized = SavedRecipe(
            recipe = ScreenshotFixtures.recipe.copy(id = "rcp-own", title = "AI Başlığı"),
            isFavorite = false,
            userTitle = "Annemin usulü mercimek",
            cookCount = 0,
        )
        setContent(
            content(
                state = SavedRecipesUiState(isLoading = false, savedCount = 1),
                recipes = listOf(personalized),
            ),
        )

        onNodeWithText("Annemin usulü mercimek").assertIsDisplayed()
        onNodeWithText("AI Başlığı").assertDoesNotExist()
        onNode(hasContentDescription("Annemin usulü mercimek tarifini favorilere ekle"))
            .assertIsDisplayed()
        onNode(hasContentDescription("Annemin usulü mercimek malzemesini sil"))
            .assertIsDisplayed()
    }

    @Test
    fun `rozet kurallari dort durumda dogru metin ve tek cumle TalkBack semantigi uretir`() {
        val items = listOf(
            SavedRecipe(
                recipe = ScreenshotFixtures.recipe.copy(id = "both"),
                userTitle = "Özel güveç",
                cookCount = 3,
            ),
            SavedRecipe(
                recipe = ScreenshotFixtures.recipe.copy(id = "only-own", title = "Mercimek"),
                userNote = "Tuzu az",
                cookCount = 0,
            ),
            SavedRecipe(
                recipe = ScreenshotFixtures.recipe.copy(id = "only-cooked", title = "Menemen"),
                cookCount = 1,
            ),
            SavedRecipe(
                recipe = ScreenshotFixtures.recipe.copy(id = "plain", title = "Sade"),
                cookCount = 0,
            ),
        )

        runComposeUiTest {
            setContent(
                content(
                    state = SavedRecipesUiState(isLoading = false, savedCount = items.size),
                    recipes = items,
                ),
            )

            val bothNode = onNodeWithTag("saved_recipe_badge_both", useUnmergedTree = true)
                .fetchSemanticsNode()
            assertEquals(
                listOf("Senin sürümün, 3 kez pişirdin"),
                bothNode.config.getOrNull(SemanticsProperties.ContentDescription),
            )
            assertNull(bothNode.config.getOrNull(SemanticsProperties.Text))

            val onlyOwnNode = onNodeWithTag("saved_recipe_badge_only-own", useUnmergedTree = true)
                .fetchSemanticsNode()
            assertEquals(
                listOf("Senin sürümün"),
                onlyOwnNode.config.getOrNull(SemanticsProperties.ContentDescription),
            )
            val onlyCookedNode = onNodeWithTag("saved_recipe_badge_only-cooked", useUnmergedTree = true)
                .fetchSemanticsNode()
            assertEquals(
                listOf("1 kez pişirdin"),
                onlyCookedNode.config.getOrNull(SemanticsProperties.ContentDescription),
            )
            onNodeWithTag("saved_recipe_badge_plain", useUnmergedTree = true).assertDoesNotExist()
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        runComposeUiTest {
            setContent(
                content(
                    state = SavedRecipesUiState(isLoading = false, savedCount = items.size),
                    recipes = items,
                ),
            )

            val bothNodeEn = onNodeWithTag("saved_recipe_badge_both", useUnmergedTree = true)
                .fetchSemanticsNode()
            assertEquals(
                listOf("Your version, cooked 3 times"),
                bothNodeEn.config.getOrNull(SemanticsProperties.ContentDescription),
            )
            val onlyCookedNodeEn = onNodeWithTag("saved_recipe_badge_only-cooked", useUnmergedTree = true)
                .fetchSemanticsNode()
            assertEquals(
                listOf("Cooked 1 time"),
                onlyCookedNodeEn.config.getOrNull(SemanticsProperties.ContentDescription),
            )
        }
    }
}
