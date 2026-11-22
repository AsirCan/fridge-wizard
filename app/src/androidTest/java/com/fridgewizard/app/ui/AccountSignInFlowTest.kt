package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.BuildConfig
import com.fridgewizard.app.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Ayarlar → Hesap giriş kapısının gerçek cihazda doğrulanması (issue #103, #230).
 *
 * Google ile girişin kapalı olduğu derlemelerde (varsayılan debug
 * `AUTH_MODE=shared-key` ve `-PsignInEnabled=false` release) Ayarlar ekranı
 * kullanıcıyı "bu derlemede kullanılamıyor" ölü ekranına götürmemek için
 * Hesap bölümünü gizler; yerel veri silme Ayarlar'da erişilebilir kalır.
 *
 * Yerel geliştirici derlemesinde giriş açıksa (`GOOGLE_WEB_CLIENT_ID` dolu ve
 * `AUTH_MODE != "shared-key"` ya da `GOOGLE_SIGN_IN_DEV_OVERRIDE = true`),
 * Ayarlar'dan gerçek `AccountScreen` akışı ve geri dönüşü doğrulanır. Test
 * giriş yapmayı denemez: emülatörde Google hesabı olup olmamasına bağlı bir
 * sonuç kırılgan olurdu.
 *
 * `Device Tests` nightly'dir ve **merge'i bloklamaz** (CLAUDE.md §3); koşu
 * sonucu elle kontrol edilmelidir.
 */
@RunWith(AndroidJUnit4::class)
class AccountSignInFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    /** `AppModule.provideGoogleSignInAvailability` ile aynı derleme zamanı koşulu. */
    private val isSignInAvailableInBuild: Boolean
        get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank() &&
            (BuildConfig.AUTH_MODE != AUTH_MODE_SHARED_KEY || BuildConfig.GOOGLE_SIGN_IN_DEV_OVERRIDE)

    @Before
    fun openSettings() {
        // Tanıtım ya da ana ekran belirene kadar bekle; aksi halde test tanıtım
        // görünmeden ana ekranı aramaya başlardı (MainActivityTest ile aynı desen).
        composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
            isDisplayed("onboarding_skip_button") || isDisplayed("continue_button")
        }
        if (isDisplayed("onboarding_skip_button")) {
            composeRule.onNodeWithTag("onboarding_skip_button").performClick()
            composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) { isDisplayed("continue_button") }
        }

        composeRule.onNodeWithTag("nav_settings_button").performClick()
        composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) { isDisplayed("language_option_device") }
        composeRule.waitForIdle()
    }

    /**
     * Giriş kapalı derlemede Ayarlar Hesap bölümünü gizler (issue #230);
     * giriş açık geliştirici derlemesinde ise Hesap ekranını açıp geri döner.
     */
    @Test
    fun ayarlarHesapGirisiDerlemeUygunlugunaUyar() {
        if (!isSignInAvailableInBuild) {
            composeRule.onNodeWithTag("open_account_button").assertDoesNotExist()
            composeRule.onNodeWithTag("settings_account_status").assertDoesNotExist()
            return
        }

        composeRule.onNodeWithTag("open_account_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) { isDisplayed("account_optional_note") }

        // Konumlandırma koşulsuz görünmeli: kullanıcı bu ekranı bir kapı
        // sanmamalı (ADR-0021 Karar 1).
        composeRule.onNodeWithTag("account_optional_note").assertIsDisplayed()
        composeRule.onNodeWithTag("back_button").assertIsDisplayed()

        // Çıkış notu yalnız giriş yapılmışken çıkış düğmesiyle birlikte var olur (#106).
        val noteDrawn = isDisplayed("account_deletion_note")
        val signOutDrawn = isDisplayed("sign_out_button")
        assertEquals(
            "Çıkış notu ile çıkış düğmesi ayrıştı: not=$noteDrawn, düğme=$signOutDrawn.",
            signOutDrawn,
            noteDrawn,
        )
        assertFalse("temiz kurulumda çıkış düğmesi çizilmemeli", signOutDrawn)

        composeRule.onNodeWithTag("back_button").performClick()
        composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) { isDisplayed("open_account_button") }
        composeRule.onNodeWithTag("open_account_button").performScrollTo().assertIsDisplayed()
    }

    /**
     * Hesap girişi gizliyken bile yerel veri silme (issue #18) Ayarlar'da
     * doğrudan erişilebilir kalmalıdır.
     */
    @Test
    fun yerelVeriSilmeAyarlardaErisilebilir() {
        composeRule.onNodeWithTag("delete_all_data_button").performScrollTo().assertIsDisplayed()
    }

    private fun isDisplayed(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        const val AUTH_MODE_SHARED_KEY = "shared-key"
        const val TIMEOUT_MILLIS = 10_000L
    }
}
