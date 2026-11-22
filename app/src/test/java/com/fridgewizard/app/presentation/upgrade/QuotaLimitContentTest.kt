package com.fridgewizard.app.presentation.upgrade

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.accessibility.assertNoViolations
import com.fridgewizard.app.accessibility.auditScreen
import com.fridgewizard.app.domain.model.BillingPeriod
import com.fridgewizard.app.domain.model.RecipeQuota
import com.fridgewizard.app.presentation.adaptive.AdaptiveLayout
import com.fridgewizard.app.presentation.common.formatDayMonth
import com.fridgewizard.app.presentation.common.formatMoneyMicros
import com.fridgewizard.app.presentation.quota.QuotaIndicator
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Kota sınır ve yükseltme ekranının (`QuotaLimitContent`) bileşen ve
 * etik tasarım koruma testleri (issue #204).
 *
 * Fiyatların hiçbir zaman tek başına (yapılan iş + yenilenme çıpası ve
 * bekleme yolu olmadan) gösterilmediğini, katalog yokken para birimi metni
 * çizilmediğini, utandırıcı ikincil buton dili bulunmadığını ve seçim
 * semantiğini doğrular.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuotaLimitContentTest {

    private val trLocale: Locale = Locale.forLanguageTag("tr-TR")

    private fun resetDateText(
        resetsAtEpochMillis: Long = ScreenshotFixtures.QUOTA_RESETS_AT_MILLIS,
    ): String = formatDayMonth(resetsAtEpochMillis, trLocale, TimeZone.getDefault())

    private fun content(
        state: QuotaLimitUiState,
        onAction: (QuotaLimitAction) -> Unit = {},
        onNavigateBack: () -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                QuotaLimitContent(
                    state = state,
                    onAction = onAction,
                    onNavigateBack = onNavigateBack,
                )
            }
        }
    }

    @Test
    fun `ready durumunda baslik cipa planlar bekleme ve politika notu gorunur`() = runComposeUiTest {
        val actions = mutableListOf<QuotaLimitAction>()
        val readyState = ScreenshotFixtures.quotaLimitReady
        val offer = readyState.offer
        val expectedResetDate = resetDateText(readyState.quota.resetsAtEpochMillis)
        val perMonthText = formatMoneyMicros(offer.yearlyPerMonthMicros, offer.currencyCode, trLocale)
        val yearlyTotalText = formatMoneyMicros(offer.yearly.priceAmountMicros, offer.currencyCode, trLocale)
        val perRecipeText = formatMoneyMicros(offer.perRecipeMicros, offer.currencyCode, trLocale)
        val monthlyText = formatMoneyMicros(offer.monthly.priceAmountMicros, offer.currencyCode, trLocale)

        setContent(content(state = readyState, onAction = actions::add))

        onNodeWithTag("quota_limit_title")
            .assertIsDisplayed()
            .assertTextEquals("Bu ayki 30 tarifin hepsini kullandın")

        val anchorNode = onNodeWithTag("quota_limit_anchor_description").assertIsDisplayed()
        val anchorText = anchorNode.fetchSemanticsNode().joinedTexts()
        assertTrue("Çıpa yapılan işi anlatmalı: $anchorText", anchorText.contains("30 tarif yazdık"))
        assertTrue("Çıpa yenilenme tarihini içermeli: $anchorText", anchorText.contains(expectedResetDate))

        // Yıllık kart: aylık eşdeğer, yıllık toplam, tarif başına değer ve "%40 tasarruf" rozeti.
        onNodeWithTag("quota_limit_yearly_card").performScrollTo().assertIsDisplayed()
        onNodeWithText("ayda $perMonthText", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        onNodeWithText("yılda $yearlyTotalText", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        onNodeWithText("sınırsız tarif · tarif başına ~$perRecipeText", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        onNodeWithText("%40 tasarruf", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        // Aylık kart.
        onNodeWithTag("quota_limit_monthly_card").performScrollTo().assertIsDisplayed()
        onNodeWithText("Aylık · $monthlyText", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        // Birincil yükseltme düğmesi, ücretsiz bekleme yolu ve Google Play politika notu.
        onNodeWithTag("quota_limit_subscribe")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Yıllığa geç")
        onNodeWithTag("quota_limit_wait")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("$expectedResetDate tarihini bekleyeceğim")
        onNodeWithTag("quota_limit_play_policy_note")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Abonelik otomatik yenilenir. Google Play'den istediğin zaman iptal edebilirsin.")

        // Fiyat tek başına değil: fiyat metinleri varken çıpa açıklaması ve bekleme yolu da vardır.
        assertTrue(
            "Fiyat metinleri varken çıpa açıklaması da bulunmalı",
            onAllNodes(hasText("ayda $perMonthText"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
        )
        onNodeWithTag("quota_limit_anchor_description").assertExists()
        onNodeWithTag("quota_limit_wait").assertExists()

        onNodeWithTag("quota_limit_subscribe").performScrollTo().performClick()
        assertEquals(listOf(QuotaLimitAction.Subscribe), actions)
    }

    @Test
    fun `tasarruf yuzdesi null iken tasarruf rozeti cizilmez`() = runComposeUiTest {
        val stateWithoutSavings = ScreenshotFixtures.quotaLimitReady.copy(
            offer = ScreenshotFixtures.upgradeOffer.copy(savingsPercent = null),
        )

        setContent(content(state = stateWithoutSavings))

        onNodeWithTag("quota_limit_yearly_card").assertIsDisplayed()
        assertEquals(
            0,
            onAllNodesWithText("tasarruf", substring = true, ignoreCase = true, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .size,
        )
    }

    @Test
    fun `katalog kullanilamadiginda offline ve error durumunda fiyat yok tekrar dene calisir`() {
        val reasonToExpectedMessage = listOf(
            CatalogUnavailableReason.Offline to "İnternet yok; planları gösteremiyoruz.",
            CatalogUnavailableReason.Error to "Planlar şu an yüklenemiyor.",
        )

        reasonToExpectedMessage.forEach { (reason, expectedMessage) ->
            runComposeUiTest {
                val actions = mutableListOf<QuotaLimitAction>()
                val unavailableState = ScreenshotFixtures.quotaLimitUnavailable.copy(reason = reason)
                val expectedResetDate = resetDateText(unavailableState.quota.resetsAtEpochMillis)

                setContent(content(state = unavailableState, onAction = actions::add))

                onNodeWithTag("quota_limit_yearly_card").assertDoesNotExist()
                onNodeWithTag("quota_limit_monthly_card").assertDoesNotExist()
                onNodeWithTag("quota_limit_subscribe").assertDoesNotExist()

                // Para birimi metni hiç çizilmemeli (birleştirilmiş ve ayrık ağaçta taranır).
                val allNodes = collectTreeNodes(onRoot().fetchSemanticsNode()) +
                    collectTreeNodes(onRoot(useUnmergedTree = true).fetchSemanticsNode())
                val currencyHit = allNodes.firstOrNull { node ->
                    val text = node.joinedTextsAndDescriptions()
                    CURRENCY_MARKERS.any { marker -> text.contains(marker) } ||
                        CURRENCY_TL_WORD.containsMatchIn(text)
                }
                assertEquals(
                    "Katalog yokken para birimi metni görünmemeli ($reason): ${currencyHit?.joinedTextsAndDescriptions()}",
                    null,
                    currencyHit,
                )

                onNodeWithTag("quota_limit_anchor_description").assertIsDisplayed()
                onNodeWithTag("quota_limit_unavailable_reason")
                    .assertIsDisplayed()
                    .assertTextEquals(expectedMessage)
                onNodeWithTag("quota_limit_wait")
                    .performScrollTo()
                    .assertIsDisplayed()
                    .assertTextEquals("$expectedResetDate tarihini bekleyeceğim")
                onNodeWithTag("quota_limit_retry")
                    .performScrollTo()
                    .assertIsDisplayed()
                    .assertTextEquals("Tekrar dene")
                    .performClick()

                assertEquals(listOf(QuotaLimitAction.Retry), actions)
            }
        }
    }

    @Test
    fun `billingUnavailable durumunda ozel aciklama gosterilir ve tekrar dene gizlenir`() {
        runComposeUiTest {
            val billingUnavailableState = ScreenshotFixtures.quotaLimitUnavailable.copy(
                reason = CatalogUnavailableReason.BillingUnavailable,
            )
            val expectedResetDate = resetDateText(billingUnavailableState.quota.resetsAtEpochMillis)

            setContent(content(state = billingUnavailableState))

            onNodeWithTag("quota_limit_yearly_card").assertDoesNotExist()
            onNodeWithTag("quota_limit_monthly_card").assertDoesNotExist()
            onNodeWithTag("quota_limit_subscribe").assertDoesNotExist()
            onNodeWithTag("quota_limit_retry").assertDoesNotExist()

            val allNodes = collectTreeNodes(onRoot().fetchSemanticsNode()) +
                collectTreeNodes(onRoot(useUnmergedTree = true).fetchSemanticsNode())
            val currencyHit = allNodes.firstOrNull { node ->
                val text = node.joinedTextsAndDescriptions()
                CURRENCY_MARKERS.any { marker -> text.contains(marker) } ||
                    CURRENCY_TL_WORD.containsMatchIn(text)
            }
            assertNull(
                "Faturalandırma kullanılamazken para birimi metni görünmemeli: ${currencyHit?.joinedTextsAndDescriptions()}",
                currencyHit,
            )

            onNodeWithTag("quota_limit_unavailable_reason")
                .assertIsDisplayed()
                .assertTextEquals("Bu cihazda Google Play faturalandırması kullanılamıyor.")
            onNodeWithTag("quota_limit_wait")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextEquals("$expectedResetDate tarihini bekleyeceğim")
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        runComposeUiTest {
            val billingUnavailableState = ScreenshotFixtures.quotaLimitUnavailable.copy(
                reason = CatalogUnavailableReason.BillingUnavailable,
            )
            setContent(content(state = billingUnavailableState))

            onNodeWithTag("quota_limit_unavailable_reason")
                .assertIsDisplayed()
                .assertTextEquals("Google Play billing is not available on this device.")
            onNodeWithTag("quota_limit_retry").assertDoesNotExist()
        }
    }

    @Test
    fun `genis ekranda icerik okunabilir genislikle sinirlanir ve ortalanir`() = runComposeUiTest {
        RuntimeEnvironment.setQualifiers("tr-rTR-w1280dp-h800dp-xhdpi")
        setContent(content(state = ScreenshotFixtures.quotaLimitReady))

        val cardNode = onNodeWithTag("quota_limit_yearly_card").fetchSemanticsNode()
        val widthDp = cardNode.boundsInRoot.width / density.density
        assertTrue(
            "Geniş ekranda içerik ${AdaptiveLayout.MAX_CONTENT_WIDTH.value}dp sınırını aşmamalı (ölçülen: $widthDp)",
            widthDp <= AdaptiveLayout.MAX_CONTENT_WIDTH.value + 0.5f,
        )
        assertTrue(
            "Geniş ekranda içerik yatayda ortalanmalı (sol=${cardNode.boundsInRoot.left})",
            cardNode.boundsInRoot.left > 0f,
        )
    }

    @Test
    fun `kota gostergesinde metin semantics agacinda yalnizca bir kez gecer`() {
        val partialQuota = RecipeQuota(
            used = 23,
            limit = 30,
            resetsAtEpochMillis = ScreenshotFixtures.QUOTA_RESETS_AT_MILLIS,
        )

        runComposeUiTest {
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        QuotaIndicator(
                            quota = partialQuota,
                            onSeeOptions = {},
                        )
                    }
                }
            }

            val mergedNodes = collectTreeNodes(onRoot().fetchSemanticsNode())
            val matchingNodes = mergedNodes.filter { node ->
                node.joinedTextsAndDescriptions().contains("Bu ay 23/30 tarif")
            }
            assertEquals(
                "TalkBack çift okumasını önlemek için etiket birleştirilmiş ağaçta tek düğümde geçmeli",
                1,
                matchingNodes.size,
            )
            val indicatorNode = matchingNodes.single()
            assertEquals(
                listOf("Bu ay 23/30 tarif"),
                indicatorNode.config.getOrNull(SemanticsProperties.ContentDescription),
            )
            assertNull(indicatorNode.config.getOrNull(SemanticsProperties.Text))
            assertNull(indicatorNode.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo))
        }

        runComposeUiTest {
            var seeOptionsClicks = 0
            setContent {
                FridgeWizardTheme {
                    CompositionLocalProvider(LocalReduceMotion provides true) {
                        QuotaIndicator(
                            quota = ScreenshotFixtures.exhaustedQuota,
                            onSeeOptions = { seeOptionsClicks++ },
                        )
                    }
                }
            }

            val mergedNodes = collectTreeNodes(onRoot().fetchSemanticsNode())
            val matchingNodes = mergedNodes.filter { node ->
                node.joinedTextsAndDescriptions().contains("Bu ay 30/30 tarif")
            }
            assertEquals(
                "Kota doluyken de gösterge metni birleştirilmiş ağaçta tek düğümde geçmeli",
                1,
                matchingNodes.size,
            )
            val indicatorNode = matchingNodes.single()
            assertEquals(
                listOf("Bu ay 30/30 tarif"),
                indicatorNode.config.getOrNull(SemanticsProperties.ContentDescription),
            )
            assertNull(indicatorNode.config.getOrNull(SemanticsProperties.Text))

            onNodeWithTag("quota_indicator_see_options")
                .assertIsDisplayed()
                .performClick()
            assertEquals(1, seeOptionsClicks)
        }

        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(trLocale)
            auditScreen {
                QuotaIndicator(
                    quota = ScreenshotFixtures.exhaustedQuota,
                    onSeeOptions = {},
                )
            }.assertNoViolations("Kota göstergesi")
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `bekleme butonu ve kapat ikonu onNavigateBack cagirir`() = runComposeUiTest {
        var navigateBackCount = 0
        setContent(
            content(
                state = ScreenshotFixtures.quotaLimitReady,
                onNavigateBack = { navigateBackCount++ },
            ),
        )

        onNodeWithTag("quota_limit_wait").performScrollTo().performClick()
        assertEquals(1, navigateBackCount)

        onNodeWithTag("quota_limit_close").performClick()
        assertEquals(2, navigateBackCount)

        onNodeWithContentDescription("Kapat").performClick()
        assertEquals(3, navigateBackCount)
    }

    @Test
    fun `aylik karta tiklama aksiyon gonderir aylik seciliyken buton ve secili durumu degisir`() {
        runComposeUiTest {
            val actions = mutableListOf<QuotaLimitAction>()
            setContent(
                content(
                    state = ScreenshotFixtures.quotaLimitReady.copy(selectedPeriod = BillingPeriod.YEARLY),
                    onAction = actions::add,
                ),
            )

            val yearlyCard = onNodeWithTag("quota_limit_yearly_card").assertIsSelected()
            val monthlyCard = onNodeWithTag("quota_limit_monthly_card").assertIsNotSelected()
            assertTrue(yearlyCard.fetchSemanticsNode().texts().contains("Seçili"))
            assertFalse(monthlyCard.fetchSemanticsNode().texts().contains("Seçili"))

            monthlyCard.performClick()
            assertEquals(listOf(QuotaLimitAction.SelectPlan(BillingPeriod.MONTHLY)), actions)
        }

        runComposeUiTest {
            setContent(
                content(
                    state = ScreenshotFixtures.quotaLimitReady.copy(selectedPeriod = BillingPeriod.MONTHLY),
                ),
            )

            val yearlyCard = onNodeWithTag("quota_limit_yearly_card").assertIsNotSelected()
            val monthlyCard = onNodeWithTag("quota_limit_monthly_card").assertIsSelected()
            assertFalse(yearlyCard.fetchSemanticsNode().texts().contains("Seçili"))
            assertTrue(monthlyCard.fetchSemanticsNode().texts().contains("Seçili"))

            onNodeWithTag("quota_limit_subscribe")
                .performScrollTo()
                .assertTextEquals("Aylığa geç")
        }
    }

    @Test
    fun `isSignedIn false iken girissiz notu gorunur true iken cizilmez`() {
        runComposeUiTest {
            setContent(content(state = ScreenshotFixtures.quotaLimitReady.copy(isSignedIn = false)))

            onNodeWithTag("quota_limit_signed_out_note")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextEquals("Giriş yaparsan kotan cihaza değil hesabına bağlanır.")
        }

        runComposeUiTest {
            setContent(content(state = ScreenshotFixtures.quotaLimitReady.copy(isSignedIn = true)))

            onNodeWithTag("quota_limit_signed_out_note").assertDoesNotExist()
            onNodeWithText("Giriş yaparsan", substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun `giris kapaliyken girissiz notu cizilmez giris acikken cizilir`() {
        runComposeUiTest {
            setContent(
                content(
                    state = ScreenshotFixtures.quotaLimitReady.copy(
                        isSignedIn = false,
                        isSignInAvailable = false,
                    ),
                ),
            )

            onNodeWithTag("quota_limit_signed_out_note").assertDoesNotExist()
            onNodeWithText("Giriş yaparsan", substring = true).assertDoesNotExist()
        }

        runComposeUiTest {
            setContent(
                content(
                    state = ScreenshotFixtures.quotaLimitReady.copy(
                        isSignedIn = false,
                        isSignInAvailable = true,
                    ),
                ),
            )

            onNodeWithTag("quota_limit_signed_out_note")
                .performScrollTo()
                .assertIsDisplayed()
        }
    }

    @Test
    fun `Hidden durumunda hicbir sey cizilmez`() = runComposeUiTest {
        setContent(content(state = QuotaLimitUiState.Hidden))

        assertTrue(onRoot().fetchSemanticsNode().children.isEmpty())
        onNodeWithTag("quota_limit_close").assertDoesNotExist()
        onNodeWithTag("quota_limit_title").assertDoesNotExist()
        onNodeWithTag("quota_limit_anchor_description").assertDoesNotExist()
        onNodeWithTag("quota_limit_loading").assertDoesNotExist()
        onNodeWithTag("quota_limit_subscribe").assertDoesNotExist()
        onNodeWithTag("quota_limit_retry").assertDoesNotExist()
        onNodeWithTag("quota_limit_wait").assertDoesNotExist()
    }

    @Test
    fun `utandirici dil yasagi bekleme butonu net tarihle gosterilir`() {
        listOf(
            ScreenshotFixtures.quotaLimitReady,
            ScreenshotFixtures.quotaLimitUnavailable,
        ).forEach { state ->
            runComposeUiTest {
                val expectedResetDate = resetDateText()
                setContent(content(state = state))

                onNodeWithTag("quota_limit_wait")
                    .performScrollTo()
                    .assertTextEquals("$expectedResetDate tarihini bekleyeceğim")

                // Ne etkileşimli düğmelerde ne de ağaçtaki herhangi bir düğümde utandırıcı
                // ("hayır", "istemiyorum", "vazgeç") ifade yer almamalı.
                val clickables = onAllNodes(hasClickAction()).fetchSemanticsNodes()
                clickables.forEach { clickable ->
                    val label = clickable.joinedTextsAndDescriptions().lowercase(trLocale)
                    SHAMING_WORDS.forEach { forbidden ->
                        assertFalse(
                            "Tıklanabilir düğmede utandırıcı ifade ($forbidden) olmamalı: $label",
                            label.contains(forbidden),
                        )
                    }
                }

                val allNodes = collectTreeNodes(onRoot().fetchSemanticsNode()) +
                    collectTreeNodes(onRoot(useUnmergedTree = true).fetchSemanticsNode())
                allNodes.forEach { node ->
                    val text = node.joinedTextsAndDescriptions().lowercase(trLocale)
                    SHAMING_WORDS.forEach { forbidden ->
                        assertFalse(
                            "Ekranda utandırıcı ifade ($forbidden) olmamalı: $text",
                            text.contains(forbidden),
                        )
                    }
                }
            }
        }
    }

    private companion object {
        val CURRENCY_MARKERS = listOf("₺", "TRY", "$", "€")
        val CURRENCY_TL_WORD = Regex("""\bTL\b""")
        val SHAMING_WORDS = listOf("hayır", "istemiyorum", "vazgeç")

        fun collectTreeNodes(root: SemanticsNode): List<SemanticsNode> {
            val out = mutableListOf<SemanticsNode>()
            fun visit(node: SemanticsNode) {
                out += node
                node.children.forEach(::visit)
            }
            visit(root)
            return out
        }

        fun SemanticsNode.texts(): List<String> =
            config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

        fun SemanticsNode.joinedTexts(): String = texts().joinToString(" ")

        fun SemanticsNode.joinedTextsAndDescriptions(): String {
            val descriptions = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            return (descriptions + texts()).joinToString(" ")
        }
    }
}
