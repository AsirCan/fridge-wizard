package com.fridgewizard.app.accessibility

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.domain.model.BillingPeriod
import com.fridgewizard.app.presentation.common.RecipeContent
import com.fridgewizard.app.presentation.recipes.UnsavedRecipeNoticeBanner
import com.fridgewizard.app.presentation.saved.CloudBackupFramingSheetBody
import com.fridgewizard.app.presentation.saved.CloudBackupSummary
import com.fridgewizard.app.presentation.saved.HistoryCard
import com.fridgewizard.app.presentation.upgrade.QuotaLimitAction
import com.fridgewizard.app.presentation.upgrade.QuotaLimitContent
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Bilgi yalnız renkle verilmez" kapısı (issue #15, ADR-0013).
 *
 * ## Denetlenen yer
 *
 * Depoda rengin **durum taşıdığı** tek yer tarif ekranının malzeme
 * bölümleridir: elde olan malzemeler `primary`, eksik olanlar `secondary`
 * renkli bir madde işaretiyle çiziliyor (`RecipeContent.IngredientSection`).
 * İşaretin kendisi 8dp'lik boş bir `Box` — hiçbir semantiği yok ve
 * olmamalı da: TalkBack'e "yeşil daire" diye okunması kimseye bir şey
 * anlatmazdı.
 *
 * Ayrımı taşıyan şey **bölüm başlığı**: "Elinizdeki malzemeler" ve "Eksik
 * malzemeler". Yani bilgi renkte değil metinde; renk onu yalnız pekiştiriyor.
 * Bu kapı tam olarak bunu sabitler.
 *
 * ## Neden okuma sırası üzerinden ölçülüyor
 *
 * Başlığın ekranda **bulunması** yetmez; malzemenin hangi başlığa ait olduğu
 * ekran okuyucuya yalnız **sıradan** belli olur. Başlık kendi malzemelerinden
 * sonra okunsaydı metin yine orada olurdu ama kullanıcı "Kekik"i eldekilerden
 * sayardı. Ölçüt bu yüzden konum değil sıra: her malzeme, kendi başlığıyla bir
 * sonraki başlık arasında okunmalı.
 *
 * Sıra [accessibilityTraversalOrder] ile hesaplanır — Compose'un coğrafi
 * sıralamasının yeniden üretimi; gerekçesi [TraversalOrderTest]'te.
 *
 * ## Kapsamadığı
 *
 * Rengin kontrast oranı burada ölçülmez; o `ThemeColorSchemeTest`'in işi.
 * Renk körü bir kullanıcının iki madde işaretini ayırt edip edemediği de
 * ölçülmez — kapının iddiası zaten bunun **gerekmediği**: ayrım metinde.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h1600dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ColorIsNotTheOnlySignalTest {

    @Test
    fun ingredientSectionsAreDistinguishableWithoutColour() {
        val order = recipeTraversalOrder().map { it.accessibleName() }

        val usedHeader = order.indexOfFirst { it.startsWith(USED_HEADER) }
        val missingHeader = order.indexOfFirst { it.startsWith(MISSING_HEADER) }

        assertTrue(
            "Bölüm başlıkları okunan sırada bulunamadı — sırada bunlar var: $order",
            usedHeader >= 0 && missingHeader >= 0,
        )
        assertTrue(
            "\"$USED_HEADER\" başlığı \"$MISSING_HEADER\" başlığından sonra okunuyor " +
                "($usedHeader > $missingHeader); bölümler yer değiştirmiş",
            usedHeader < missingHeader,
        )

        val problems = mutableListOf<String>()

        ScreenshotFixtures.recipe.usedIngredients.forEach { ingredient ->
            val at = order.indexOfFirst { it.startsWith(ingredient.name) }
            if (at !in (usedHeader + 1) until missingHeader) {
                problems += "\"${ingredient.name}\" eldekiler bölümünde okunmuyor " +
                    "(sıra $at; bölüm aralığı ${usedHeader + 1}–${missingHeader - 1})"
            }
        }

        ScreenshotFixtures.recipe.missingIngredients.forEach { ingredient ->
            val at = order.indexOfFirst { it.startsWith(ingredient.name) }
            if (at <= missingHeader) {
                problems += "\"${ingredient.name}\" eksikler başlığından önce okunuyor " +
                    "(sıra $at; başlık $missingHeader)"
            }
        }

        assertTrue(
            buildString {
                appendLine(
                    "Eldeki/eksik ayrımı ekran okuyucuya ulaşmıyor (issue #15, ADR-0013). " +
                        "Ayrımı madde işaretinin rengi değil, bölüm başlığı ve okuma " +
                        "sırası taşımalı:",
                )
                problems.forEach { appendLine("  $it") }
            },
            problems.isEmpty(),
        )
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun lossAversionWarningsConveyStateWithTextNotOnlyColor() = runComposeUiTest {
        val sampleHistory = ScreenshotFixtures.history.first()
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    Column {
                        UnsavedRecipeNoticeBanner(
                            isSaving = false,
                            onSave = {},
                            onDismiss = {},
                        )
                        HistoryCard(
                            entry = sampleHistory,
                            remainingGenerations = 2,
                            onClick = {},
                        )
                        CloudBackupFramingSheetBody(
                            summary = CloudBackupSummary(
                                savedRecipeCount = 14,
                                pantryItemCount = 23,
                                shoppingItemCount = 9,
                            ),
                            onBackup = {},
                            onDismiss = {},
                        )
                    }
                }
            }
        }

        val noticeText = onNodeWithTag("unsaved_recipe_notice")
            .fetchSemanticsNode()
            .collectAccessibleText()
        assertTrue(
            "Kayıtsız tarif şeridi bilgiyi metinle taşımalı: $noticeText",
            noticeText.contains("kaydedilmedi", ignoreCase = true) &&
                noticeText.contains("silinir", ignoreCase = true),
        )

        val badgeDescription = onNodeWithTag(
            "history_expiry_badge_${sampleHistory.recipe.id}",
            useUnmergedTree = true,
        ).fetchSemanticsNode().accessibleName()
        assertTrue(
            "Geçmiş rozeti kalan üretimi açık metinle duyurmalı: $badgeDescription",
            badgeDescription.contains("2") &&
                badgeDescription.contains("üretim", ignoreCase = true) &&
                badgeDescription.contains("silinecek", ignoreCase = true),
        )

        val backupBody = onNodeWithTag("cloud_backup_body")
            .fetchSemanticsNode()
            .accessibleName()
        assertTrue(
            "Yedekleme çerçevesi sayıları metinle taşımalı: $backupBody",
            backupBody.contains("14") &&
                backupBody.contains("23") &&
                backupBody.contains("9"),
        )
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun quotaPlanSelectionConveysStateWithTextNotOnlyColor() =
        androidx.compose.ui.test.v2.runComposeUiTest {
        var selectedPeriod by mutableStateOf(BillingPeriod.YEARLY)
        setContent {
            FridgeWizardTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    QuotaLimitContent(
                        state = ScreenshotFixtures.quotaLimitReady.copy(selectedPeriod = selectedPeriod),
                        onAction = { action ->
                            if (action is QuotaLimitAction.SelectPlan) {
                                selectedPeriod = action.period
                            }
                        },
                        onNavigateBack = {},
                    )
                }
            }
        }

        // Baskın yıllık kart rengin yanında metinle de ayrışmalı ("Seçili" + tasarruf rozeti).
        val yearlyInitial = onNodeWithTag("quota_limit_yearly_card")
            .fetchSemanticsNode()
            .collectAccessibleText()
        val monthlyInitial = onNodeWithTag("quota_limit_monthly_card")
            .fetchSemanticsNode()
            .collectAccessibleText()
        assertTrue(
            "Yıllık kart seçiliyken Seçili ve tasarruf rozeti metinlerini taşımalı: $yearlyInitial",
            yearlyInitial.contains("Seçili") && yearlyInitial.contains("%40 tasarruf"),
        )
        assertTrue(
            "Aylık kart seçili değilken Seçili metni taşımamalı: $monthlyInitial",
            !monthlyInitial.contains("Seçili"),
        )

        // Seçim aylığa geçince "Seçili" metni aylık karta taşınır.
        onNodeWithTag("quota_limit_monthly_card").performClick()
        waitForIdle()

        val yearlyAfter = onNodeWithTag("quota_limit_yearly_card")
            .fetchSemanticsNode()
            .collectAccessibleText()
        val monthlyAfter = onNodeWithTag("quota_limit_monthly_card")
            .fetchSemanticsNode()
            .collectAccessibleText()
        assertTrue(
            "Seçim aylığa geçince Seçili metni aylık karta taşınmalı: $monthlyAfter",
            monthlyAfter.contains("Seçili"),
        )
        assertTrue(
            "Seçim aylığa geçince yıllık kart Seçili metnini bırakmalı: $yearlyAfter",
            !yearlyAfter.contains("Seçili") && yearlyAfter.contains("%40 tasarruf"),
        )
    }

    @OptIn(ExperimentalTestApi::class)
    private fun recipeTraversalOrder(): List<SemanticsNode> {
        var order: List<SemanticsNode> = emptyList()
        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        RecipeContent(recipe = ScreenshotFixtures.recipe)
                    }
                }
            }
            order = onRoot().fetchSemanticsNode().accessibilityTraversalOrder()
        }
        return order
    }

    private companion object {
        // `values-tr` karşılıkları; kapı `qualifiers` ile Türkçe koşuyor.
        const val USED_HEADER = "Elinizdeki malzemeler"
        const val MISSING_HEADER = "Eksik malzemeler"
    }
}

private fun SemanticsNode.accessibleName(): String {
    val descriptions = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    val texts = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    return (descriptions + texts).joinToString(" ").trim()
}

private fun SemanticsNode.collectAccessibleText(): String {
    val self = accessibleName()
    val descendants = children.map { it.collectAccessibleText() }
    return (listOf(self) + descendants).filter { it.isNotBlank() }.joinToString(" ")
}
