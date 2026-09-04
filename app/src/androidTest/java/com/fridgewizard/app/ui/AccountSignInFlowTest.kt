package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.MainActivity
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Hesap ekranının gerçek cihazda ayakta kalması (issue #103, ADR-0021).
 *
 * **Bu testin var olma sebebi:** `GoogleSignInRequester` JVM tarafında hiçbir
 * yerde koşmuyor. Credential Manager Robolectric'te çalışmaz; ViewModel
 * testleri onu bilerek görmüyor ve üç ekran kapısı yalnız durumsuz gövdeyi
 * çiziyor. Yani gezinme + Hilt grafiği + gerçek `AccountScreen` bileşimi ancak
 * burada koşuyor.
 *
 * Test **giriş yapmayı denemiyor**: emülatörde Google hesabı olup olmadığına
 * bağlı bir sonuç kırılgan bir kapı olurdu.
 *
 * `Device Tests` nightly'dir ve **merge'i bloklamaz** (CLAUDE.md §3); koşu
 * sonucu elle kontrol edilmelidir.
 */
@RunWith(AndroidJUnit4::class)
class AccountSignInFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun openAccountScreen() {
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
        composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) { isDisplayed("open_account_button") }
        composeRule.onNodeWithTag("open_account_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) { isDisplayed("account_optional_note") }
    }

    @Test
    fun hesapEkraniGirisinIstegeBagliOldugunuSoyler() {
        // Konumlandırma koşulsuz görünmeli: kullanıcı bu ekranı bir kapı
        // sanmamalı (ADR-0021 Karar 1).
        composeRule.onNodeWithTag("account_optional_note").assertIsDisplayed()
        composeRule.onNodeWithTag("back_button").assertIsDisplayed()
    }

    /**
     * Debug derlemesinde giriş kapalıdır: `AUTH_MODE=shared-key` olduğu için
     * sunucu `/auth/nonce` yayımlamıyor. Ekran bunu **açıkça söylemeli**,
     * çalışmayan bir düğme gösterip sessizce başarısız olmamalı.
     */
    @Test
    fun debugDerlemesindeGirisKapaliOlduguYaziyor() {
        composeRule.onNodeWithTag("account_unavailable_note").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cikisUyarisiHesabinSilinmediginiSoyler() {
        // #106 kapanana kadar bu cümle dürüstlüğün tek taşıyıcısı.
        composeRule.onNodeWithTag("account_deletion_note").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun geriDugmesiAyarlaraDoner() {
        composeRule.onNodeWithTag("back_button").performClick()
        composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) { isDisplayed("open_account_button") }

        composeRule.onNodeWithTag("open_account_button").assertIsDisplayed()
    }

    private fun isDisplayed(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
    }
}
