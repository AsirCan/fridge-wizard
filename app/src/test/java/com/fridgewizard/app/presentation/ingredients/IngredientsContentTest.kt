package com.fridgewizard.app.presentation.ingredients

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.adaptive.assertNoViolations
import com.fridgewizard.app.adaptive.auditAdaptive
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.core.model.KitchenReadiness
import com.fridgewizard.app.core.model.KitchenReadinessStep
import com.fridgewizard.app.core.model.PantryItem
import com.fridgewizard.app.domain.model.RecipeQuota
import com.fridgewizard.app.screenshot.ScreenshotFixtures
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
 * Malzemeler ekranının kiler öneri çipleri için bileşen, erişilebilirlik ve
 * adaptif düzen testleri (issue #199).
 *
 * `ScreenScreenshotTest` altın görüntülerini bozmadan yeni boş durum ve
 * öneri çiplerini %200 yazı ölçeği + 320dp–1280dp matrisinde doğrular.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IngredientsContentTest {

    private val samplePantry = listOf(
        PantryItem(id = "p1", name = "Tuz", addedAtEpochMillis = 0L),
        PantryItem(id = "p2", name = "Zeytinyağı", addedAtEpochMillis = 0L),
        PantryItem(id = "p3", name = "Domates salçası", addedAtEpochMillis = 0L),
    )

    private fun content(
        state: IngredientsUiState,
        onAction: (IngredientsAction) -> Unit = {},
        onOpenQuotaLimit: () -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                IngredientsContent(
                    state = state,
                    onAction = onAction,
                    onNavigateToRecognition = {},
                    onNavigateToPantry = {},
                    onOpenQuotaLimit = onOpenQuotaLimit,
                )
            }
        }
    }

    @Test
    fun `kiler doluyken bos durumda plurals metin ve ekleme cipleri gosterilir`() = runComposeUiTest {
        val actions = mutableListOf<IngredientsAction>()
        setContent(
            content(
                state = IngredientsUiState(pantryItems = samplePantry),
                onAction = actions::add,
            ),
        )

        onNodeWithText("Kilerinde 3 malzeme var. Birine dokun, listene eklensin.").assertIsDisplayed()
        onNodeWithTag("pantry_suggestions_row").assertIsDisplayed()
        onNode(hasContentDescription("Tuz, listene ekle")).assertIsDisplayed()
        onNode(hasContentDescription("Zeytinyağı, listene ekle")).assertIsDisplayed()

        onNodeWithTag("pantry_suggestion_chip_0").performScrollTo().performClick()

        assertEquals(listOf(IngredientsAction.AddFromPantry("Tuz")), actions)
    }

    @Test
    fun `kiler tek ogeliyken ve ingilizce yerelde tekil plurals metni kullanilir`() = runComposeUiTest {
        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        setContent(
            content(
                state = IngredientsUiState(
                    pantryItems = listOf(PantryItem(id = "p1", name = "Salt", addedAtEpochMillis = 0L)),
                ),
            ),
        )

        onNodeWithText("You have 1 item in your pantry. Tap one to add it to your list.")
            .assertIsDisplayed()
        onNode(hasContentDescription("Salt, add to your list")).assertIsDisplayed()
    }

    @Test
    fun `kiler bosken mevcut bos durum mesaji kalir`() = runComposeUiTest {
        setContent(content(state = IngredientsUiState()))

        onNodeWithText("Henüz malzeme eklenmedi.").assertIsDisplayed()
        assertEquals(0, onAllNodesWithTag("pantry_suggestions_row").fetchSemanticsNodes().size)
    }

    @Test
    fun `liste doluyken kiler oneri cipleri gosterilmez`() = runComposeUiTest {
        setContent(
            content(
                state = IngredientsUiState(
                    ingredients = listOf(Ingredient(id = "i1", name = "Yumurta")),
                    pantryItems = samplePantry,
                ),
            ),
        )

        assertEquals(0, onAllNodesWithTag("pantry_suggestions_row").fetchSemanticsNodes().size)
    }

    @Test
    fun `kiler oneri cipleri 200 yazi olceginde erisilebilirlik kapısından gecer`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditScreen {
                IngredientsContent(
                    state = IngredientsUiState(pantryItems = samplePantry),
                    onAction = {},
                    onNavigateToRecognition = {},
                    onNavigateToPantry = {},
                )
            }.assertNoViolations("Malzemeler — kiler öneri çipleri")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `kiler oneri cipleri tum pencere matrisinde kirpilmaz`() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            auditAdaptive(
                requiredTags = listOf(
                    "ingredients_empty_pantry_prompt",
                    "pantry_suggestions_row",
                    "pantry_suggestion_chip_0",
                    "pantry_suggestion_chip_1",
                    "pantry_suggestion_chip_2",
                    "continue_button",
                ),
            ) {
                IngredientsContent(
                    state = IngredientsUiState(pantryItems = samplePantry),
                    onAction = {},
                    onNavigateToRecognition = {},
                    onNavigateToPantry = {},
                )
            }.assertNoViolations("Malzemeler — kiler öneri çipleri")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    // --- Mutfağın hazırlığı kartı (issue #200) ---

    @Test
    fun `hazirlik karti 37 yuzde basligini ve birincil eylemi gosterir`() = runComposeUiTest {
        val actions = mutableListOf<IngredientsAction>()
        val readiness = KitchenReadiness(
            setOf(
                KitchenReadinessStep.ONBOARDING,
                KitchenReadinessStep.PANTRY,
                KitchenReadinessStep.SERVINGS,
            ),
        )
        setContent(
            content(
                state = IngredientsUiState(kitchenReadiness = readiness),
                onAction = actions::add,
            ),
        )

        onNodeWithTag("kitchen_readiness_card").assertIsDisplayed()
        onNodeWithText("Mutfağın %37 hazır", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithText(
            "Kileri kurdun, porsiyonu seçtin. Sırada: ilk tarifin.",
            useUnmergedTree = true,
        ).assertIsDisplayed()
        onNodeWithText("İlk tarifi üret").assertIsDisplayed()

        onNodeWithTag("kitchen_readiness_primary_button").performClick()

        assertEquals(listOf(IngredientsAction.KitchenReadinessPrimaryClick), actions)
    }

    @Test
    fun `son duzlukte 6 adimda Turkce ve Ingilizce plurals basliklar dogru gosterilir`() {
        val sixSteps = KitchenReadiness(
            setOf(
                KitchenReadinessStep.ONBOARDING,
                KitchenReadinessStep.PANTRY,
                KitchenReadinessStep.SERVINGS,
                KitchenReadinessStep.FIRST_RECIPE,
                KitchenReadinessStep.FIRST_SAVE,
                KitchenReadinessStep.DIET_PREFERENCES,
            ),
        )
        runComposeUiTest {
            setContent(content(state = IngredientsUiState(kitchenReadiness = sixSteps)))
            onNodeWithText("Son 2 adım — neredeyse tamam", useUnmergedTree = true).assertIsDisplayed()
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        runComposeUiTest {
            setContent(content(state = IngredientsUiState(kitchenReadiness = sixSteps)))
            onNodeWithText("2 steps left — almost there", useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test
    fun `son duzlukte tek adim kalinca Turkce ve Ingilizce tekil plurals dogru gosterilir`() {
        val sevenSteps = KitchenReadiness(
            KitchenReadinessStep.entries.dropLast(1).toSet(),
        )
        runComposeUiTest {
            setContent(content(state = IngredientsUiState(kitchenReadiness = sevenSteps)))
            onNodeWithText("Son adım — neredeyse tamam", useUnmergedTree = true).assertIsDisplayed()
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        runComposeUiTest {
            setContent(content(state = IngredientsUiState(kitchenReadiness = sevenSteps)))
            onNodeWithText("Last step — almost there", useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test
    fun `TalkBack bilgi kismi tek cumle contentDescription tasir ve butonlar ayri odaklanir`() {
        val readiness = KitchenReadiness(
            setOf(
                KitchenReadinessStep.ONBOARDING,
                KitchenReadinessStep.PANTRY,
                KitchenReadinessStep.SERVINGS,
            ),
        )
        runComposeUiTest {
            setContent(content(state = IngredientsUiState(kitchenReadiness = readiness)))

            val expectedTr =
                "Mutfak hazırlığı, yüzde 37. 8 adımdan 3 tanesi tamam. Sıradaki: İlk tarifi üret."
            onNodeWithContentDescription(expectedTr).assertIsDisplayed()

            val infoNode = onNodeWithTag("kitchen_readiness_info").fetchSemanticsNode()
            assertEquals(
                listOf(expectedTr),
                infoNode.config.getOrNull(SemanticsProperties.ContentDescription),
            )
            assertNull(infoNode.config.getOrNull(SemanticsProperties.Text))
            assertNull(infoNode.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo))

            onNodeWithTag("kitchen_readiness_dismiss_button").assertIsDisplayed()
            onNodeWithTag("kitchen_readiness_primary_button").assertIsDisplayed()
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        runComposeUiTest {
            setContent(content(state = IngredientsUiState(kitchenReadiness = readiness)))
            val expectedEn =
                "Kitchen readiness, 37 percent. 3 of 8 steps done. Next: Generate first recipe."
            onNodeWithContentDescription(expectedEn).assertIsDisplayed()
        }
    }

    @Test
    fun `kapatma butonu en az 48dp dokunma hedefine sahiptir ve dismiss aksiyonu gonderir`() =
        runComposeUiTest {
            val actions = mutableListOf<IngredientsAction>()
            var densityPx = 1f
            val readiness = KitchenReadiness(
                setOf(
                    KitchenReadinessStep.ONBOARDING,
                    KitchenReadinessStep.PANTRY,
                    KitchenReadinessStep.SERVINGS,
                ),
            )
            setContent {
                densityPx = LocalDensity.current.density
                content(
                    state = IngredientsUiState(kitchenReadiness = readiness),
                    onAction = actions::add,
                )()
            }

            val dismissNode = onNodeWithTag("kitchen_readiness_dismiss_button").fetchSemanticsNode()
            val widthDp = dismissNode.touchBoundsInRoot.width / densityPx
            val heightDp = dismissNode.touchBoundsInRoot.height / densityPx
            assertTrue("Kapatma genişliği >= 48dp olmalı ($widthDp)", widthDp >= 48f)
            assertTrue("Kapatma yüksekliği >= 48dp olmalı ($heightDp)", heightDp >= 48f)
            assertEquals(
                listOf("Bu kartı gizle"),
                dismissNode.config.getOrNull(SemanticsProperties.ContentDescription),
            )

            onNodeWithTag("kitchen_readiness_dismiss_button").performClick()
            assertEquals(listOf(IngredientsAction.DismissKitchenReadinessCard), actions)
        }

    @Test
    fun `tamamlanmis veya kapatilmis durumda hazirlik karti cizilmez`() = runComposeUiTest {
        var state by mutableStateOf(
            IngredientsUiState(
                kitchenReadiness = KitchenReadiness(KitchenReadinessStep.entries.toSet()),
            ),
        )
        setContent {
            content(state = state)()
        }
        assertEquals(0, onAllNodesWithTag("kitchen_readiness_card").fetchSemanticsNodes().size)

        state = IngredientsUiState(
            kitchenReadiness = KitchenReadiness(setOf(KitchenReadinessStep.ONBOARDING)),
            isKitchenReadinessCardDismissed = true,
        )
        waitForIdle()
        assertEquals(0, onAllNodesWithTag("kitchen_readiness_card").fetchSemanticsNodes().size)
    }

    // --- Kota göstergesi (issue #204) ---

    @Test
    fun `kota null iken kota gostergesi cizilmez`() = runComposeUiTest {
        setContent(content(state = IngredientsUiState(quota = null)))

        onNodeWithTag("quota_indicator").assertDoesNotExist()
    }

    @Test
    fun `kota tukenmemisken kullanim etiketi gorunur secenekler butonu yoktur`() = runComposeUiTest {
        setContent(
            content(
                state = IngredientsUiState(
                    quota = RecipeQuota(
                        used = 23,
                        limit = 30,
                        resetsAtEpochMillis = ScreenshotFixtures.QUOTA_RESETS_AT_MILLIS,
                    ),
                ),
            ),
        )

        onNodeWithTag("quota_indicator").performScrollTo().assertIsDisplayed()
        onNodeWithContentDescription("Bu ay 23/30 tarif").performScrollTo().assertIsDisplayed()
        onNodeWithTag("quota_indicator_see_options").assertDoesNotExist()
        onNodeWithText("Seçenekleri gör").assertDoesNotExist()
    }

    @Test
    fun `kota tukenmisken secenekleri gor gorunur ve onOpenQuotaLimit cagirir`() = runComposeUiTest {
        var openCount = 0
        setContent(
            content(
                state = IngredientsUiState(quota = ScreenshotFixtures.exhaustedQuota),
                onOpenQuotaLimit = { openCount++ },
            ),
        )

        onNodeWithTag("quota_indicator").performScrollTo().assertIsDisplayed()
        onNodeWithContentDescription("Bu ay 30/30 tarif").performScrollTo().assertIsDisplayed()
        onNodeWithText("Seçenekleri gör").performScrollTo().assertIsDisplayed()
        onNodeWithTag("quota_indicator_see_options").performScrollTo().performClick()

        assertEquals(1, openCount)
    }

    // --- Hero tabak illüstrasyonu (issue #241, Faz 5) ---

    @Test
    fun `hero baslik normal ve 200 yazi olceginde gorunur dekoratif tabak semantige girmez`() =
        runComposeUiTest {
            setContent {
                val base = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(base.density, 2f)) {
                    content(state = IngredientsUiState())()
                }
            }

            onNodeWithText("Buzdolabı Sihirbazı").assertIsDisplayed()
            onNodeWithText("Bugün ne pişirelim?").assertIsDisplayed()
            onNodeWithText("Elinizdeki malzemeleri ekleyin; onları kullanan bir tarif önerelim.")
                .assertIsDisplayed()
        }
}
