package com.fridgewizard.app.presentation.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.model.DietTags
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.app.domain.model.RecipeQuota
import com.fridgewizard.app.screenshot.ScreenshotFixtures
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Ayarlar ekranının **etkileşim** testleri (issue #28).
 *
 * Buradaki asıl risk çizim değil **sıra**: "Tüm verilerimi sil" geri alınamaz
 * bir işlemdir ve düğmeye dokunmak silmeyi başlatmamalı, yalnız onay
 * diyaloğunu açmalıdır. Görsel kapı düğmeyi görür, dokunuşun neyi tetiklediğini
 * görmez — kaza ile silme tam olarak bu boşluktan geçer (issue #18).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
class SettingsContentTest {

    private fun content(
        state: SettingsUiState,
        onAction: (SettingsAction) -> Unit = {},
        onOpenPrivacyPolicy: (String) -> Unit = {},
        onNavigateToAccount: () -> Unit = {},
        onOpenQuotaLimit: () -> Unit = {},
    ): @Composable () -> Unit = {
        FridgeWizardTheme {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                SettingsContent(
                    state = state,
                    onAction = onAction,
                    onNavigateToOnboarding = {},
                    onNavigateToOssLicenses = {},
                    onOpenPrivacyPolicy = onOpenPrivacyPolicy,
                    onNavigateToAisleSettings = {},
                    onNavigateToAccount = onNavigateToAccount,
                    onOpenQuotaLimit = onOpenQuotaLimit,
                )
            }
        }
    }

    private fun loaded(
        dietTags: Set<String> = emptySet(),
        allergenDraft: String = "",
        isAllergenLimitReached: Boolean = false,
        isClearDataDialogVisible: Boolean = false,
        isClearingData: Boolean = false,
    ) = SettingsUiState(
        isLoading = false,
        dietTags = dietTags,
        allergenDraft = allergenDraft,
        isAllergenLimitReached = isAllergenLimitReached,
        isClearDataDialogVisible = isClearDataDialogVisible,
        isClearingData = isClearingData,
    )

    // ── Tercihler ───────────────────────────────────────────────────────────

    @Test
    fun `dil secimi aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<SettingsAction>()
        setContent(content(loaded(), actions::add))

        onNodeWithTag("language_option_turkish").performScrollTo().performClick()

        assertEquals(
            listOf(SettingsAction.SetPreferredLanguage(RecipeLanguage.TURKISH)),
            actions,
        )
    }

    @Test
    fun `tema secimi aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<SettingsAction>()
        setContent(content(loaded(), actions::add))

        onNodeWithTag("theme_option_dark").performScrollTo().performClick()

        assertEquals(listOf(SettingsAction.SetThemeMode(ThemeMode.DARK)), actions)
    }

    /**
     * Yükleme sırasında hiçbir tema seçeneği işaretli görünmez: kullanıcı
     * henüz okunmamış bir tercihi seçilmiş sanmamalı (dil seçicideki kuralın
     * aynısı).
     */
    @Test
    fun `yukleme sirasinda sistem secenegi isaretli degil`() = runComposeUiTest {
        setContent(content(SettingsUiState(isLoading = true)))

        onNodeWithTag("theme_option_system").performScrollTo().assertIsNotSelected()
    }

    @Test
    fun `secili tema isaretli gorunur`() = runComposeUiTest {
        setContent(content(loaded().copy(themeMode = ThemeMode.LIGHT)))

        onNodeWithTag("theme_option_light").performScrollTo().assertIsSelected()
        onNodeWithTag("theme_option_dark").performScrollTo().assertIsNotSelected()
    }

    // ── Öğrenilen alışveriş sırası (issue #155) ─────────────────────────────

    @Test
    fun `ogrenme anahtari aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<SettingsAction>()
        setContent(content(loaded(), actions::add))

        onNodeWithTag("aisle_learning_switch").performScrollTo().performClick()

        assertEquals(listOf(SettingsAction.SetAisleOrderLearning(true)), actions)
    }

    /**
     * Sıfırlama düğmesi yalnız öğrenme **açıkken** çizilir: kapalıyken
     * silinecek bir şey yok ve düğme var olmayan bir durumu ima ederdi.
     */
    @Test
    fun `ogrenme kapaliyken sifirlama dugmesi cizilmez`() = runComposeUiTest {
        setContent(content(loaded()))

        onNodeWithTag("aisle_learning_reset_button").assertDoesNotExist()
    }

    @Test
    fun `ogrenme acikken sifirlama aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<SettingsAction>()
        setContent(content(loaded().copy(isAisleOrderLearningEnabled = true), actions::add))

        onNodeWithTag("aisle_learning_reset_button").performScrollTo().performClick()

        assertEquals(listOf(SettingsAction.ResetAisleOrderLearning), actions)
    }

    @Test
    fun `diyet etiketi dokunusu toggle aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<SettingsAction>()
        val tag = DietTags.POPULAR.first()
        setContent(content(loaded(), actions::add))

        onNodeWithTag("diet_tag_$tag").performScrollTo().performClick()

        assertEquals(listOf(SettingsAction.ToggleDietTag(tag)), actions)
    }

    /**
     * Alerjen ekleme iki aşamalıdır: yazmak taslağı günceller, düğme onu
     * listeye alır. Tek aşamalı olsaydı her tuş vuruşu bir alerjen eklerdi.
     */
    @Test
    fun `alerjen ekleme dugmesi ayri bir aksiyon verir`() = runComposeUiTest {
        val actions = mutableListOf<SettingsAction>()
        setContent(content(loaded(allergenDraft = "fındık"), actions::add))

        onNodeWithTag("allergen_add_button").performScrollTo().performClick()

        assertEquals(listOf(SettingsAction.AddAllergen), actions)
    }

    @Test
    fun `alerjen yazmak taslak aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<SettingsAction>()
        setContent(content(loaded(), actions::add))

        onNodeWithTag("allergen_input").performScrollTo().performTextInput("süt")

        assertEquals(listOf(SettingsAction.UpdateAllergenDraft("süt")), actions)
    }

    @Test
    fun `alerjen siniri dolunca uyari gorunur`() = runComposeUiTest {
        setContent(content(loaded(isAllergenLimitReached = true)))

        onNodeWithTag("allergen_limit_text").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `alerjen notu TR ve EN dillerinde kesin garanti vermeden siniri anlatir`() {
        runComposeUiTest {
            setContent(content(loaded()))
            onNodeWithText("kesin garanti değildir", substring = true)
                .performScrollTo()
                .assertIsDisplayed()
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        runComposeUiTest {
            setContent(content(loaded()))
            onNodeWithText("not a guarantee", substring = true)
                .performScrollTo()
                .assertIsDisplayed()
        }
    }

    // ── Geri alınamaz işlem: tüm verileri sil ───────────────────────────────

    /**
     * Silme düğmesi **silmez**, yalnız onay ister. Bu testin düşmesi, kaza ile
     * kalıcı veri kaybı demektir.
     */
    @Test
    fun `sil dugmesi dogrudan silmez once onay ister`() = runComposeUiTest {
        val actions = mutableListOf<SettingsAction>()
        setContent(content(loaded(), actions::add))

        onNodeWithTag("delete_all_data_button").performScrollTo().performClick()

        assertEquals(listOf(SettingsAction.RequestClearAllData), actions)
    }

    /** Diyalog kapalıyken onay düğmesi hiç bestelenmez. */
    @Test
    fun `diyalog kapaliyken onay dugmesi cizilmez`() = runComposeUiTest {
        setContent(content(loaded()))

        onNodeWithTag("delete_all_data_dialog").assertDoesNotExist()
        onNodeWithTag("delete_all_data_confirm").assertDoesNotExist()
    }

    @Test
    fun `diyalogda onaylamak silme aksiyonu verir`() = runComposeUiTest {
        val actions = mutableListOf<SettingsAction>()
        setContent(content(loaded(isClearDataDialogVisible = true), actions::add))

        onNodeWithTag("delete_all_data_dialog").assertIsDisplayed()
        onNodeWithTag("delete_all_data_confirm").performClick()

        assertEquals(listOf(SettingsAction.ConfirmClearAllData), actions)
    }

    // ── Gizlilik politikası bağlantısı (issue #9) ───────────────────────────

    /**
     * Adres yapılandırılmadan satır **çizilmemeli**. Play politikayı herkese
     * açık bir URL'de şart koşuyor; o adres gelmeden konacak bir bağlantı
     * kullanıcıyı hiçbir yere götürmez ve "gizlilik" başlığı altında kırık bir
     * bağlantı, hiç bağlantı olmamasından kötüdür.
     */
    @Test
    fun `adres yapilandirilmamisken politika satiri cizilmez`() = runComposeUiTest {
        setContent(content(loaded().copy(privacyPolicyUrl = null)))

        assertEquals(0, onAllNodesWithTag("privacy_policy_button").fetchSemanticsNodes().size)
    }

    @Test
    fun `adres varken politika satiri cizilir ve adresi iletir`() = runComposeUiTest {
        val opened = mutableListOf<String>()
        setContent(
            content(
                state = loaded().copy(privacyPolicyUrl = POLICY_URL),
                onOpenPrivacyPolicy = { opened += it },
            ),
        )

        onNodeWithTag("privacy_policy_button").performScrollTo().performClick()

        assertEquals(listOf(POLICY_URL), opened)
    }

    // ── Hazırlık kartını geri getir (issue #200) ───────────────────────────

    @Test
    fun `hazirlik kartini geri getir bayragi kapaliyken buton cizilmez`() = runComposeUiTest {
        setContent(content(loaded()))

        assertEquals(0, onAllNodesWithTag("restore_readiness_card_button").fetchSemanticsNodes().size)
    }

    @Test
    fun `hazirlik kartini geri getir bayragi acikken buton gorunur ve aksiyon verir`() {
        runComposeUiTest {
            val actions = mutableListOf<SettingsAction>()
            setContent(
                content(
                    state = loaded().copy(isRestoreKitchenReadinessVisible = true),
                    onAction = actions::add,
                ),
            )

            onNodeWithText("Hazırlık kartını geri getir").performScrollTo().assertIsDisplayed()
            onNodeWithTag("restore_readiness_card_button").performScrollTo().performClick()

            assertEquals(listOf(SettingsAction.RestoreKitchenReadinessCard), actions)
        }

        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h891dp-xhdpi")
        runComposeUiTest {
            setContent(
                content(
                    state = loaded().copy(isRestoreKitchenReadinessVisible = true),
                ),
            )
            onNodeWithText("Bring back the readiness card").performScrollTo().assertIsDisplayed()
        }
    }

    // ── Kota göstergesi (issue #204) ────────────────────────────────────────

    @Test
    fun `kota null iken kota gostergesi cizilmez`() = runComposeUiTest {
        setContent(content(loaded().copy(quota = null)))

        onNodeWithTag("quota_indicator").assertDoesNotExist()
    }

    @Test
    fun `kota tukenmemisken kullanim etiketi gorunur secenekler butonu yoktur`() = runComposeUiTest {
        setContent(
            content(
                loaded().copy(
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
                state = loaded().copy(quota = ScreenshotFixtures.exhaustedQuota),
                onOpenQuotaLimit = { openCount++ },
            ),
        )

        onNodeWithTag("quota_indicator").performScrollTo().assertIsDisplayed()
        onNodeWithContentDescription("Bu ay 30/30 tarif").performScrollTo().assertIsDisplayed()
        onNodeWithText("Seçenekleri gör").performScrollTo().assertIsDisplayed()
        onNodeWithTag("quota_indicator_see_options").performScrollTo().performClick()

        assertEquals(1, openCount)
    }

    // ── Hesap bölümü görünürlüğü (issue #230) ──────────────────────────────

    /**
     * Giriş bu derlemede kapalıyken (`-PsignInEnabled=false` veya debug) ve
     * kayıtlı bir oturum yokken Hesap bölümü çizilmez; kullanıcı "bu derlemede
     * kullanılamıyor" ölü ekranına götürülmez, yerel veri silme erişilebilir kalır.
     */
    @Test
    fun `giris kapali ve oturum yokken hesap bolumu cizilmez`() = runComposeUiTest {
        setContent(content(loaded().copy(isSignInAvailable = false, accountEmail = null)))

        onNodeWithTag("open_account_button").assertDoesNotExist()
        onNodeWithTag("settings_account_status").assertDoesNotExist()
        onNodeWithTag("delete_all_data_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `giris acikken hesap bolumu cizilir ve hesap ekranini acar`() = runComposeUiTest {
        var opened = 0
        setContent(
            content(
                state = loaded().copy(isSignInAvailable = true),
                onNavigateToAccount = { opened++ },
            ),
        )

        onNodeWithTag("settings_account_status").performScrollTo().assertIsDisplayed()
        onNodeWithTag("open_account_button").performScrollTo().performClick()

        assertEquals(1, opened)
    }

    @Test
    fun `giris kapaliyken mevcut oturum varsa hesap bolumu gorunur kalir`() = runComposeUiTest {
        setContent(
            content(
                loaded().copy(
                    isSignInAvailable = false,
                    accountEmail = "ornek@gmail.com",
                ),
            ),
        )

        onNodeWithTag("settings_account_status").performScrollTo().assertIsDisplayed()
        onNodeWithTag("open_account_button").performScrollTo().assertIsDisplayed()
    }

    private companion object {
        const val POLICY_URL = "https://buzdolabisihirbazi.example/gizlilik"
    }
}
