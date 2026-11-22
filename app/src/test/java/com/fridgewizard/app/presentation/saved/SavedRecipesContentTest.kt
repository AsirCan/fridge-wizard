package com.fridgewizard.app.presentation.saved

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.accessibilityTraversalOrder
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.adaptive.assertNoViolations
import com.fridgewizard.app.adaptive.auditAdaptive
import com.fridgewizard.app.core.model.RecipeHistoryEntry
import com.fridgewizard.app.core.model.SavedRecipe
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.screenshot.pagingItemsOf
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SavedRecipesContentTest {

    private fun content(
        state: SavedRecipesUiState,
        recipes: List<SavedRecipe> = ScreenshotFixtures.savedRecipes,
        savedRecipeIds: Set<String> = emptySet(),
        onAction: (SavedRecipesAction) -> Unit = {},
        onOpenRecipe: (String) -> Unit = {},
        onNavigateToIngredients: () -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                SavedRecipesContent(
                    state = state,
                    recipes = pagingItemsOf(recipes),
                    savedRecipeIds = savedRecipeIds,
                    onAction = onAction,
                    onOpenRecipe = onOpenRecipe,
                    onOpenHistoryRecipe = {},
                    onNavigateToIngredients = onNavigateToIngredients,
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

    @Test
    fun `kayitli bos durumunda CTA gorunur ve malzeme girisine goturur`() = runComposeUiTest {
        var navigated = 0
        setContent(
            content(
                SavedRecipesUiState(isLoading = false, savedCount = 0, section = SavedSection.SAVED),
                recipes = emptyList(),
                onNavigateToIngredients = { navigated++ },
            ),
        )

        onNodeWithTag("saved_empty_cta").assertIsDisplayed().performClick()

        assertEquals(1, navigated)
    }

    @Test
    fun `gecmis bos durumunda CTA gorunur ve malzeme girisine goturur`() = runComposeUiTest {
        var navigated = 0
        setContent(
            content(
                SavedRecipesUiState(
                    isLoading = false,
                    section = SavedSection.HISTORY,
                    history = emptyList(),
                ),
                recipes = emptyList(),
                onNavigateToIngredients = { navigated++ },
            ),
        )

        onNodeWithTag("history_empty").assertIsDisplayed()
        onNodeWithTag("history_empty_cta").assertIsDisplayed().performClick()

        assertEquals(1, navigated)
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
        try {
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
        } finally {
            RuntimeEnvironment.setQualifiers("tr-rTR-w411dp-h891dp-xhdpi")
        }
    }

    // ── Geçmiş silinme rozeti ve #104 yedekleme çerçevesi (issue #203) ──────

    @Test
    fun `gecmiste yalniz son uretim esigindeki kalemlerde rozet ve TalkBack cumlesi gorunur`() {
        val maxEntries = RecipeHistoryRepository.MAX_ENTRIES
        val threshold = RecipeHistoryRepository.EXPIRY_WARNING_THRESHOLD
        val warningStart = maxEntries - threshold + 1
        val entries = (1..maxEntries).map { position ->
            RecipeHistoryEntry(
                recipe = ScreenshotFixtures.recipe.copy(
                    id = "hist-$position",
                    title = "Geçmiş Tarif $position",
                ),
                generatedAtEpochMillis = ScreenshotFixtures.FIXED_NOW_MILLIS - position * 60_000L,
            )
        }
        val historyState = SavedRecipesUiState(
            isLoading = false,
            section = SavedSection.HISTORY,
            history = entries,
        )

        runComposeUiTest {
            setContent(content(state = historyState, recipes = emptyList()))

            // 17. sırada (eşikten bir önce) rozet hiç oluşturulmaz.
            onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_card_hist-${warningStart - 1}"))
            onNodeWithTag("history_expiry_badge_hist-${warningStart - 1}", useUnmergedTree = true)
                .assertDoesNotExist()

            // 18. sırada kalan 3 üretim rozeti + TalkBack tam cümlesi vardır.
            onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_card_hist-$warningStart"))
            val badge18 = onNodeWithTag("history_expiry_badge_hist-$warningStart", useUnmergedTree = true)
                .assertIsDisplayed()
                .fetchSemanticsNode()
            assertEquals(
                listOf("Bu tarif geçmişten $threshold üretim sonra silinecek."),
                badge18.config.getOrNull(SemanticsProperties.ContentDescription),
            )
            assertNull(badge18.config.getOrNull(SemanticsProperties.Text))

            // 20. sırada kalan 1 üretim rozeti vardır.
            onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_card_hist-$maxEntries"))
            val badge20 = onNodeWithTag("history_expiry_badge_hist-$maxEntries", useUnmergedTree = true)
                .assertIsDisplayed()
                .fetchSemanticsNode()
            assertEquals(
                listOf("Bu tarif geçmişten 1 üretim sonra silinecek."),
                badge20.config.getOrNull(SemanticsProperties.ContentDescription),
            )
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        try {
            runComposeUiTest {
                setContent(content(state = historyState, recipes = emptyList()))

                onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_card_hist-$warningStart"))
                val badge18En = onNodeWithTag("history_expiry_badge_hist-$warningStart", useUnmergedTree = true)
                    .fetchSemanticsNode()
                assertEquals(
                    listOf("This recipe will be removed from history in $threshold generations."),
                    badge18En.config.getOrNull(SemanticsProperties.ContentDescription),
                )

                onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_card_hist-$maxEntries"))
                val badge20En = onNodeWithTag("history_expiry_badge_hist-$maxEntries", useUnmergedTree = true)
                    .fetchSemanticsNode()
                assertEquals(
                    listOf("This recipe will be removed from history in 1 generation."),
                    badge20En.config.getOrNull(SemanticsProperties.ContentDescription),
                )
            }
        } finally {
            RuntimeEnvironment.setQualifiers("tr-rTR-w411dp-h891dp-xhdpi")
        }
    }

    @Test
    fun `gecmiste kalici kaydi olan tarifte silinme rozeti gosterilmez`() = runComposeUiTest {
        val maxEntries = RecipeHistoryRepository.MAX_ENTRIES
        val threshold = RecipeHistoryRepository.EXPIRY_WARNING_THRESHOLD
        val warningStart = maxEntries - threshold + 1
        val entries = (1..maxEntries).map { position ->
            RecipeHistoryEntry(
                recipe = ScreenshotFixtures.recipe.copy(
                    id = "hist-$position",
                    title = "Geçmiş Tarif $position",
                ),
                generatedAtEpochMillis = ScreenshotFixtures.FIXED_NOW_MILLIS - position * 60_000L,
            )
        }
        val historyState = SavedRecipesUiState(
            isLoading = false,
            section = SavedSection.HISTORY,
            history = entries,
        )
        val savedId = "hist-$warningStart"

        setContent(
            content(
                state = historyState,
                recipes = emptyList(),
                savedRecipeIds = setOf(savedId),
            ),
        )

        // Kalıcı kaydı olan tarif geçmişten silinse bile kütüphanede kalır.
        onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_card_$savedId"))
        onNodeWithTag("history_expiry_badge_$savedId", useUnmergedTree = true).assertDoesNotExist()

        // Kaydedilmemiş son satırda rozet aynen gösterilir.
        val unsavedId = "hist-$maxEntries"
        onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_card_$unsavedId"))
        onNodeWithTag("history_expiry_badge_$unsavedId", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `yedekleme bayragi kapaliyken yedekleme yuzeyi hic olusturulmaz`() = runComposeUiTest {
        setContent(
            content(
                state = saved().copy(
                    isCloudBackupEnabled = false,
                    showBackupFramingSheet = true,
                    backupSummary = CloudBackupSummary(
                        savedRecipeCount = 14,
                        pantryItemCount = 23,
                        shoppingItemCount = 9,
                    ),
                ),
            ),
        )

        onNodeWithTag("cloud_backup_sheet").assertDoesNotExist()
        onNodeWithTag("cloud_backup_sheet_body").assertDoesNotExist()
        onNodeWithTag("cloud_backup_confirm").assertDoesNotExist()
    }

    @Test
    fun `yedekleme bayragi acikken sayilar gosterilir karanlik kalip ifadesi yoktur`() =
        runComposeUiTest {
            val actions = mutableListOf<SavedRecipesAction>()
            setContent(
                content(
                    state = saved().copy(
                        isCloudBackupEnabled = true,
                        showBackupFramingSheet = true,
                        backupSummary = CloudBackupSummary(
                            savedRecipeCount = 14,
                            pantryItemCount = 23,
                            shoppingItemCount = 9,
                        ),
                    ),
                    onAction = actions::add,
                ),
            )

            onNodeWithTag("cloud_backup_sheet").assertIsDisplayed()
            onNodeWithText("14 tarifin yalnız bu telefonda").assertIsDisplayed()
            onNodeWithText("14 kayıtlı tarif, 23 kiler kalemi ve 9 alışveriş kalemi bu cihazda. Telefon kaybolursa bunlar da gider.")
                .assertIsDisplayed()
            onNodeWithText("Riski göze alıyorum", substring = true).assertDoesNotExist()
            onNodeWithTag("cloud_backup_confirm").assertIsEnabled().performClick()
            onNodeWithTag("cloud_backup_dismiss").assertIsEnabled().performClick()

            assertEquals(
                listOf(
                    SavedRecipesAction.AcceptBackupFraming,
                    SavedRecipesAction.DismissBackupFraming,
                ),
                actions,
            )
        }

    @Test
    fun `gecmis rozetli kart ve yedekleme govdesi 200 yazi olceginde erisilebilirlik ve adaptif kapilardan gecer`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val expiringEntry = ScreenshotFixtures.history.first()
            auditScreen {
                HistoryCard(
                    entry = expiringEntry,
                    remainingGenerations = 2,
                    onClick = {},
                )
            }.assertNoViolations("Geçmiş kartı — silinme rozetli")

            auditAdaptive(topLevel = false) {
                HistoryCard(
                    entry = expiringEntry,
                    remainingGenerations = 2,
                    onClick = {},
                )
            }.assertNoViolations("Geçmiş kartı — silinme rozetli")

            val summary = CloudBackupSummary(
                savedRecipeCount = 14,
                pantryItemCount = 23,
                shoppingItemCount = 9,
            )
            auditScreen {
                CloudBackupFramingSheetBody(
                    summary = summary,
                    onBackup = {},
                    onDismiss = {},
                )
            }.assertNoViolations("Yedekleme çerçevesi sayfası")

            auditAdaptive(
                requiredTags = listOf(
                    "cloud_backup_title",
                    "cloud_backup_body",
                    "cloud_backup_confirm",
                    "cloud_backup_dismiss",
                ),
                topLevel = false,
            ) {
                CloudBackupFramingSheetBody(
                    summary = summary,
                    onBackup = {},
                    onDismiss = {},
                )
            }.assertNoViolations("Yedekleme çerçevesi sayfası")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    // ── Kart ızgarası, tıklama semantiği ve odak sırası (issue #241, Faz 5) ─

    @Test
    fun `kayitli kartlar iki sutunlu izgarada yan yana yerlesir ve aksiyonlari korur`() =
        runComposeUiTest {
            val openedIds = mutableListOf<String>()
            val actions = mutableListOf<SavedRecipesAction>()
            val items = ScreenshotFixtures.savedRecipes
            setContent(
                content(
                    state = saved(),
                    recipes = items,
                    onAction = actions::add,
                    onOpenRecipe = openedIds::add,
                ),
            )

            val firstCard = onNodeWithText(items[0].displayTitle).fetchSemanticsNode()
            val secondCard = onNodeWithText(items[1].displayTitle).fetchSemanticsNode()

            // Telefonda (411dp) GridCells.Adaptive(160dp) iki sütun üretir.
            assertTrue(
                "İkinci kart birinci kartın sağında olmalı (${secondCard.boundsInRoot.left} > ${firstCard.boundsInRoot.right})",
                secondCard.boundsInRoot.left >= firstCard.boundsInRoot.right,
            )
            assertEquals(firstCard.boundsInRoot.top, secondCard.boundsInRoot.top, 2f)

            // Kartın tıklama semantiği ve eylemi korunur.
            assertEquals(
                "${items[0].displayTitle} tarifini aç",
                firstCard.config.getOrNull(SemanticsActions.OnClick)?.label,
            )
            onNodeWithText(items[0].displayTitle).performClick()
            assertEquals(listOf(items[0].recipe.id), openedIds)

            // Sil düğmesi mevcut contentDescription ve doğrudan silme akışını korur.
            onNodeWithContentDescription("${items[1].displayTitle} malzemesini sil").performClick()
            assertEquals(listOf(SavedRecipesAction.Delete(items[1].recipe.id)), actions)
        }

    @Test
    fun `kayitli kart TalkBack sirasi once baslik ve metayi sonra favori ve sil dugmelerini okur`() =
        runComposeUiTest {
            val item = ScreenshotFixtures.savedRecipes.first()
            setContent(
                content(
                    state = SavedRecipesUiState(isLoading = false, savedCount = 1),
                    recipes = listOf(item),
                ),
            )

            val order = onRoot().fetchSemanticsNode().accessibilityTraversalOrder()
            val descriptions = order.map { node ->
                val tag = node.config.getOrNull(SemanticsProperties.TestTag)
                val desc = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                Triple(tag, desc, text)
            }

            val cardIndex = descriptions.indexOfFirst { (_, _, texts) ->
                texts.any { it == item.displayTitle } &&
                    texts.any { it.contains("Toplam süre") }
            }
            val favIndex = descriptions.indexOfFirst { (tag, _, _) ->
                tag == "favorite_toggle_${item.recipe.id}"
            }
            val deleteIndex = descriptions.indexOfFirst { (_, desc, _) ->
                desc.any { it == "${item.displayTitle} malzemesini sil" }
            }

            assertTrue("Kart, favori ve sil düğmeleri sırada bulunmalı: $descriptions", cardIndex >= 0 && favIndex >= 0 && deleteIndex >= 0)
            assertTrue("Kart ($cardIndex) favoriden ($favIndex) önce okunmalı: $descriptions", cardIndex < favIndex)
            assertTrue("Favori ($favIndex) sil düğmesinden ($deleteIndex) önce okunmalı: $descriptions", favIndex < deleteIndex)
        }
}
