package com.fridgewizard.app.presentation.recipes

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.R
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Tarif yükleme aşamalarının TalkBack semantik doğrulaması (issue #201 takibi).
 *
 * `ScreenA11yTest` dış düğümlerdeki ad/boyut ihlallerini denetler; burada ise
 * aşama listesindeki her satırın kendi `StateDescription` ve `LiveRegion`
 * bilgisini kaybetmeden ayrı birleşik düğümler olarak sunulduğu doğrulanır.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecipeLoadingAccessibilityTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun loadingContent(state: RecipesUiState): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                RecipeLoadingContent(state = state, onCancel = {})
            }
        }
    }

    private fun ComposeUiTest.assertStageStatusCounts(
        doneCount: Int,
        activeCount: Int,
        pendingCount: Int,
    ) {
        val expectedCounts = listOf(
            R.string.recipe_loading_state_done to doneCount,
            R.string.recipe_loading_state_active to activeCount,
            R.string.recipe_loading_state_pending to pendingCount,
        )
        expectedCounts.forEach { (stringRes, count) ->
            onAllNodes(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    context.getString(stringRes),
                ),
            ).assertCountEquals(count)
        }
    }

    @Test
    fun `uc farkli durumdaki yukleme asamalari ayri semantik dugumlerde korunur`() =
        runComposeUiTest {
            val state = RecipesUiState(
                isLoading = true,
                loadingInput = LoadingInputSummary(
                    ingredientCount = 7,
                    allergens = listOf("fındık"),
                    cuisine = "turkish",
                ),
                loadingPhase = LoadingPhase.RequestSent,
            )

            setContent(loadingContent(state))

            val doneText = context.getString(R.string.recipe_loading_state_done)
            val activeText = context.getString(R.string.recipe_loading_state_active)
            val pendingText = context.getString(R.string.recipe_loading_state_pending)

            // Üç durum (Tamamlandı / Sürüyor / Bekliyor) dış sütunda çakışmadan ayrı ayrı bulunur.
            assertStageStatusCounts(doneCount = 3, activeCount = 1, pendingCount = 1)

            // Her aşamanın adı ve kendi durumu aynı birleşik satır düğümünde okunur.
            val expectedStages = listOf(
                context.resources.getQuantityString(R.plurals.recipe_loading_stage_ingredients, 7, 7) to doneText,
                context.getString(R.string.recipe_loading_stage_allergens, "fındık") to doneText,
                context.getString(
                    R.string.recipe_loading_stage_cuisine,
                    context.getString(R.string.cuisine_turkish),
                ) to doneText,
                context.getString(R.string.recipe_loading_stage_writing) to activeText,
                context.getString(R.string.recipe_loading_stage_final_check) to pendingText,
            )
            expectedStages.forEach { (label, expectedStatus) ->
                onNode(
                    hasText(label) and
                        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expectedStatus) and
                        SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
                ).assertExists()
            }
            onAllNodes(
                SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
            ).assertCountEquals(expectedStages.size)

            // Dış kapsayıcı çocukları birleştirmez ve liveRegion taşımaz; canlı bölge her satır düğümündedir.
            val containerNode = onNodeWithTag("recipe_loading_stages").fetchSemanticsNode()
            assertFalse(containerNode.config.isMergingSemanticsOfDescendants)
            assertNull(containerNode.config.getOrNull(SemanticsProperties.LiveRegion))
            assertNull(containerNode.config.getOrNull(SemanticsProperties.StateDescription))
            assertNull(containerNode.config.getOrNull(SemanticsProperties.Text))
            assertEquals(expectedStages.size, containerNode.children.size)
            containerNode.children.forEach { stageNode ->
                assertTrue(stageNode.config.isMergingSemanticsOfDescendants)
                assertEquals(
                    LiveRegionMode.Polite,
                    stageNode.config.getOrNull(SemanticsProperties.LiveRegion),
                )
            }
        }

    @Test
    fun `faz ilerleyince her satirin durum aciklamasi ayri ayri guncellenir`() =
        runComposeUiTest {
            var phase by mutableStateOf(LoadingPhase.Preparing)
            val input = LoadingInputSummary(
                ingredientCount = 7,
                allergens = listOf("fındık"),
                cuisine = "turkish",
            )

            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        RecipeLoadingContent(
                            state = RecipesUiState(
                                isLoading = true,
                                loadingInput = input,
                                loadingPhase = phase,
                            ),
                            onCancel = {},
                        )
                    }
                }
            }

            assertStageStatusCounts(doneCount = 0, activeCount = 1, pendingCount = 4)

            phase = LoadingPhase.RequestSent
            waitForIdle()

            assertStageStatusCounts(doneCount = 3, activeCount = 1, pendingCount = 1)
            onNode(
                hasText(context.getString(R.string.recipe_loading_stage_writing)) and
                    SemanticsMatcher.expectValue(
                        SemanticsProperties.StateDescription,
                        context.getString(R.string.recipe_loading_state_active),
                    ) and
                    SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
            ).assertExists()
            onNode(
                hasText(context.getString(R.string.recipe_loading_stage_final_check)) and
                    SemanticsMatcher.expectValue(
                        SemanticsProperties.StateDescription,
                        context.getString(R.string.recipe_loading_state_pending),
                    ) and
                    SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
            ).assertExists()
        }
}
